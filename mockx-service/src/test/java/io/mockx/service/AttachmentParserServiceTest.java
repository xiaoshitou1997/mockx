package io.mockx.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttachmentParserServiceTest {

    private final AttachmentParserService parser = new AttachmentParserService();

    @Test
    void parsesTextContentType() throws Exception {
        assertEquals("hello", parser.parse("text/plain", "note", "hello".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void parsesTextByExtensionWhenContentTypeNull() throws Exception {
        assertEquals("abc\n", parser.parse(null, "data.csv", "abc\n".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void parsesMdByExtensionIgnoringCase() throws Exception {
        assertEquals("# t", parser.parse("application/octet-stream", "README.MD", "# t".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void returnsEmptyForImage() throws Exception {
        assertEquals("", parser.parse("image/png", "pic", new byte[]{1, 2, 3}));
    }

    @Test
    void returnsEmptyForImageExtension() throws Exception {
        assertEquals("", parser.parse(null, "photo.jpeg", new byte[]{1}));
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
            String text = parser.parse("application/pdf", "a.pdf", out.toByteArray());
            assertTrue(text.contains("pdf extract me"));
        }
    }

    @Test
    void throwsForUnsupportedType() {
        assertThrows(IllegalArgumentException.class, () -> parser.parse("video/mp4", "clip.mp4", new byte[]{1}));
    }
}