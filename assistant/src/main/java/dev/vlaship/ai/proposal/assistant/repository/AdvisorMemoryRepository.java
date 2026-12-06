package dev.vlaship.ai.proposal.assistant.repository;

import dev.vlaship.ai.proposal.assistant.model.AdvisorMemory;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface AdvisorMemoryRepository extends ListCrudRepository<AdvisorMemory, UUID> {

    @Query("""
            SELECT id, user_id, client_id, kind, content, created_at
            FROM advisor_memory
            WHERE user_id = :userId
            ORDER BY created_at DESC
            LIMIT :limit
            """)
    List<AdvisorMemory> findRecentByUserId(
            @Param("userId") UUID userId,
            @Param("limit") int limit
    );
}
