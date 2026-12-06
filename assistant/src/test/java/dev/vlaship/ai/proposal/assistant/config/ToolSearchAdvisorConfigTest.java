package dev.vlaship.ai.proposal.assistant.config;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.toolsearch.ToolSearchToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.toolsearch.autoconfigure.ToolSearchAdvisorAutoConfiguration;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.model.chat.client.autoconfigure.ChatClientAutoConfiguration;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.autoconfigure.ToolCallingAutoConfiguration;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.toolsearch.index.lucene.LuceneToolIndex;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ToolSearchAdvisorConfigTest {

    private final ApplicationContextRunner toolSearchRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ToolCallingAutoConfiguration.class,
                    ToolSearchAdvisorAutoConfiguration.class,
                    ChatClientAutoConfiguration.class
            ))
            .withPropertyValues(
                    "spring.ai.chat.client.tool-search-advisor.enabled=true",
                    "spring.ai.chat.client.tool-search-advisor.tool-index-type=lucene",
                    "spring.ai.chat.client.tool-search-advisor.session-id-key-name=chat_memory_conversation_id"
            )
            .withBean(ChatModel.class, ToolSearchAdvisorConfigTest::chatModel);

    @Test
    void applicationYamlEnablesLuceneToolSearchAdvisor() throws IOException {
        var environment = new StandardEnvironment();
        var sources = new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"));
        sources.forEach(source -> environment.getPropertySources().addLast(source));

        assertThat(environment.getProperty(
                "spring.ai.chat.client.tool-search-advisor.enabled", Boolean.class
        )).isTrue();
        assertThat(environment.getProperty(
                "spring.ai.chat.client.tool-search-advisor.tool-index-type"
        )).isEqualTo("lucene");
        assertThat(environment.getProperty(
                "spring.ai.chat.client.tool-search-advisor.session-id-key-name"
        )).isEqualTo("chat_memory_conversation_id");
    }

    @Test
    void toolSearchAutoConfigRequiresSessionIdAndOptOutClientsSucceed() {
        toolSearchRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(LuceneToolIndex.class);
            assertThat(context).hasSingleBean(ToolCallingAdvisor.Builder.class);
            assertThat(context.getBean(ToolCallingAdvisor.Builder.class))
                    .isInstanceOf(ToolSearchToolCallingAdvisor.Builder.class);

            var searchClient = context.getBean(ChatClient.Builder.class).build();
            assertThatThrownBy(() -> searchClient.prompt().user("hello").call().content())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("chat_memory_conversation_id");

            assertThatCode(() -> searchClient.prompt()
                    .user("hello")
                    .advisors(SessionAdvisors.session("chat-1"))
                    .call()
                    .content())
                    .doesNotThrowAnyException();

            var noSearch = AssistantConfiguration.noToolSearchChatClient(
                    context.getBean(ChatClient.Builder.class),
                    "Summarize chats."
            );
            assertThatCode(() -> noSearch.prompt().user("title me").call().content())
                    .doesNotThrowAnyException();

            var mcp = mock(SyncMcpToolCallbackProvider.class);
            when(mcp.getToolCallbacks()).thenReturn(new ToolCallback[0]);
            var draft = new AssistantConfiguration().proposalDraftChatClient(
                    mcp,
                    context.getBean(ToolCallingManager.class),
                    context.getEnvironment(),
                    context.getBean(ChatClient.Builder.class)
            );
            assertThatCode(() -> draft.prompt().user("draft a proposal").call().content())
                    .doesNotThrowAnyException();
        });
    }

    private static ChatModel chatModel() {
        var chatModel = mock(ChatModel.class);
        when(chatModel.getOptions()).thenReturn(ToolCallingChatOptions.builder().build());
        when(chatModel.call(any(Prompt.class))).thenReturn(ChatResponse.builder()
                .generations(List.of(new Generation(new AssistantMessage("ok"))))
                .build());
        return chatModel;
    }
}
