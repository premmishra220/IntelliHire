package com.intellihire.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ooxml.POIXMLException;
import org.apache.poi.openxml4j.exceptions.OLE2NotOfficeXmlFileException;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Service responsible for extracting plain text content from PDF and DOCX resume files.
 */
@Service
public class ResumeParserService {

    private static final String PDF_EXTENSION = "pdf";
    private static final String DOCX_EXTENSION = "docx";
    private static final String PDF_CONTENT_TYPE = "application/pdf";
    private static final String DOCX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private static final Map<String, String> SUPPORTED_TYPES = Map.of(
            PDF_EXTENSION, PDF_CONTENT_TYPE,
            DOCX_EXTENSION, DOCX_CONTENT_TYPE
    );

    /**
     * Detects the file format of the uploaded resume and extracts its text content.
     *
     * @param file uploaded multipart PDF or DOCX file
     * @return extracted plain text trimmed of leading/trailing whitespace
     * @throws IllegalArgumentException if the file is empty or in an unsupported format
     */
    public String extractText(MultipartFile file) {
        validateMultipartFile(file);
        String extension = detectExtension(file.getOriginalFilename(), file.getContentType());
        return switch (extension) {
            case PDF_EXTENSION -> extractTextFromPdf(file);
            case DOCX_EXTENSION -> extractTextFromDocx(file);
            default -> throw new IllegalArgumentException("Unsupported file format. Only PDF and DOCX are supported");
        };
    }

    /**
     * Detects the file format of a stored resume file and extracts its text content.
     *
     * @param filePath path to the stored PDF or DOCX file
     * @return extracted plain text trimmed of leading/trailing whitespace
     * @throws IllegalArgumentException if the file is missing, empty, or in an unsupported format
     */
    public String extractText(Path filePath) {
        validateFilePath(filePath);
        String extension = detectExtension(filePath.getFileName().toString(), null);
        return switch (extension) {
            case PDF_EXTENSION -> extractTextFromPdf(filePath);
            case DOCX_EXTENSION -> extractTextFromDocx(filePath);
            default -> throw new IllegalArgumentException("Unsupported file format. Only PDF and DOCX are supported");
        };
    }

    /**
     * Extracts text from an uploaded PDF file using Apache PDFBox.
     *
     * @param file uploaded multipart PDF file
     * @return extracted plain text
     */
    public String extractTextFromPdf(MultipartFile file) {
        validateMultipartFile(file);
        try {
            return extractPdfText(file.getBytes());
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read PDF file bytes", ex);
        }
    }

    /**
     * Extracts text from a PDF file on disk using Apache PDFBox.
     *
     * @param filePath path to the PDF file
     * @return extracted plain text
     */
    public String extractTextFromPdf(Path filePath) {
        validateFilePath(filePath);
        try {
            return extractPdfText(Files.readAllBytes(filePath));
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read PDF file from path: " + filePath, ex);
        }
    }

    /**
     * Extracts text from an uploaded DOCX file using Apache POI.
     *
     * @param file uploaded multipart DOCX file
     * @return extracted plain text
     */
    public String extractTextFromDocx(MultipartFile file) {
        validateMultipartFile(file);
        try (InputStream inputStream = file.getInputStream()) {
            return extractDocxText(inputStream);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read DOCX file stream", ex);
        }
    }

    /**
     * Extracts text from a DOCX file on disk using Apache POI.
     *
     * @param filePath path to the DOCX file
     * @return extracted plain text
     */
    public String extractTextFromDocx(Path filePath) {
        validateFilePath(filePath);
        try (InputStream inputStream = Files.newInputStream(filePath)) {
            return extractDocxText(inputStream);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read DOCX file from path: " + filePath, ex);
        }
    }

    private String extractPdfText(byte[] pdfBytes) {
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            PDFTextStripper textStripper = new PDFTextStripper();
            textStripper.setSortByPosition(true);
            return normalizeExtractedText(textStripper.getText(document));
        } catch (InvalidPasswordException ex) {
            throw new IllegalArgumentException("Encrypted PDF files cannot be parsed", ex);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to extract text from PDF file", ex);
        }
    }

    private String extractDocxText(InputStream inputStream) {
        try (XWPFDocument document = new XWPFDocument(inputStream);
             XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
            return normalizeExtractedText(extractor.getText());
        } catch (OLE2NotOfficeXmlFileException | POIXMLException ex) {
            throw new IllegalArgumentException("Invalid or corrupted DOCX file", ex);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to extract text from DOCX file", ex);
        }
    }

    private void validateMultipartFile(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new IllegalArgumentException("Resume file must not be empty");
        }
    }

    private void validateFilePath(Path filePath) {
        if (filePath == null || !Files.exists(filePath) || !Files.isRegularFile(filePath)) {
            throw new IllegalArgumentException("Resume file does not exist");
        }
        try {
            if (Files.size(filePath) <= 0) {
                throw new IllegalArgumentException("Resume file must not be empty");
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to inspect resume file size: " + filePath, ex);
        }
    }

    private String detectExtension(String filename, String contentType) {
        String extension = extractExtension(filename);
        String expectedContentType = SUPPORTED_TYPES.get(extension);

        if (expectedContentType != null) {
            String normalizedContentType = normalizeContentType(contentType);
            if (!normalizedContentType.isEmpty()
                    && !"application/octet-stream".equals(normalizedContentType)
                    && !expectedContentType.equals(normalizedContentType)) {
                throw new IllegalArgumentException(
                        "Invalid content type '" + contentType + "' for ." + extension + " file"
                );
            }
            return extension;
        }

        if (filename == null || filename.isBlank()) {
            String normalizedContentType = normalizeContentType(contentType);
            if (PDF_CONTENT_TYPE.equals(normalizedContentType)) {
                return PDF_EXTENSION;
            }
            if (DOCX_CONTENT_TYPE.equals(normalizedContentType)) {
                return DOCX_EXTENSION;
            }
        }

        throw new IllegalArgumentException("Unsupported file format. Only PDF and DOCX files are supported");
    }

    private String extractExtension(String filename) {
        if (filename == null || filename.isBlank()) {
            return "";
        }
        int lastDot = filename.lastIndexOf('.');
        if (lastDot <= 0 || lastDot == filename.length() - 1) {
            return "";
        }
        return filename.substring(lastDot + 1).trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeContentType(String contentType) {
        if (contentType == null) {
            return "";
        }
        int parameterSeparator = contentType.indexOf(';');
        String baseType = parameterSeparator >= 0 ? contentType.substring(0, parameterSeparator) : contentType;
        return baseType.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeExtractedText(String text) {
        return text == null ? "" : text.trim();
    }
}
