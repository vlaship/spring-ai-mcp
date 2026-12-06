package dev.vlaship.ai.proposal.mcp.server.mcp;

import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.annotation.McpTool;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class McpToolAnnotationsUnitTest {

    @Test
    void mcpToolsExposeReadWriteHints() {
        Map<String, McpTool.McpAnnotations> annotations = Arrays.stream(McpTools.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(McpTool.class))
                .collect(Collectors.toMap(Method::getName, method -> method.getAnnotation(McpTool.class).annotations()));

        assertThat(annotations.get("getClientsByFaId").readOnlyHint()).isTrue();
        assertThat(annotations.get("createProposal").readOnlyHint()).isFalse();
        assertThat(annotations.get("createProposal").destructiveHint()).isFalse();
        assertThat(annotations.get("updateProposal").readOnlyHint()).isFalse();
        assertThat(annotations.get("updateProposal").destructiveHint()).isTrue();
    }
}
