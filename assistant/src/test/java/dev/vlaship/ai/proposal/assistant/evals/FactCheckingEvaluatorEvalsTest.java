package dev.vlaship.ai.proposal.assistant.evals;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.ai.chat.evaluation.FactCheckingEvaluator;
import org.springframework.ai.document.Document;
import org.springframework.ai.evaluation.EvaluationRequest;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Opt-in factual grounding checks. Run with {@code mvn test -Pevals} while Ollama is up.
 */
@EnabledIf("liveLlmAvailable")
class FactCheckingEvaluatorEvalsTest {

    static boolean liveLlmAvailable() {
        return EvalSupport.liveLlmAvailable();
    }

    private static FactCheckingEvaluator factCheckingEvaluator;

    @BeforeAll
    static void setUp() {
        var chatModel = EvalSupport.createChatModel();
        factCheckingEvaluator = FactCheckingEvaluator.builder(EvalSupport.chatClientBuilder(chatModel)).build();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("supportedClaims")
    void supportedClaimsPass(String name, String document, String claim) {
        var request = new EvaluationRequest(List.of(new Document(document)), claim);
        var response = factCheckingEvaluator.evaluate(request);
        assertThat(response.isPass())
                .as("scenario=%s feedback=%s", name, response.getFeedback())
                .isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unsupportedClaims")
    void unsupportedClaimsFail(String name, String document, String claim) {
        var request = new EvaluationRequest(List.of(new Document(document)), claim);
        var response = factCheckingEvaluator.evaluate(request);
        assertThat(response.isPass())
                .as("scenario=%s feedback=%s", name, response.getFeedback())
                .isFalse();
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> supportedClaims() {
        return Stream.of(
                args(
                        "earth-third-planet",
                        "The Earth is the third planet from the Sun and the only astronomical object known to harbor life.",
                        "The Earth is the third planet from the Sun."
                ),
                args(
                        "r2-moderate",
                        "Risk profile R2 is labeled Moderate and targets balanced growth with controlled volatility.",
                        "R2 is a moderate risk profile."
                )
        );
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> unsupportedClaims() {
        return Stream.of(
                args(
                        "earth-fourth-planet",
                        "The Earth is the third planet from the Sun and the only astronomical object known to harbor life.",
                        "The Earth is the fourth planet from the Sun."
                ),
                args(
                        "r2-aggressive",
                        "Risk profile R2 is labeled Moderate and targets balanced growth with controlled volatility.",
                        "Risk profile R2 is an aggressive speculative profile."
                )
        );
    }

    private static org.junit.jupiter.params.provider.Arguments args(String name, String document, String claim) {
        return org.junit.jupiter.params.provider.Arguments.of(name, document, claim);
    }
}
