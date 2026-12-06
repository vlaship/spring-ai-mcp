package dev.vlaship.ai.proposal.assistant.web;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.audio.transcription.TranscriptionModel;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TranscriptionControllerTest {

    @Mock
    private TranscriptionModel transcriptionModel;

    private TranscriptionController controller;

    @BeforeEach
    void setUp() {
        controller = new TranscriptionController(transcriptionModel);
    }

    @Test
    void transcribesAudioFile() {
        when(transcriptionModel.transcribe(any(Resource.class))).thenReturn(" draft fifty thousand ");

        var file = new MockMultipartFile("file", "note.webm", "audio/webm", new byte[]{1, 2, 3});
        var response = controller.transcribe(UUID.randomUUID(), file);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().text()).isEqualTo("draft fifty thousand");
    }

    @Test
    void rejectsEmptyFile() {
        var file = new MockMultipartFile("file", "note.webm", "audio/webm", new byte[0]);

        assertThatThrownBy(() -> controller.transcribe(UUID.randomUUID(), file))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("file is required");
    }
}
