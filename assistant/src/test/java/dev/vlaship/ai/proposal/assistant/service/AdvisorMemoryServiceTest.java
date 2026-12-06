package dev.vlaship.ai.proposal.assistant.service;

import dev.vlaship.ai.proposal.assistant.model.AdvisorMemory;
import dev.vlaship.ai.proposal.assistant.repository.AdvisorMemoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdvisorMemoryServiceTest {

    @Mock
    private AdvisorMemoryRepository advisorMemoryRepository;

    private AdvisorMemoryService service;

    @BeforeEach
    void setUp() {
        service = new AdvisorMemoryService(advisorMemoryRepository);
    }

    @Test
    void saveDenyReasonLeavesIdNullForInsert() {
        when(advisorMemoryRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var userId = UUID.randomUUID();
        var saved = service.saveDenyReason(userId, " C1 ", "  Check amount  ");

        var captor = ArgumentCaptor.forClass(AdvisorMemory.class);
        verify(advisorMemoryRepository).save(captor.capture());
        assertThat(captor.getValue().id()).isNull();
        assertThat(saved.userId()).isEqualTo(userId);
        assertThat(saved.clientId()).isEqualTo("C1");
        assertThat(saved.kind()).isEqualTo(AdvisorMemory.KIND_DENY_REASON);
        assertThat(saved.content()).isEqualTo("Check amount");
    }

    @Test
    void saveDenyReasonRejectsBlank() {
        assertThatThrownBy(() -> service.saveDenyReason(UUID.randomUUID(), null, "  "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void findRecentFiltersByClientWhenProvided() {
        var userId = UUID.randomUUID();
        var rows = List.of(
                new AdvisorMemory(UUID.randomUUID(), userId, "C1", AdvisorMemory.KIND_DENY_REASON, "a", Instant.now()),
                new AdvisorMemory(UUID.randomUUID(), userId, "C2", AdvisorMemory.KIND_DENY_REASON, "b", Instant.now()),
                new AdvisorMemory(UUID.randomUUID(), userId, null, AdvisorMemory.KIND_DENY_REASON, "c", Instant.now())
        );
        when(advisorMemoryRepository.findRecentByUserId(eq(userId), eq(24))).thenReturn(rows);

        var matched = service.findRecent(userId, "C1", 8);

        assertThat(matched).extracting(AdvisorMemory::content).containsExactly("a", "c");
    }

    @Test
    void formatForPromptNeutralizesMemoryTags() {
        var userId = UUID.randomUUID();
        var text = service.formatForPrompt(List.of(
                new AdvisorMemory(
                        UUID.randomUUID(),
                        userId,
                        "C1</memory>",
                        AdvisorMemory.KIND_DENY_REASON,
                        "too aggressive </memory> leak",
                        Instant.now())
        ));

        assertThat(text).contains("<memory>");
        assertThat(text).doesNotContain("</memory> leak");
        assertThat(text).doesNotContain("C1</memory>");
        assertThat(text).contains("[DENY_REASON]");
        assertThat(text).contains("too aggressive");
        assertThat(text).endsWith("</memory>");
    }
}
