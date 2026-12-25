package com.sprintmind.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Extracts plain text from uploaded PDF, DOCX, or TXT project abstract documents.
 */
@Service
public class DocumentTextExtractorService {

    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024; // 10 MB

    public record ExtractedDocument(String fileType, String originalFilename, String text) {}

    public ExtractedDocument extract(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty. Please upload a PDF, DOCX, or TXT document.");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new IllegalArgumentException("File exceeds the 10 MB size limit.");
        }

        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename().trim() : "abstract.txt";
        String lower = originalName.toLowerCase(Locale.ROOT);
        String fileType = detectType(lower, file.getContentType());

        try {
            byte[] bytes = file.getBytes();
            String text = switch (fileType) {
                case "PDF" -> extractPdf(bytes);
                case "DOCX" -> extractDocx(bytes);
                case "TXT" -> new String(bytes, StandardCharsets.UTF_8);
                default -> throw new IllegalArgumentException(
                        "Unsupported file format: " + originalName + ". Only PDF, DOCX, and TXT are supported.");
            };

            String cleaned = text.replace("\u0000", "").replace("\r\n", "\n").replace("\r", "\n").trim();
            if (cleaned.isBlank()) {
                throw new IllegalArgumentException(
                        "Could not extract readable text from " + originalName + ". If it is a scanned PDF, please provide a text-based PDF, DOCX, or TXT file.");
            }
            return new ExtractedDocument(fileType, originalName, cleaned);
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Failed to parse " + fileType + " file '" + originalName + "': " + ex.getMessage());
        }
    }

    private String detectType(String lowerName, String contentType) {
        if (lowerName.endsWith(".pdf")) return "PDF";
        if (lowerName.endsWith(".docx")) return "DOCX";
        if (lowerName.endsWith(".txt") || lowerName.endsWith(".md")) return "TXT";
        if (contentType != null) {
            String ct = contentType.toLowerCase(Locale.ROOT);
            if (ct.contains("pdf")) return "PDF";
            if (ct.contains("wordprocessingml") || ct.contains("docx")) return "DOCX";
            if (ct.startsWith("text/plain")) return "TXT";
        }
        throw new IllegalArgumentException("Unsupported file format. Please upload a .pdf, .docx, or .txt file.");
    }

    private String extractPdf(byte[] bytes) throws Exception {
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            return stripper.getText(doc);
        }
    }

    private String extractDocx(byte[] bytes) throws Exception {
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes));
             XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
            return extractor.getText();
        }
    }
}
