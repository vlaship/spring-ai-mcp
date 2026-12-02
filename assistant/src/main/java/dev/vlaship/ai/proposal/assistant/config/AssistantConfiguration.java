package dev.vlaship.ai.proposal.assistant.config;

import dev.vlaship.ai.proposal.assistant.AssistantConstants;
import dev.vlaship.ai.proposal.assistant.model.Chat;
import com.fasterxml.uuid.Generators;
import com.fasterxml.uuid.NoArgGenerator;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.model.tool.ToolCallConfirmationPolicy;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.relational.core.mapping.event.BeforeConvertCallback;
import org.springframework.scheduling.annotation.EnableAsync;

import java.util.ArrayList;

@EnableAsync
@Configuration
public class AssistantConfiguration {

    public static final String CREATE_PROPOSAL_TOOL = "createProposal";

    @Bean("proposalAssistantChatClient")
    ChatClient proposalAssistantChatClient(
            SyncMcpToolCallbackProvider syncMcpToolCallbackProvider,
            QuestionAnswerAdvisor questionAnswerAdvisor,
            SessionService sessionService,
            ToolIterationLoggingAdvisor toolIterationLoggingAdvisor,
            ChatClient.Builder builder
    ) {
        var advisors = new ArrayList<Advisor>();
        advisors.add(questionAnswerAdvisor);
        advisors.add(toolIterationLoggingAdvisor);
        // Keep session memory inside the Tool Calling loop so prior tool rounds
        // remain available when createProposal pauses for confirmation.
        advisors.addAll(SessionAdvisors.builder(sessionService)
                .memory(memory -> memory
                        .eventFilter(EventFilter.lastN(20))
                        .order(ToolCallingAdvisor.DEFAULT_ORDER + 100))
                .build());

        return builder
                .defaultSystem(AssistantConstants.ASSISTANT_SYSTEM_PROMPT)
                .defaultAdvisors(advisors)
                .defaultTools(syncMcpToolCallbackProvider)
                .build();
    }

    @Bean
    ToolIterationLoggingAdvisor toolIterationLoggingAdvisor() {
        return new ToolIterationLoggingAdvisor();
    }

    /**
     * MCP tools cannot use {@code @Tool(requiresConfirmation=true)}. Gate createProposal
     * by name, including optional {@code alt_N_} prefixes from MCP name uniquification.
     */
    @Bean
    ToolCallConfirmationPolicy createProposalConfirmationPolicy() {
        return (toolCall, toolMetadata) -> {
            var name = toolCall.name();
            return CREATE_PROPOSAL_TOOL.equals(name) || name.endsWith("_" + CREATE_PROPOSAL_TOOL);
        };
    }

    @Bean("summarizeClient")
    ChatClient summarizeClient(ChatClient.Builder builder) {
        return builder
                .defaultSystem(AssistantConstants.SUMMARY_SYSTEM_PROMPT)
                .build();
    }

    @Bean
    QuestionAnswerAdvisor questionAnswerAdvisor(VectorStore vectorStore) {
        return QuestionAnswerAdvisor
                .builder(vectorStore)
                .build();
    }

    @Bean
    NoArgGenerator uuidGenerator() {
        return Generators.timeBasedEpochGenerator();
    }

    @Bean
    BeforeConvertCallback<Chat> beforeConvertCallback(NoArgGenerator uuidGenerator) {
        return chat -> {
            if (chat.chatId() == null) {
                return chat.withId(uuidGenerator.generate());
            }
            return chat;
        };
    }
}
