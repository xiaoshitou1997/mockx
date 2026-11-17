package io.mockx.service;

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
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class AttachmentParserService {
    public String parse(String contentType, String name, byte[] bytes) throws Exception {
        String type = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        String lowerName = name.toLowerCase(Locale.ROOT);
        if (type.startsWith("text/") || lowerName.matches(".*\\.(txt|md|csv|json|ya?ml|xml|log)$"))
            return new String(bytes, StandardCharsets.UTF_8);
        if (type.startsWith("image/") || lowerName.matches(".*\\.(png|jpe?g|webp)$")) return "";
        if (type.contains("pdf") || lowerName.endsWith(".pdf")) return pdf(bytes);
        if (lowerName.endsWith(".docx")) return docx(bytes);
        if (lowerName.endsWith(".doc")) return doc(bytes);
        if (lowerName.endsWith(".xlsx")) return xlsx(bytes);
        if (lowerName.endsWith(".pptx")) return pptx(bytes);
        throw new IllegalArgumentException("Unsupported attachment type");
    }

    private String pdf(byte[] bytes) throws Exception {
        try (PDDocument document = PDDocument.load(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setEndPage(Math.min(document.getNumberOfPages(), 20));
            String text = stripper.getText(document).trim();
            return text;
        }
    }

    private String docx(byte[] bytes) throws Exception {
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            StringBuilder out = new StringBuilder();
            document.getParagraphs().forEach(p -> out.append(p.getText()).append('\n'));
            return out.toString();
        }
    }

    private String doc(byte[] bytes) throws Exception {
        try (HWPFDocument document = new HWPFDocument(new ByteArrayInputStream(bytes));
             WordExtractor extractor = new WordExtractor(document)) {
            return extractor.getText();
        }
    }

    private String xlsx(byte[] bytes) throws Exception {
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
        }
    }

    private String pptx(byte[] bytes) throws Exception {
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
        }
    }
}
