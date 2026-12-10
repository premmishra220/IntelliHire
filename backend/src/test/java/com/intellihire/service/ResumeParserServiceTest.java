package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class ResumeParserServiceTest {

    private static final String DOCX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    @TempDir
    Path tempDir;

    private ResumeParserService resumeParserService;

    @BeforeEach
    void setUp() {
        resumeParserService = new ResumeParserService();
    }

    @Test
    void extractText_extractsTextFromPdfMultipartFile() throws Exception {
        byte[] pdfBytes = createSamplePdf("Jane Doe - Senior Java Engineer");
        MockMultipartFile pdfFile = new MockMultipartFile(
                "file",
                "resume.pdf",
                "application/pdf",
                pdfBytes
        );

        String extracted = resumeParserService.extractText(pdfFile);

        assertThat(extracted).contains("Jane Doe - Senior Java Engineer");
    }

    @Test
    void extractText_extractsTextFromDocxMultipartFile() throws Exception {
        byte[] docxBytes = createSampleDocx("John Smith - Spring Boot Developer");
        MockMultipartFile docxFile = new MockMultipartFile(
                "file",
                "resume.docx",
                DOCX_CONTENT_TYPE,
                docxBytes
        );

        String extracted = resumeParserService.extractText(docxFile);

        assertThat(extracted).contains("John Smith - Spring Boot Developer");
    }

    @Test
    void extractText_extractsTextFromStoredPath() throws Exception {
        Path pdfPath = tempDir.resolve("stored.pdf");
        Files.write(pdfPath, createSamplePdf("Stored PDF Resume Content"));

        String extracted = resumeParserService.extractText(pdfPath);

        assertThat(extracted).contains("Stored PDF Resume Content");
    }

    @Test
    void extractText_rejectsEmptyFile() {
        MockMultipartFile emptyFile = new MockMultipartFile(
                "file",
                "empty.pdf",
                "application/pdf",
                new byte[0]
        );

        assertThatThrownBy(() -> resumeParserService.extractText(emptyFile))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("empty");
    }

    @Test
    void extractText_rejectsUnsupportedFormat() {
        MockMultipartFile txtFile = new MockMultipartFile(
                "file",
                "resume.txt",
                "text/plain",
                "Plain text resume".getBytes()
        );

        assertThatThrownBy(() -> resumeParserService.extractText(txtFile))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported file format");
    }

    @Test
    void extractText_rejectsMismatchedContentType() throws Exception {
        MockMultipartFile mismatchedFile = new MockMultipartFile(
                "file",
                "resume.pdf",
                "text/plain",
                createSamplePdf("Content")
        );

        assertThatThrownBy(() -> resumeParserService.extractText(mismatchedFile))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid content type");
    }

    private byte[] createSamplePdf(String text) throws Exception {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                contentStream.beginText();
                contentStream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                contentStream.newLineAtOffset(50, 700);
                contentStream.showText(text);
                contentStream.endText();
            }
            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] createSampleDocx(String text) throws Exception {
        try (XWPFDocument document = new XWPFDocument();
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            XWPFParagraph paragraph = document.createParagraph();
            XWPFRun run = paragraph.createRun();
            run.setText(text);
            document.write(outputStream);
            return outputStream.toByteArray();
        }
    }
}
