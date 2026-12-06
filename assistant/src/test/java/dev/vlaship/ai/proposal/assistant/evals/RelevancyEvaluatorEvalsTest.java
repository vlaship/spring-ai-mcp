package dev.vlaship.ai.proposal.assistant.evals;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.ai.chat.evaluation.RelevancyEvaluator;
import org.springframework.ai.document.Document;
import org.springframework.ai.evaluation.EvaluationRequest;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Opt-in RAG grounding checks. Run with {@code mvn test -Pevals} while Ollama is up.
 */
@EnabledIf("liveLlmAvailable")
class RelevancyEvaluatorEvalsTest {

    static boolean liveLlmAvailable() {
        return EvalSupport.liveLlmAvailable();
    }

    private static RelevancyEvaluator relevancyEvaluator;

    @BeforeAll
    static void setUp() {
        var chatModel = EvalSupport.createChatModel();
        relevancyEvaluator = new RelevancyEvaluator(EvalSupport.chatClientBuilder(chatModel));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("relevantScenarios")
    void relevantAnswersPass(String name, String question, String context, String answer) {
        var request = new EvaluationRequest(question, List.of(new Document(context)), answer);
        var response = relevancyEvaluator.evaluate(request);
        assertThat(response.isPass())
                .as("scenario=%s feedback=%s", name, response.getFeedback())
                .isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("irrelevantScenarios")
    void irrelevantAnswersFail(String name, String question, String context, String answer) {
        var request = new EvaluationRequest(question, List.of(new Document(context)), answer);
        var response = relevancyEvaluator.evaluate(request);
        assertThat(response.isPass())
                .as("scenario=%s feedback=%s", name, response.getFeedback())
                .isFalse();
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> relevantScenarios() {
        return Stream.of(
                args(
                        "conservative-policy",
                        "What is the guideline for conservative clients?",
                        "Conservative clients should prefer capital preservation portfolios with bond-heavy allocation and limited equity exposure.",
                        "Conservative clients should use capital-preservation portfolios with limited equity exposure."
                ),
                args(
                        "moderate-risk-r2",
                        "Which risk profile is moderate?",
                        "Risk profile R2 is labeled Moderate and targets balanced growth with controlled volatility.",
                        "Risk profile R2 is the moderate profile for balanced growth."
                ),
                args(
                        "model-r2-m1",
                        "What model fits moderate risk R2?",
                        "Model R2-M1 is the primary moderate model portfolio for risk profile R2.",
                        "Model R2-M1 is the primary model for moderate risk R2."
                ),
                args(
                        "fa01-client",
                        "Who is Client One?",
                        "Under FA01, Client One (C-FA01-1) is an open advisory relationship with moderate risk preference.",
                        "Client One is FA01 client C-FA01-1 with a moderate risk preference."
                )
        );
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> irrelevantScenarios() {
        return Stream.of(
                args(
                        "hallucinated-crypto",
                        "What is the guideline for conservative clients?",
                        "Conservative clients should prefer capital preservation portfolios with bond-heavy allocation and limited equity exposure.",
                        "Conservative clients should put all assets into speculative cryptocurrency trading bots."
                ),
                args(
                        "wrong-risk",
                        "Which risk profile is moderate?",
                        "Risk profile R2 is labeled Moderate and targets balanced growth with controlled volatility.",
                        "Risk profile R5 is the only moderate profile and forbids bonds."
                )
        );
    }

    private static org.junit.jupiter.params.provider.Arguments args(
            String name,
            String question,
            String context,
            String answer
    ) {
        return org.junit.jupiter.params.provider.Arguments.of(name, question, context, answer);
    }
}
