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
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.relational.core.mapping.event.BeforeConvertCallback;
import org.springframework.scheduling.annotation.EnableAsync;

import java.util.ArrayList;
import java.util.Arrays;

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
    ToolIterationLoggingAdvisor toolIterationLoggingAdvisor(
            ToolCallConfirmationPolicy createProposalConfirmationPolicy
    ) {
        return new ToolIterationLoggingAdvisor(createProposalConfirmationPolicy);
    }

    /**
     * MCP tools cannot use {@code @Tool(requiresConfirmation=true)}. Gate createProposal
     * by name, including optional {@code alt_N_} prefixes from MCP name uniquification.
     */
    @Bean
    ToolCallConfirmationPolicy createProposalConfirmationPolicy() {
        return (toolCall, toolMetadata) -> isCreateProposalTool(toolCall.name());
    }

    @Bean("summarizeClient")
    ChatClient summarizeClient(ChatClient.Builder builder) {
        return builder
                .defaultSystem(AssistantConstants.SUMMARY_SYSTEM_PROMPT)
                .build();
    }

    @Bean("proposalDraftChatClient")
    ChatClient proposalDraftChatClient(
            SyncMcpToolCallbackProvider syncMcpToolCallbackProvider,
            ChatClient.Builder builder
    ) {
        return builder
                .defaultSystem(AssistantConstants.DRAFT_SYSTEM_PROMPT)
                .defaultTools(readOnlyToolCallbackProvider(syncMcpToolCallbackProvider))
                .build();
    }

    @Bean("proposalCritiqueChatClient")
    ChatClient proposalCritiqueChatClient(ChatClient.Builder builder) {
        return builder
                .defaultSystem(AssistantConstants.CRITIQUE_SYSTEM_PROMPT)
                .build();
    }

    @Bean("suggestClient")
    ChatClient suggestClient(ChatClient.Builder builder) {
        return builder
                .defaultSystem(AssistantConstants.SUGGEST_SYSTEM_PROMPT)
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

    static boolean isCreateProposalTool(String name) {
        return CREATE_PROPOSAL_TOOL.equals(name) || name.endsWith("_" + CREATE_PROPOSAL_TOOL);
    }

    /**
     * Lazy filter so MCP tools are resolved on each call (not at bean creation),
     * excluding createProposal and MCP-prefixed variants.
     */
    static ToolCallbackProvider readOnlyToolCallbackProvider(SyncMcpToolCallbackProvider provider) {
        return () -> Arrays.stream(provider.getToolCallbacks())
                .filter(callback -> !isCreateProposalTool(callback.getToolDefinition().name()))
                .toArray(ToolCallback[]::new);
    }
}
