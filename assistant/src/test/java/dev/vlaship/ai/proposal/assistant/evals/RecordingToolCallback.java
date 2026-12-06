package dev.vlaship.ai.proposal.assistant.evals;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Records tool invocations for eval assertions without calling MCP.
 */
final class RecordingToolCallback implements ToolCallback {

    private final ToolDefinition definition;
    private final String resultJson;
    private final List<String> invocations = new CopyOnWriteArrayList<>();

    RecordingToolCallback(String name, String description, String inputSchema, String resultJson) {
        this.definition = ToolDefinition.builder()
                .name(name)
                .description(description)
                .inputSchema(inputSchema)
                .build();
        this.resultJson = resultJson;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return definition;
    }

    @Override
    public String call(String toolInput) {
        invocations.add(toolInput == null ? "" : toolInput);
        return resultJson;
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        return call(toolInput);
    }

    List<String> invocations() {
        return List.copyOf(invocations);
    }

    boolean wasCalled() {
        return !invocations.isEmpty();
    }

    static List<RecordingToolCallback> proposalReadTools() {
        var tools = new ArrayList<RecordingToolCallback>();
        tools.add(new RecordingToolCallback(
                "getClientsByFaId",
                "List clients for a financial advisor id",
                """
                        {"type":"object","properties":{"faId":{"type":"string"}},"required":["faId"]}
                        """,
                """
                        {"success":true,"data":[{"id":"C-FA01-1","name":"Client One"}]}
                        """
        ));
        tools.add(new RecordingToolCallback(
                "getAccountsByClient",
                "List accounts for a client",
                """
                        {"type":"object","properties":{"client":{"type":"object"}},"required":["client"]}
                        """,
                """
                        {"success":true,"data":[{"id":"C-FA01-1-A1","status":"OPEN"}]}
                        """
        ));
        return tools;
    }
}
