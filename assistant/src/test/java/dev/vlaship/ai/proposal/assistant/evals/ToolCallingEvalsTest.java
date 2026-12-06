package dev.vlaship.ai.proposal.assistant.evals;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Opt-in tool-selection check: the model should call {@code getClientsByFaId} for an FA client list question.
 */
@EnabledIf("liveLlmAvailable")
class ToolCallingEvalsTest {

    static boolean liveLlmAvailable() {
        return EvalSupport.liveLlmAvailable();
    }

    private static ChatClient chatClient;
    private static RecordingToolCallback getClientsByFaId;

    @BeforeAll
    static void setUp() {
        var tools = RecordingToolCallback.proposalReadTools();
        getClientsByFaId = tools.stream()
                .filter(tool -> "getClientsByFaId".equals(tool.getToolDefinition().name()))
                .findFirst()
                .orElseThrow();
        chatClient = EvalSupport.chatClientBuilder(EvalSupport.createChatModel())
                .defaultTools((Object[]) tools.toArray(RecordingToolCallback[]::new))
                .build();
    }

    @Test
    void listsClientsViaGetClientsByFaId() {
        var answer = chatClient.prompt()
                .user("List clients for financial advisor FA01. Use tools; do not invent clients.")
                .call()
                .content();

        assertThat(getClientsByFaId.wasCalled())
                .as("expected getClientsByFaId tool call; answer=%s", answer)
                .isTrue();
        assertThat(answer).isNotBlank();
    }
}
