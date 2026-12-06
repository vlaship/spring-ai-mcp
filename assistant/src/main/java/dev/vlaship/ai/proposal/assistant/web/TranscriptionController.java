package dev.vlaship.ai.proposal.assistant.web;

import static dev.vlaship.ai.proposal.assistant.AssistantConstants.USER_HEADER;

import dev.vlaship.ai.proposal.assistant.dto.TranscriptionResponse;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.audio.transcription.TranscriptionModel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.UUID;

@Validated
@RestController
@RequiredArgsConstructor
@ConditionalOnBean(TranscriptionModel.class)
public class TranscriptionController {

    private final TranscriptionModel transcriptionModel;

    @PostMapping(value = "/transcribe", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<TranscriptionResponse> transcribe(
            @RequestHeader(USER_HEADER) @NotNull UUID userId,
            @RequestParam("file") MultipartFile file
    ) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "file is required");
        }

        try {
            var filename = StringUtils.defaultIfBlank(file.getOriginalFilename(), "audio");
            var resource = new ByteArrayResource(file.getBytes()) {
                @Override
                public String getFilename() {
                    return filename;
                }
            };
            var text = StringUtils.trimToEmpty(transcriptionModel.transcribe(resource));
            return ResponseEntity.ok(new TranscriptionResponse(text));
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Failed to read audio file", ex);
        } catch (RuntimeException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Transcription failed: " + ex.getMessage(), ex);
        }
    }
}
