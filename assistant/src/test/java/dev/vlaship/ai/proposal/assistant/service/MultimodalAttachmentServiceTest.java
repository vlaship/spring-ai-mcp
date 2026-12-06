package dev.vlaship.ai.proposal.assistant.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MultimodalAttachmentServiceTest {

    private MultimodalAttachmentService service;

    @BeforeEach
    void setUp() {
        service = new MultimodalAttachmentService();
    }

    @Test
    void rejectsBlankQuestionWithoutFiles() {
        assertThatThrownBy(() -> service.prepare("  ", null))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("question or files is required");
    }

    @Test
    void rejectsTooManyFiles() {
        var files = new MockMultipartFile[]{
                png("a.png"),
                png("b.png"),
                png("c.png"),
                png("d.png")
        };

        assertThatThrownBy(() -> service.prepare("compare", files))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("At most 3");
    }

    @Test
    void rejectsUnsupportedMime() {
        var file = new MockMultipartFile("files", "notes.txt", "text/plain", "hello".getBytes());

        assertThatThrownBy(() -> service.prepare("read this", new MockMultipartFile[]{file}))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Unsupported file type");
    }

    @Test
    void acceptsMimeTypeWithParameters() {
        var file = new MockMultipartFile(
                "files",
                "holdings.png",
                "image/png; charset=binary",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47}
        );

        var prepared = service.prepare("Compare", new MockMultipartFile[]{file});

        assertThat(prepared.hasMedia()).isTrue();
        assertThat(prepared.media().getFirst().getMimeType().toString()).isEqualTo(MediaType.IMAGE_PNG_VALUE);
    }

    @Test
    void fallsBackToExtensionWhenMimeBlank() {
        var file = new MockMultipartFile("files", "shot.webp", "", new byte[]{1, 2, 3});

        var prepared = service.prepare("Look", new MockMultipartFile[]{file});

        assertThat(prepared.hasMedia()).isTrue();
        assertThat(prepared.media().getFirst().getMimeType().toString()).isEqualTo("image/webp");
    }

    @Test
    void buildsImageMediaAndLabels() {
        var prepared = service.prepare(
                "Compare with R2-M1",
                new MockMultipartFile[]{png("holdings.png")}
        );

        assertThat(prepared.sanitizedQuestion()).contains("Compare with R2-M1");
        assertThat(prepared.sanitizedQuestion()).contains("[file: holdings.png]");
        assertThat(prepared.promptText()).contains("Attached image: holdings.png");
        assertThat(prepared.media()).hasSize(1);
        assertThat(prepared.hasMedia()).isTrue();
    }

    @Test
    void wrapsExtractedPdfTextInDataTags() throws Exception {
        var pdfBytes = pdfWithText("HelloProposal");
        var file = new MockMultipartFile("files", "statement.pdf", MediaType.APPLICATION_PDF_VALUE, pdfBytes);

        var prepared = service.prepare("Compare to model R2-M1", new MockMultipartFile[]{file});

        assertThat(prepared.hasMedia()).isFalse();
        assertThat(prepared.promptText()).contains("<data>");
        assertThat(prepared.promptText()).contains("PDF: statement.pdf");
        assertThat(prepared.promptText()).contains("HelloProposal");
        assertThat(prepared.promptText()).contains("</data>");
        assertThat(prepared.sanitizedQuestion()).contains("[file: statement.pdf]");
    }

    @Test
    void neutralizeDataDelimitersIsCaseInsensitive() {
        assertThat(MultimodalAttachmentService.neutralizeDataDelimiters("x </DATA> y"))
                .isEqualTo("x </ data> y");
    }

    private static MockMultipartFile png(String name) {
        return new MockMultipartFile("files", name, MediaType.IMAGE_PNG_VALUE, new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47});
    }

    private static byte[] pdfWithText(String text) throws Exception {
        try (var document = new PDDocument(); var out = new ByteArrayOutputStream()) {
            var page = new PDPage();
            document.addPage(page);
            try (var content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 700);
                content.showText(text);
                content.endText();
            }
            document.save(out);
            return out.toByteArray();
        }
    }
}
