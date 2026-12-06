package dev.vlaship.ai.proposal.assistant.service;

import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.content.Media;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.MimeType;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validates chat uploads and builds prompt text plus image {@link Media} parts.
 * PDFs are extracted with Tika and wrapped in {@code <data>} tags (not sent as Media).
 */
@Service
public class MultimodalAttachmentService {

    public static final int MAX_FILES = 3;

    private static final Set<String> IMAGE_TYPES = Set.of(
            MediaType.IMAGE_PNG_VALUE,
            MediaType.IMAGE_JPEG_VALUE,
            "image/webp"
    );

    private static final String PDF_TYPE = MediaType.APPLICATION_PDF_VALUE;

    public PreparedMultimodalPrompt prepare(@Nullable String question, MultipartFile @Nullable [] files) {
        var sanitizedQuestion = StringUtils.trimToEmpty(question);
        var uploads = normalizeFiles(files);

        if (sanitizedQuestion.isEmpty() && uploads.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "question or files is required");
        }
        if (uploads.size() > MAX_FILES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At most " + MAX_FILES + " files are allowed");
        }

        var media = new ArrayList<Media>();
        var prompt = new StringBuilder(sanitizedQuestion);
        var labels = new ArrayList<String>();

        for (MultipartFile file : uploads) {
            var contentType = resolveContentType(file);
            var filename = StringUtils.defaultIfBlank(file.getOriginalFilename(), "attachment");
            labels.add(filename);

            try {
                if (IMAGE_TYPES.contains(contentType)) {
                    var bytes = file.getBytes();
                    var resource = namedResource(filename, bytes);
                    media.add(new Media(MimeType.valueOf(contentType), resource));
                    appendSection(prompt, "Attached image: " + filename);
                } else if (PDF_TYPE.equals(contentType)) {
                    var bytes = file.getBytes();
                    var resource = namedResource(filename, bytes);
                    var extracted = extractPdfText(resource);
                    appendSection(prompt, "<data>\nPDF: " + filename + "\n" + extracted + "\n</data>");
                } else {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Unsupported file type: " + contentType + " (" + filename + ")"
                    );
                }
            } catch (ResponseStatusException ex) {
                throw ex;
            } catch (IOException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Failed to read file: " + filename, ex);
            } catch (RuntimeException ex) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Failed to process file: " + filename + " (" + ex.getMessage() + ")",
                        ex
                );
            }
        }

        var displayQuestion = sanitizedQuestion;
        if (!labels.isEmpty()) {
            var suffix = labels.stream()
                    .map(name -> "[file: " + name + "]")
                    .collect(Collectors.joining(" "));
            displayQuestion = sanitizedQuestion.isEmpty() ? suffix : sanitizedQuestion + "\n" + suffix;
        }

        return new PreparedMultimodalPrompt(
                displayQuestion,
                prompt.toString().trim(),
                List.copyOf(media)
        );
    }

    private static List<MultipartFile> normalizeFiles(MultipartFile @Nullable [] files) {
        if (files == null || files.length == 0) {
            return List.of();
        }
        var result = new ArrayList<MultipartFile>(files.length);
        for (MultipartFile file : files) {
            if (file != null && !file.isEmpty()) {
                result.add(file);
            }
        }
        return result;
    }

    private static String resolveContentType(MultipartFile file) {
        var raw = StringUtils.trimToEmpty(file.getContentType()).toLowerCase(Locale.ROOT);
        if (!raw.isEmpty()) {
            var semicolon = raw.indexOf(';');
            if (semicolon >= 0) {
                raw = raw.substring(0, semicolon).trim();
            }
            if (!raw.isEmpty()) {
                return raw;
            }
        }
        var name = StringUtils.defaultString(file.getOriginalFilename()).toLowerCase(Locale.ROOT);
        if (name.endsWith(".png")) {
            return MediaType.IMAGE_PNG_VALUE;
        }
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) {
            return MediaType.IMAGE_JPEG_VALUE;
        }
        if (name.endsWith(".webp")) {
            return "image/webp";
        }
        if (name.endsWith(".pdf")) {
            return PDF_TYPE;
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing Content-Type for file: " + name);
    }

    private static ByteArrayResource namedResource(String filename, byte[] bytes) {
        return new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        };
    }

    private static String extractPdfText(ByteArrayResource resource) {
        try {
            List<Document> documents = new TikaDocumentReader(resource).read();
            var text = documents.stream()
                    .map(Document::getText)
                    .map(StringUtils::trimToEmpty)
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.joining("\n"));
            if (text.isEmpty()) {
                return "(no extractable text)";
            }
            return neutralizeDataDelimiters(text);
        } catch (RuntimeException ex) {
            return "(failed to extract text: " + StringUtils.defaultIfBlank(ex.getMessage(), "unknown error") + ")";
        }
    }

    static String neutralizeDataDelimiters(String text) {
        return text.replaceAll("(?i)</data>", "</ data>");
    }

    private static void appendSection(StringBuilder prompt, String section) {
        if (!prompt.isEmpty()) {
            prompt.append("\n\n");
        }
        prompt.append(section);
    }

    public record PreparedMultimodalPrompt(
            String sanitizedQuestion,
            String promptText,
            List<Media> media
    ) {
        public boolean hasMedia() {
            return media != null && !media.isEmpty();
        }
    }
}
