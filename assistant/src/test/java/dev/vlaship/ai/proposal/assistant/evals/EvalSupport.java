package dev.vlaship.ai.proposal.assistant.evals;

import com.openai.client.OpenAIClientImpl;
import com.openai.core.ClientOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.http.okhttp.SpringAiOpenAiHttpClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Shared helpers for opt-in {@code -Pevals} scenarios against a live chat model.
 * Prefers a reachable Ollama instance; falls back to OpenRouter when {@code OPENROUTER_API_KEY} is set.
 */
final class EvalSupport {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final String DEFAULT_OLLAMA_BASE = "http://localhost:11434";
    private static final String DEFAULT_OLLAMA_MODEL = "llama3.2:3b";
    private static final String DEFAULT_OPENROUTER_BASE = "https://openrouter.ai/api/v1";
    private static final String DEFAULT_OPENROUTER_MODEL = "openai/gpt-4o-mini";

    private EvalSupport() {
    }

    public static boolean liveLlmAvailable() {
        return ollamaReachable() || openRouterConfigured();
    }

    static ChatModel createChatModel() {
        if (ollamaReachable()) {
            return createOllamaChatModel();
        }
        if (openRouterConfigured()) {
            return createOpenRouterChatModel();
        }
        throw new IllegalStateException("No live LLM available for -Pevals (need Ollama or OPENROUTER_API_KEY)");
    }

    static ChatClient.Builder chatClientBuilder(ChatModel chatModel) {
        return ChatClient.builder(chatModel);
    }

    private static ChatModel createOllamaChatModel() {
        var api = OllamaApi.builder().baseUrl(ollamaBase()).build();
        return OllamaChatModel.builder()
                .ollamaApi(api)
                .options(OllamaChatOptions.builder()
                        .model(ollamaModel())
                        .temperature(0.0)
                        .build())
                .build();
    }

    private static ChatModel createOpenRouterChatModel() {
        var client = new OpenAIClientImpl(ClientOptions.builder()
                .apiKey(openRouterApiKey())
                .baseUrl(openRouterBaseUrl())
                .httpClient(SpringAiOpenAiHttpClient.builder().build())
                .build());
        return OpenAiChatModel.builder()
                .openAiClient(client)
                .options(OpenAiChatOptions.builder()
                        .model(openRouterModel())
                        .temperature(0.0)
                        .build())
                .build();
    }

    private static boolean ollamaReachable() {
        try {
            var client = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
            var request = HttpRequest.newBuilder(URI.create(ollamaBase() + "/api/tags"))
                    .timeout(CONNECT_TIMEOUT)
                    .GET()
                    .build();
            var response = client.send(request, HttpResponse.BodyHandlers.discarding());
            return response.statusCode() >= 200 && response.statusCode() < 300;
        }
        catch (Exception ignored) {
            return false;
        }
    }

    private static boolean openRouterConfigured() {
        var key = System.getenv("OPENROUTER_API_KEY");
        return key != null && !key.isBlank();
    }

    private static String ollamaBase() {
        var base = System.getenv("OLLAMA_BASE_URL");
        return (base == null || base.isBlank()) ? DEFAULT_OLLAMA_BASE : base.trim();
    }

    private static String ollamaModel() {
        var model = firstNonBlank(System.getenv("EVAL_CHAT_MODEL"), System.getenv("OLLAMA_CHAT_MODEL"));
        return model != null ? model : DEFAULT_OLLAMA_MODEL;
    }

    private static String openRouterApiKey() {
        return System.getenv("OPENROUTER_API_KEY").trim();
    }

    private static String openRouterBaseUrl() {
        var base = System.getenv("OPENROUTER_BASE_URL");
        return (base == null || base.isBlank()) ? DEFAULT_OPENROUTER_BASE : base.trim();
    }

    private static String openRouterModel() {
        var model = firstNonBlank(
                System.getenv("EVAL_CHAT_MODEL"),
                System.getenv("OPENROUTER_CHAT_MODEL")
        );
        return model != null ? model : DEFAULT_OPENROUTER_MODEL;
    }

    private static String firstNonBlank(String... values) {
        for (var value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }
}
