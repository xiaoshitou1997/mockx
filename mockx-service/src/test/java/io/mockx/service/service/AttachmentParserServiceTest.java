package io.mockx.service.service;

import io.mockx.common.error.ServiceException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import io.mockx.service.exception.AttachmentErrorCodeEnum;
import io.mockx.service.service.AttachmentParserService;

class AttachmentParserServiceTest {

    private static final byte[] PNG_MAGIC = {(byte) 0x89, 'P', 'N', 'G'};

    private final AttachmentParserService parser = new AttachmentParserService();

    @Test
    void parsesTextContentType() {
        assertThat(parser.parse("text/plain", "note", "hello".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo("hello");
    }

    @Test
    void parsesTextWhenNoContentTypeIsDeclared() {
        assertThat(parser.parse(null, "data.csv", "abc\n".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo("abc\n");
    }

    @Test
    void parsesTextWhenTheDeclaredTypeIsGeneric() {
        assertThat(parser.parse("application/octet-stream", "README.MD", "# t".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo("# t");
    }

    @Test
    void returnsEmptyTextForARealImage() {
        assertThat(parser.parse("image/png", "pic", PNG_MAGIC)).isEmpty();
    }

    @Test
    void extractsPdfText() throws Exception {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(PDType1Font.HELVETICA, 12);
                cs.newLineAtOffset(50, 700);
                cs.showText("pdf extract me");
                cs.endText();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            assertThat(parser.parse("application/pdf", "a.pdf", out.toByteArray()))
                    .contains("pdf extract me");
        }
    }

    @Test
    void rejectsUndetectableContent() {
        assertThatThrownBy(() -> parser.parse("video/mp4", "clip.mp4", new byte[]{1}))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getErrorCode())
                .isEqualTo(AttachmentErrorCodeEnum.ATTACHMENT_TYPE_UNDETECTABLE);
    }

    @Test
    void rejectsEmptyContent() {
        assertThatThrownBy(() -> parser.parse("text/plain", "empty.txt", new byte[0]))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getErrorCode())
                .isEqualTo(AttachmentErrorCodeEnum.ATTACHMENT_EMPTY);
    }

    @ParameterizedTest
    @CsvSource({
            "text/plain,    image/png",
            "image/png,     text/plain",
            "application/pdf, text/plain"
    })
    void rejectsMisDeclaredMimeType(String declaredContentType, String actualContentType) {
        byte[] content = "image/png".equals(actualContentType) ? PNG_MAGIC : "plain text".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> parser.parse(declaredContentType, "file", content))
                .isInstanceOf(ServiceException.class)
                .extracting(ex -> ((ServiceException) ex).getErrorCode())
                .isEqualTo(AttachmentErrorCodeEnum.ATTACHMENT_TYPE_MISMATCH);
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/octet-stream", "binary/unknown", ""})
    void acceptsGenericDeclaredMimeType(String declaredContentType) {
        assertThat(parser.parse(declaredContentType, "file", "plain text".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo("plain text");
    }
}
