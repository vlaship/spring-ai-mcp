package dev.vlaship.ai.proposal.assistant.web;

import static dev.vlaship.ai.proposal.assistant.AssistantConstants.USER_HEADER;

import dev.vlaship.ai.proposal.assistant.dto.ProposalCritiqueRequest;
import dev.vlaship.ai.proposal.assistant.dto.ProposalCritiqueResponse;
import dev.vlaship.ai.proposal.assistant.dto.ProposalDraftRequest;
import dev.vlaship.ai.proposal.assistant.dto.ProposalDraftResponse;
import dev.vlaship.ai.proposal.assistant.dto.ProposalRationaleRequest;
import dev.vlaship.ai.proposal.assistant.dto.ProposalRationaleResponse;
import dev.vlaship.ai.proposal.assistant.service.ProposalStructuredService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Validated
@RestController
@RequestMapping("/proposals")
@RequiredArgsConstructor
public class ProposalAiController {

    private final ProposalStructuredService proposalStructuredService;

    @PostMapping("/draft")
    ResponseEntity<ProposalDraftResponse> draft(
            @RequestHeader(USER_HEADER) @NotNull UUID userId,
            @Valid @RequestBody ProposalDraftRequest request
    ) {
        return ResponseEntity.ok(proposalStructuredService.draft(request));
    }

    @PostMapping("/critique")
    ResponseEntity<ProposalCritiqueResponse> critique(
            @RequestHeader(USER_HEADER) @NotNull UUID userId,
            @Valid @RequestBody ProposalCritiqueRequest request
    ) {
        return ResponseEntity.ok(proposalStructuredService.critique(request));
    }

    @PostMapping("/rationale")
    ResponseEntity<ProposalRationaleResponse> rationale(
            @RequestHeader(USER_HEADER) @NotNull UUID userId,
            @Valid @RequestBody ProposalRationaleRequest request
    ) {
        return ResponseEntity.ok(proposalStructuredService.rationale(request));
    }
}
