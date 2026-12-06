package dev.vlaship.ai.proposal.assistant.service;

import dev.vlaship.ai.proposal.assistant.AssistantConstants;
import dev.vlaship.ai.proposal.assistant.dto.EvaluationResult;
import dev.vlaship.ai.proposal.assistant.dto.ProposalCritiqueRequest;
import dev.vlaship.ai.proposal.assistant.dto.ProposalCritiqueResponse;
import dev.vlaship.ai.proposal.assistant.dto.ProposalDraftRequest;
import dev.vlaship.ai.proposal.assistant.dto.ProposalDraftResponse;
import dev.vlaship.ai.proposal.assistant.dto.ProposalRationaleRequest;
import dev.vlaship.ai.proposal.assistant.dto.ProposalRationaleResponse;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Objects;

@Slf4j
@Service
public class ProposalStructuredService {

    private final ChatClient proposalDraftChatClient;
    private final ChatClient proposalCritiqueChatClient;
    private final ChatClient rationaleWriterChatClient;
    private final ChatClient rationaleCriticChatClient;

    public ProposalStructuredService(
            @Qualifier("proposalDraftChatClient") ChatClient proposalDraftChatClient,
            @Qualifier("proposalCritiqueChatClient") ChatClient proposalCritiqueChatClient,
            @Qualifier("rationaleWriterChatClient") ChatClient rationaleWriterChatClient,
            @Qualifier("rationaleCriticChatClient") ChatClient rationaleCriticChatClient
    ) {
        this.proposalDraftChatClient = proposalDraftChatClient;
        this.proposalCritiqueChatClient = proposalCritiqueChatClient;
        this.rationaleWriterChatClient = rationaleWriterChatClient;
        this.rationaleCriticChatClient = rationaleCriticChatClient;
    }

    public ProposalDraftResponse draft(ProposalDraftRequest request) {
        var note = Objects.requireNonNull(StringUtils.trimToEmpty(request.note()));
        if (note.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "note must not be blank");
        }

