package dev.vlaship.ai.proposal.assistant.model;

import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("advisor_memory")
public record AdvisorMemory(
        @Id @Nullable UUID id,
        @Column("user_id") UUID userId,
        @Column("client_id") @Nullable String clientId,
        String kind,
        String content,
        @Column("created_at") Instant createdAt
) {
    public static final String KIND_DENY_REASON = "DENY_REASON";
    public static final String KIND_FACT = "FACT";

    public static AdvisorMemory denyReason(UUID userId, @Nullable String clientId, String content) {
        return new AdvisorMemory(null, userId, clientId, KIND_DENY_REASON, content, Instant.now());
    }

    public AdvisorMemory withId(UUID id) {
        return new AdvisorMemory(id, userId, clientId, kind, content, createdAt);
    }
}
