package dev.vlaship.ai.proposal.mcp.server.dto;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

public record QueryDataResponse(
        List<Map<String, @Nullable Object>> rows,
        int rowCount
) {
}