        try {
            var draft = proposalDraftChatClient
                    .prompt()
                    .user(AssistantConstants.DRAFT_USER_PROMPT.formatted(note))
                    .call()
                    .entity(ProposalDraftResponse.class);

            if (draft == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Draft model returned an empty response");
            }
            return sanitizeDraft(draft);
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("Failed to draft proposal from note", ex);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, ex.getMessage(), ex);
        }
    }

    public ProposalCritiqueResponse critique(ProposalCritiqueRequest request) {
        var payload = AssistantConstants.CRITIQUE_USER_PROMPT.formatted(
                blankToDash(request.faId()),
                blankToDash(request.clientId()),
                blankToDash(request.clientName()),
                joinOrDash(request.accountIds()),
                blankToDash(request.riskId()),
                blankToDash(request.riskName()),
                blankToDash(request.modelId()),
                blankToDash(request.currency()),
                request.amount() == null ? "-" : request.amount().toString(),
                blankToDash(request.note())
        );

        try {
            var critique = proposalCritiqueChatClient
                    .prompt()
                    .user(payload)
                    .call()
                    .entity(ProposalCritiqueResponse.class);

            if (critique == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Critique model returned an empty response");
            }
            return sanitizeCritique(critique);
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("Failed to critique proposal draft", ex);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, ex.getMessage(), ex);
        }
    }

    /**
     * Evaluator-Optimizer loop: write rationale, critic evaluates, at most one revision.
     */
    public ProposalRationaleResponse rationale(ProposalRationaleRequest request) {
        try {
            var draft = writeRationale(request, null, null);
            var evaluation = critiqueRationale(draft, request);
            var status = normalizeStatus(evaluation.status());
            var feedback = StringUtils.trimToNull(evaluation.feedback());

            if (!EvaluationResult.NEEDS_REVISION.equals(status)) {
                return new ProposalRationaleResponse(draft, EvaluationResult.PASS, feedback, false);
            }

            var revised = writeRationale(request, draft, feedback);
            return new ProposalRationaleResponse(revised, status, feedback, true);
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("Failed to generate proposal rationale", ex);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, ex.getMessage(), ex);
        }
    }

    private String writeRationale(
            ProposalRationaleRequest request,
            @Nullable String previousRationale,
            @Nullable String feedback
    ) {
        String userPrompt;
        if (previousRationale == null) {
            userPrompt = AssistantConstants.RATIONALE_WRITER_USER_PROMPT.formatted(
                    blankToDash(request.faId()),
                    blankToDash(request.clientId()),
                    blankToDash(request.clientName()),
                    joinOrDash(request.accountIds()),
                    blankToDash(request.riskId()),
                    blankToDash(request.riskName()),
                    blankToDash(request.modelId()),
                    blankToDash(request.currency()),
                    request.amount() == null ? "-" : request.amount().toString(),
                    blankToDash(request.note())
            );
        } else {
            userPrompt = AssistantConstants.RATIONALE_REVISION_USER_PROMPT.formatted(
                    previousRationale,
                    blankToDash(feedback),
                    blankToDash(request.faId()),
                    blankToDash(request.clientId()),
                    blankToDash(request.clientName()),
                    joinOrDash(request.accountIds()),
                    blankToDash(request.riskId()),
                    blankToDash(request.riskName()),
                    blankToDash(request.modelId()),
                    blankToDash(request.currency()),
                    request.amount() == null ? "-" : request.amount().toString(),
                    blankToDash(request.note())
            );
        }

        var content = rationaleWriterChatClient
                .prompt()
                .user(userPrompt)
                .call()
                .content();

        var trimmed = StringUtils.trimToNull(content);
        if (trimmed == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Rationale writer returned an empty response");
        }
        return trimmed;
    }

    private EvaluationResult critiqueRationale(String rationale, ProposalRationaleRequest request) {
        var payload = AssistantConstants.RATIONALE_CRITIC_USER_PROMPT.formatted(
                rationale,
                blankToDash(request.faId()),
                blankToDash(request.clientId()),
                blankToDash(request.clientName()),
                blankToDash(request.riskName()),
                blankToDash(request.modelId()),
                request.amount() == null ? "-" : request.amount().toString()
        );

        var evaluation = rationaleCriticChatClient
                .prompt()
                .user(payload)
                .call()
                .entity(EvaluationResult.class);

        if (evaluation == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Rationale critic returned an empty response");
        }
        return evaluation;
    }

    private static String normalizeStatus(@Nullable String status) {
        var normalized = StringUtils.trimToEmpty(status).toUpperCase().replace(' ', '_');
        if (EvaluationResult.NEEDS_REVISION.equals(normalized) || normalized.contains("REVISION")) {
            return EvaluationResult.NEEDS_REVISION;
        }
        return EvaluationResult.PASS;
    }

    private ProposalDraftResponse sanitizeDraft(ProposalDraftResponse draft) {
        return new ProposalDraftResponse(
                trimToNull(draft.faId()),
                trimToNull(draft.clientId()),
                trimToNull(draft.clientName()),
                cleanIds(draft.accountIds()),
                trimToNull(draft.riskId()),
                trimToNull(draft.riskName()),
                trimToNull(draft.modelId()),
                trimToNull(draft.currency()),
                draft.amount(),
                trimToNull(draft.rationale())
        );
    }

    private ProposalCritiqueResponse sanitizeCritique(ProposalCritiqueResponse critique) {
        return new ProposalCritiqueResponse(
                cleanLines(critique.strengths()),
                cleanLines(critique.risks()),
                cleanLines(critique.clientQuestions())
        );
    }

    private static List<String> cleanIds(@Nullable List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .map(StringUtils::trimToNull)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    private static List<String> cleanLines(@Nullable List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .map(StringUtils::trimToNull)
                .filter(Objects::nonNull)
                .limit(5)
                .toList();
    }

    private static String blankToDash(@Nullable String value) {
        var trimmed = StringUtils.trimToNull(value);
        return trimmed == null ? "-" : trimmed;
    }

    private static String joinOrDash(@Nullable List<String> values) {
        if (values == null || values.isEmpty()) {
            return "-";
        }
        var joined = String.join(", ", cleanIds(values));
        return joined.isEmpty() ? "-" : joined;
    }

    private static @Nullable String trimToNull(@Nullable String value) {
        return StringUtils.trimToNull(value);
    }
}
