package io.mockx.service.service;
import io.mockx.common.error.Asserts;

import io.mockx.common.error.ServiceException;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import io.mockx.service.exception.AttachmentErrorCodeEnum;


@Service
public class AttachmentParserService {

    private static final Logger log = LoggerFactory.getLogger(AttachmentParserService.class);

    public enum ContentTypeEnum {
        TEXT,
        PDF,
        IMAGE,
        DOCX,
        DOC,
        XLSX,
        PPTX
    }

    private static final byte[] PDF_MAGIC = {'%', 'P', 'D', 'F'};
    private static final byte[] PNG_MAGIC = {(byte) 0x89, 'P', 'N', 'G'};
    private static final byte[] JPEG_MAGIC = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] GIF_MAGIC = {'G', 'I', 'F', '8'};
    private static final byte[] ZIP_MAGIC = {'P', 'K', 0x03, 0x04};

    private static final byte[] OLE2_MAGIC = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0,
            (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};

    public String parse(String declaredContentType, String name, byte[] bytes) {
        ContentTypeEnum contentType = detect(declaredContentType, name, bytes);
        switch (contentType) {
            case TEXT:
                return new String(bytes, StandardCharsets.UTF_8);
            case IMAGE:
                return "";
            case PDF:
                return pdf(bytes);
            case DOCX:
                return docx(bytes);
            case DOC:
                return doc(bytes);
            case XLSX:
                return xlsx(bytes);
            case PPTX:
                return pptx(bytes);
            default:
                throw Asserts.fail(AttachmentErrorCodeEnum.ATTACHMENT_UNSUPPORTED);
        }
    }

    public ContentTypeEnum detect(String declaredContentType, String name, byte[] bytes) {
        Asserts.isTrue(bytes != null && bytes.length > 0, AttachmentErrorCodeEnum.ATTACHMENT_EMPTY);
        ContentTypeEnum detected = sniff(bytes);
        if (detected == null) {
            detected = detectPlainText(bytes);
        }
        boolean undetectable = detected == null;
        if (undetectable) {
            log.warn("Attachment content type could not be detected: name={}", name);
        }
        Asserts.isTrue(!undetectable, AttachmentErrorCodeEnum.ATTACHMENT_TYPE_UNDETECTABLE);
        boolean mismatched = isMismatch(declaredContentType, detected);
        if (mismatched) {
            log.warn("Attachment content type mismatch: name={}, declared={}, detected={}",
                    name, declaredContentType, detected);
        }
        Asserts.isTrue(!mismatched, AttachmentErrorCodeEnum.ATTACHMENT_TYPE_MISMATCH);
        return detected;
    }

    private ContentTypeEnum sniff(byte[] bytes) {
        if (startsWith(bytes, PDF_MAGIC)) {
            return ContentTypeEnum.PDF;
        }
        if (startsWith(bytes, PNG_MAGIC)) {
            return ContentTypeEnum.IMAGE;
        }
        if (startsWith(bytes, JPEG_MAGIC)) {
            return ContentTypeEnum.IMAGE;
        }
        if (startsWith(bytes, GIF_MAGIC)) {
            return ContentTypeEnum.IMAGE;
        }
        if (startsWith(bytes, OLE2_MAGIC)) {
            return ContentTypeEnum.DOC;
        }
        if (startsWith(bytes, ZIP_MAGIC)) {
            return zipContentType(bytes);
        }
        return null;
    }

    private ContentTypeEnum zipContentType(byte[] bytes) {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if ("word/document.xml".equals(name)) {
                    return ContentTypeEnum.DOCX;
                }
                if ("xl/workbook.xml".equals(name)) {
                    return ContentTypeEnum.XLSX;
                }
                if ("ppt/presentation.xml".equals(name)) {
                    return ContentTypeEnum.PPTX;
                }
                if ("mimetype".equals(name)) {
                    String mime = new String(zip.readAllBytes(), StandardCharsets.US_ASCII);
                    if (mime.contains("opendocument.text")) {
                        return ContentTypeEnum.DOC;
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Failed to inspect ZIP container of attachment", e);
        }
        return null;
    }

    private ContentTypeEnum detectPlainText(byte[] bytes) {
        try {
            StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes));
        } catch (CharacterCodingException e) {
            return null;
        }
        String text = new String(bytes, StandardCharsets.UTF_8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\t' || c == '\r' || c == '\n') {
                continue;
            }
            if (c < 0x20 || c == 0x7F) {
                return null;
            }
        }
        return ContentTypeEnum.TEXT;
    }

    private boolean isMismatch(String declaredContentType, ContentTypeEnum detected) {
        if (declaredContentType == null || declaredContentType.isBlank()) {
            return false;
        }
        String declared = declaredContentType.toLowerCase(Locale.ROOT);
        if (declared.startsWith("text/")) {
            return detected != ContentTypeEnum.TEXT;
        }
        if (declared.startsWith("image/")) {
            return detected != ContentTypeEnum.IMAGE;
        }
        if (declared.contains("pdf")) {
            return detected != ContentTypeEnum.PDF;
        }
        if (declared.contains("wordprocessingml") || declared.contains("msword")) {
            return detected != ContentTypeEnum.DOCX && detected != ContentTypeEnum.DOC;
        }
        if (declared.contains("spreadsheetml") || declared.contains("ms-excel")) {
            return detected != ContentTypeEnum.XLSX;
        }
        if (declared.contains("presentationml") || declared.contains("ms-powerpoint")) {
            return detected != ContentTypeEnum.PPTX;
        }
        if (declared.contains("opendocument.text")) {
            return detected != ContentTypeEnum.DOC;
        }
        if (declared.contains("officedocument")) {
            return detected != ContentTypeEnum.DOCX && detected != ContentTypeEnum.XLSX && detected != ContentTypeEnum.PPTX;
        }
        return false;
    }

    private boolean startsWith(byte[] bytes, byte[] magic) {
        if (bytes.length < magic.length) {
            return false;
        }
        for (int i = 0; i < magic.length; i++) {
            if (bytes[i] != magic[i]) {
                return false;
            }
        }
        return true;
    }

    private String pdf(byte[] bytes) {
        try (PDDocument document = PDDocument.load(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setEndPage(Math.min(document.getNumberOfPages(), 20));
            String text = stripper.getText(document).trim();
            return text;
        } catch (Exception e) {
            log.warn("Failed to parse PDF attachment", e);
            throw Asserts.fail(AttachmentErrorCodeEnum.ATTACHMENT_PARSE_FAILED);
        }
    }

    private String docx(byte[] bytes) {
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            StringBuilder out = new StringBuilder();
            document.getParagraphs().forEach(p -> out.append(p.getText()).append('\n'));
            return out.toString();
        } catch (Exception e) {
            log.warn("Failed to parse DOCX attachment", e);
            throw Asserts.fail(AttachmentErrorCodeEnum.ATTACHMENT_PARSE_FAILED);
        }
    }

    private String doc(byte[] bytes) {
        try (HWPFDocument document = new HWPFDocument(new ByteArrayInputStream(bytes));
             WordExtractor extractor = new WordExtractor(document)) {
            return extractor.getText();
        } catch (Exception e) {
            log.warn("Failed to parse DOC attachment", e);
            throw Asserts.fail(AttachmentErrorCodeEnum.ATTACHMENT_PARSE_FAILED);
        }
    }

    private String xlsx(byte[] bytes) {
        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            StringBuilder out = new StringBuilder();
            for (int s = 0; s < book.getNumberOfSheets(); s++) {
                out.append("# ").append(book.getSheetName(s)).append('\n');
                book.getSheetAt(s).forEach(row -> {
                    row.forEach(cell -> out.append(cell.toString()).append('\t'));
                    out.append('\n');
                });
            }
            return out.toString();
        } catch (Exception e) {
            log.warn("Failed to parse XLSX attachment", e);
            throw Asserts.fail(AttachmentErrorCodeEnum.ATTACHMENT_PARSE_FAILED);
        }
    }

    private String pptx(byte[] bytes) {
        try (XMLSlideShow slideshow = new XMLSlideShow(new ByteArrayInputStream(bytes))) {
            StringBuilder out = new StringBuilder();
            for (XSLFSlide slide : slideshow.getSlides()) {
                for (XSLFShape shape : slide.getShapes()) {
                    if (shape instanceof XSLFTextShape) {
                        out.append(((XSLFTextShape) shape).getText()).append('\n');
                    }
                }
            }
            return out.toString();
        } catch (Exception e) {
            log.warn("Failed to parse PPTX attachment", e);
            throw Asserts.fail(AttachmentErrorCodeEnum.ATTACHMENT_PARSE_FAILED);
        }
    }
}
