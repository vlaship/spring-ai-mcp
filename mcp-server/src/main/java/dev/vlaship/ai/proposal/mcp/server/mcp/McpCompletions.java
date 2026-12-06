package dev.vlaship.ai.proposal.mcp.server.mcp;

import dev.vlaship.ai.proposal.mcp.server.service.ProposalService;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.annotation.McpComplete;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class McpCompletions {

    private static final List<String> FA_IDS = List.of("FA01", "FA02");
    private static final List<String> SAMPLE_CLIENT_NAMES = List.of("Client One", "Client Two");
    private static final List<String> SAMPLE_AMOUNTS = List.of("25000", "50000", "100000");

    private final ProposalService service;

    @McpComplete(uri = "proposal://models/{modelId}")
    public List<String> completeModelId(@Nullable String prefix) {
        var needle = normalize(prefix);
        log.debug("MCP Complete modelId prefix={}", needle);
        return service.listModelIds().stream()
                .filter(id -> id.toLowerCase(Locale.ROOT).startsWith(needle))
                .limit(20)
                .toList();
    }

    @McpComplete(prompt = "list-all-clients")
    public List<String> completeListAllClients(@Nullable String prefix) {
        return completeFaId(prefix);
    }

    @McpComplete(prompt = "get-client-accounts")
    public List<String> completeGetClientAccounts(McpSchema.CompleteRequest.CompleteArgument argument) {
        return completePromptArgument(argument);
    }

    @McpComplete(prompt = "create-investment-proposal")
    public List<String> completeCreateInvestmentProposal(McpSchema.CompleteRequest.CompleteArgument argument) {
        return completePromptArgument(argument);
    }

    @McpComplete(prompt = "analyze-client-risk")
    public List<String> completeAnalyzeClientRisk(McpSchema.CompleteRequest.CompleteArgument argument) {
        return completePromptArgument(argument);
    }

    private List<String> completePromptArgument(McpSchema.CompleteRequest.CompleteArgument argument) {
        var name = argument == null || argument.name() == null ? "" : argument.name();
        var prefix = argument == null ? null : argument.value();
        log.debug("MCP Complete prompt arg={} prefix={}", name, prefix);
        return switch (name) {
            case "faId" -> completeFaId(prefix);
            case "clientName" -> filterStartsWith(SAMPLE_CLIENT_NAMES, prefix);
            case "investmentAmount" -> filterStartsWith(SAMPLE_AMOUNTS, prefix);
            default -> List.of();
        };
    }

    private List<String> completeFaId(@Nullable String prefix) {
        return filterStartsWith(FA_IDS, prefix);
    }

    private static List<String> filterStartsWith(List<String> values, @Nullable String prefix) {
        var needle = normalize(prefix);
        return values.stream()
                .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(needle))
                .toList();
    }

    private static String normalize(@Nullable String prefix) {
        return prefix == null ? "" : prefix.trim().toLowerCase(Locale.ROOT);
    }
}
