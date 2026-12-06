package dev.vlaship.ai.proposal.assistant.service;

import dev.vlaship.ai.proposal.assistant.model.AdvisorMemory;
import dev.vlaship.ai.proposal.assistant.repository.AdvisorMemoryRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AdvisorMemoryService {

    public static final int DEFAULT_INJECT_LIMIT = 8;
    private static final int FETCH_MULTIPLIER = 3;
    private static final Pattern MEMORY_TAG_PATTERN = Pattern.compile("(?i)</?\\s*memory\\s*>");

    private final AdvisorMemoryRepository advisorMemoryRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AdvisorMemory saveDenyReason(UUID userId, @Nullable String clientId, String content) {
        var trimmed = StringUtils.trimToNull(content);
        if (trimmed == null) {
            throw new IllegalArgumentException("deny reason must not be blank");
        }
        // id stays null so Spring Data JDBC INSERTs; BeforeConvertCallback assigns UUID.
        var row = AdvisorMemory.denyReason(userId, StringUtils.trimToNull(clientId), trimmed);
        return advisorMemoryRepository.save(row);
    }

    @Transactional(readOnly = true)
    public List<AdvisorMemory> findRecent(UUID userId, @Nullable String clientId, int limit) {
        var capped = Math.max(1, Math.min(limit, DEFAULT_INJECT_LIMIT));
        var fetchLimit = capped * FETCH_MULTIPLIER;
        var rows = advisorMemoryRepository.findRecentByUserId(userId, fetchLimit);
        var scopedClientId = StringUtils.trimToNull(clientId);
        if (scopedClientId == null) {
            return rows.stream().limit(capped).toList();
        }

        var matched = new ArrayList<AdvisorMemory>(capped);
        for (var row : rows) {
            if (row.clientId() == null || scopedClientId.equals(row.clientId())) {
                matched.add(row);
                if (matched.size() >= capped) {
                    break;
                }
            }
        }
        return List.copyOf(matched);
    }

    public String formatForPrompt(List<AdvisorMemory> memories) {
        if (memories == null || memories.isEmpty()) {
            return "";
        }
        var builder = new StringBuilder();
        builder.append("<memory>\n");
        for (var memory : memories) {
            builder.append("- [")
                    .append(memory.kind())
                    .append(']');
            if (StringUtils.isNotBlank(memory.clientId())) {
                builder.append(" client=").append(neutralize(memory.clientId()));
            }
            builder.append(": ").append(neutralize(memory.content())).append('\n');
        }
        builder.append("</memory>");
        return builder.toString();
    }

    static String neutralize(String text) {
        var flattened = StringUtils.replaceChars(StringUtils.defaultString(text), "\r\n", "  ");
        return MEMORY_TAG_PATTERN.matcher(flattened).replaceAll(" ");
    }
}
