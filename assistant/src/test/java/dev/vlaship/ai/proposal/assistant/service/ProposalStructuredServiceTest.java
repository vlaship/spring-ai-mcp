package dev.vlaship.ai.proposal.assistant.service;

import dev.vlaship.ai.proposal.assistant.dto.EvaluationResult;
import dev.vlaship.ai.proposal.assistant.dto.ProposalCritiqueRequest;
import dev.vlaship.ai.proposal.assistant.dto.ProposalCritiqueResponse;
import dev.vlaship.ai.proposal.assistant.dto.ProposalDraftRequest;
import dev.vlaship.ai.proposal.assistant.dto.ProposalDraftResponse;
import dev.vlaship.ai.proposal.assistant.dto.ProposalRationaleRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProposalStructuredServiceTest {

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private ChatClient proposalDraftChatClient;

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private ChatClient proposalCritiqueChatClient;

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private ChatClient rationaleWriterChatClient;

    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private ChatClient rationaleCriticChatClient;

    private ProposalStructuredService service;

    @BeforeEach
    void setUp() {
        service = new ProposalStructuredService(
                proposalDraftChatClient,
                proposalCritiqueChatClient,
                rationaleWriterChatClient,
                rationaleCriticChatClient
        );
    }

    @Test
    void draftReturnsSanitizedStructuredFields() {
        when(proposalDraftChatClient.prompt().user(anyString()).call().entity(ProposalDraftResponse.class))
                .thenReturn(new ProposalDraftResponse(
                        " FA01 ",
                        " C1 ",
                        " Client One ",
                        List.of(" A1 ", "A1", " "),
                        " R2 ",
                        " Moderate ",
                        " R2-M1 ",
                        " usd ",
                        50000.0,
                        " Matches moderate note. "
                ));

        var response = service.draft(new ProposalDraftRequest("Draft $50k moderate for FA01 Client One"));

        assertThat(response.faId()).isEqualTo("FA01");
        assertThat(response.clientId()).isEqualTo("C1");
        assertThat(response.clientName()).isEqualTo("Client One");
        assertThat(response.accountIds()).containsExactly("A1");
        assertThat(response.riskId()).isEqualTo("R2");
        assertThat(response.modelId()).isEqualTo("R2-M1");
        assertThat(response.currency()).isEqualTo("usd");
        assertThat(response.amount()).isEqualTo(50000.0);
        assertThat(response.rationale()).isEqualTo("Matches moderate note.");
    }

    @Test
    void draftRejectsBlankNote() {
        assertThatThrownBy(() -> service.draft(new ProposalDraftRequest("   ")))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("note must not be blank");
    }

    @Test
    void critiqueReturnsSanitizedLists() {
        when(proposalCritiqueChatClient.prompt().user(anyString()).call().entity(ProposalCritiqueResponse.class))
                .thenReturn(new ProposalCritiqueResponse(
                        List.of(" Diversified model ", " "),
                        List.of(" Concentration risk "),
                        List.of(" Ask about liquidity needs ")
                ));

        var response = service.critique(new ProposalCritiqueRequest(
                "FA01",
                "C1",
                "Client One",
                List.of("A1"),
                "R2",
                "Moderate",
                "R2-M1",
                "USD",
                50000.0,
                null
        ));

        assertThat(response.strengths()).containsExactly("Diversified model");
        assertThat(response.risks()).containsExactly("Concentration risk");
        assertThat(response.clientQuestions()).containsExactly("Ask about liquidity needs");
    }

    @Test
    void draftReturnsBadGatewayWhenModelReturnsNull() {
        when(proposalDraftChatClient.prompt().user(anyString()).call().entity(ProposalDraftResponse.class))
                .thenReturn(null);

        assertThatThrownBy(() -> service.draft(new ProposalDraftRequest("Draft note")))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode().value()).isEqualTo(502));
    }

    @Test
    void critiqueReturnsBadGatewayWhenModelThrows() {
        when(proposalCritiqueChatClient.prompt().user(anyString()).call().entity(ProposalCritiqueResponse.class))
                .thenThrow(new RuntimeException("model unavailable"));

        assertThatThrownBy(() -> service.critique(new ProposalCritiqueRequest(
                "FA01", null, null, null, null, null, null, null, null, null
        )))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode().value()).isEqualTo(502));
    }

    @Test
    void rationalePassesWithoutRevision() {
        when(rationaleWriterChatClient.prompt().user(anyString()).call().content())
                .thenReturn(" Clear client-friendly rationale. ");
        when(rationaleCriticChatClient.prompt().user(anyString()).call().entity(EvaluationResult.class))
                .thenReturn(new EvaluationResult(EvaluationResult.PASS, "Looks good"));

        var response = service.rationale(sampleRationaleRequest());

        assertThat(response.rationale()).isEqualTo("Clear client-friendly rationale.");
        assertThat(response.evaluationStatus()).isEqualTo(EvaluationResult.PASS);
        assertThat(response.revised()).isFalse();
        verify(rationaleWriterChatClient.prompt().user(anyString()).call(), times(1)).content();
    }

    @Test
    void rationaleRevisesOnceWhenNeedsRevision() {
        when(rationaleWriterChatClient.prompt().user(anyString()).call().content())
                .thenReturn("Vague first draft.", "Improved revised rationale.");
        when(rationaleCriticChatClient.prompt().user(anyString()).call().entity(EvaluationResult.class))
                .thenReturn(new EvaluationResult(EvaluationResult.NEEDS_REVISION, "Add risk language"));

        var response = service.rationale(sampleRationaleRequest());

        assertThat(response.rationale()).isEqualTo("Improved revised rationale.");
        assertThat(response.evaluationStatus()).isEqualTo(EvaluationResult.NEEDS_REVISION);
        assertThat(response.feedback()).isEqualTo("Add risk language");
        assertThat(response.revised()).isTrue();
        verify(rationaleWriterChatClient.prompt().user(anyString()).call(), times(2)).content();
        verify(rationaleCriticChatClient.prompt().user(anyString()).call(), times(1))
                .entity(EvaluationResult.class);
    }

    @Test
    void rationaleReturnsBadGatewayWhenCriticFails() {
        when(rationaleWriterChatClient.prompt().user(anyString()).call().content())
                .thenReturn("Draft rationale");
        when(rationaleCriticChatClient.prompt().user(anyString()).call().entity(EvaluationResult.class))
                .thenThrow(new RuntimeException("critic down"));

        assertThatThrownBy(() -> service.rationale(sampleRationaleRequest()))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode().value()).isEqualTo(502));
    }

    private static ProposalRationaleRequest sampleRationaleRequest() {
        return new ProposalRationaleRequest(
                "FA01",
                "C1",
                "Client One",
                List.of("A1"),
                "R2",
                "Moderate",
                "R2-M1",
                "USD",
                50000.0,
                "Prefer income"
        );
    }
}
