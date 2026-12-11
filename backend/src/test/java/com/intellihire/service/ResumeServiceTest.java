package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.intellihire.entity.AuditAction;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.Resume;
import com.intellihire.repository.CandidateRepository;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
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

class ResumeServiceTest {

    private static final String DOCX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    @TempDir
    Path tempStorageDir;

    private ResumeRepository resumeRepository;
    private ResumeParserService resumeParserService;
    private ResumeService resumeService;

    @BeforeEach
    void setUp() {
        resumeRepository = mock(ResumeRepository.class);
        resumeParserService = spy(new ResumeParserService());
        resumeService = new ResumeService(resumeRepository, resumeParserService, tempStorageDir.toString());
    }

    @Test
    void uploadResume_acceptsValidPdfStoresFileAndExtractsText() throws Exception {
        byte[] content = createSamplePdf("Jane Doe - Java Backend Engineer");
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "Jane_Resume.PDF",
                "application/pdf",
                content
        );
        when(resumeRepository.save(any(Resume.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Resume saved = resumeService.uploadResume(file, "  Jane Doe  ", "  Jane.Doe@Example.COM ");

        assertThat(saved.getCandidateName()).isEqualTo("Jane Doe");
        assertThat(saved.getEmail()).isEqualTo("jane.doe@example.com");
        assertThat(saved.getOriginalFileName()).isEqualTo("Jane_Resume.PDF");
        assertThat(saved.getStoredFileName()).matches("^[0-9a-fA-F-]{36}\\.pdf$");
        assertThat(saved.getFileType()).isEqualTo("application/pdf");
        assertThat(saved.getFileSize()).isEqualTo(content.length);
        assertThat(saved.getExtractedText()).contains("Jane Doe - Java Backend Engineer");

        Path storedFile = tempStorageDir.resolve(saved.getStoredFileName());
        assertThat(Files.exists(storedFile)).isTrue();
        assertThat(Files.readAllBytes(storedFile)).isEqualTo(content);
        verify(resumeRepository).save(any(Resume.class));
        verify(resumeParserService).extractText(storedFile);
    }

    @Test
    void uploadResume_acceptsValidDocxFileAndExtractsText() throws Exception {
        byte[] content = createSampleDocx("John Smith - Spring Boot Developer");
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "cv.docx",
                DOCX_CONTENT_TYPE,
                content
        );
        when(resumeRepository.save(any(Resume.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Resume saved = resumeService.uploadResume(file, "John", "john@example.com");

        Path storedFile = tempStorageDir.resolve(saved.getStoredFileName());
        assertThat(saved.getStoredFileName()).matches("^[0-9a-fA-F-]{36}\\.docx$");
        assertThat(saved.getFileType()).isEqualTo(DOCX_CONTENT_TYPE);
        assertThat(saved.getExtractedText()).contains("John Smith - Spring Boot Developer");
        assertThat(Files.exists(storedFile)).isTrue();
        verify(resumeRepository).save(any(Resume.class));
        verify(resumeParserService).extractText(storedFile);
    }

    @Test
    void uploadResume_handlesUnreadablePdfGracefullyWithoutFailingUpload() {
        byte[] corruptedPdfBytes = "not a valid pdf binary".getBytes();
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "corrupted.pdf",
                "application/pdf",
                corruptedPdfBytes
        );
        when(resumeRepository.save(any(Resume.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Resume saved = resumeService.uploadResume(file, "Jane", "jane@example.com");

        Path storedFile = tempStorageDir.resolve(saved.getStoredFileName());
        assertThat(saved.getExtractedText()).isNull();
        assertThat(Files.exists(storedFile)).isTrue();
        verify(resumeRepository).save(any(Resume.class));
        verify(resumeParserService).extractText(storedFile);
    }

    @Test
    void uploadResume_handlesBlankPdfDocumentGracefully() throws Exception {
        byte[] blankPdfBytes = createBlankPdf();
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "blank.pdf",
                "application/pdf",
                blankPdfBytes
        );
        when(resumeRepository.save(any(Resume.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Resume saved = resumeService.uploadResume(file, "Jane", "jane@example.com");

        Path storedFile = tempStorageDir.resolve(saved.getStoredFileName());
        assertThat(saved.getExtractedText()).isNull();
        assertThat(Files.exists(storedFile)).isTrue();
        verify(resumeRepository).save(any(Resume.class));
        verify(resumeParserService).extractText(storedFile);
    }

    @Test
    void uploadResume_rejectsEmptyFile() {
        MockMultipartFile emptyFile = new MockMultipartFile(
                "file",
                "empty.pdf",
                "application/pdf",
                new byte[0]
        );

        assertThatThrownBy(() -> resumeService.uploadResume(emptyFile, "Jane", "jane@example.com"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("empty");

        verifyNoInteractions(resumeRepository);
        verifyNoInteractions(resumeParserService);
    }

    @Test
    void uploadResume_rejectsUnsupportedExtension() {
        MockMultipartFile txtFile = new MockMultipartFile(
                "file",
                "resume.txt",
                "text/plain",
                "plain text".getBytes()
        );

        assertThatThrownBy(() -> resumeService.uploadResume(txtFile, "Jane", "jane@example.com"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Only PDF and DOCX");

        verifyNoInteractions(resumeRepository);
        verifyNoInteractions(resumeParserService);
    }

    @Test
    void uploadResume_rejectsMismatchedContentType() {
        MockMultipartFile spoofedPdf = new MockMultipartFile(
                "file",
                "resume.pdf",
                "text/plain",
                "not a pdf".getBytes()
        );

        assertThatThrownBy(() -> resumeService.uploadResume(spoofedPdf, "Jane", "jane@example.com"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid content type");

        verifyNoInteractions(resumeRepository);
        verifyNoInteractions(resumeParserService);
    }

    @Test
    void uploadResume_rejectsFileExceeding5Mb() {
        byte[] oversized = new byte[(int) ResumeService.MAX_FILE_SIZE_BYTES + 1];
        MockMultipartFile largePdf = new MockMultipartFile(
                "file",
                "large.pdf",
                "application/pdf",
                oversized
        );

        assertThatThrownBy(() -> resumeService.uploadResume(largePdf, "Jane", "jane@example.com"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("5 MB");

        verifyNoInteractions(resumeRepository);
        verifyNoInteractions(resumeParserService);
    }

    @Test
    void uploadResume_deletesStoredFileWhenRepositoryFails() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "resume.pdf",
                "application/pdf",
                "pdf bytes".getBytes()
        );
        when(resumeRepository.save(any(Resume.class))).thenThrow(new RuntimeException("DB error"));

        assertThatThrownBy(() -> resumeService.uploadResume(file, "Jane", "jane@example.com"))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("DB error");

        try (var files = Files.list(tempStorageDir)) {
            assertThat(files).isEmpty();
        }
    }

    @Test
    void uploadResume_withCandidateIdAndMatchingEmailLinksCandidate() throws Exception {
        CandidateRepository candidateRepository = mock(CandidateRepository.class);
        ResumeService linkingService = new ResumeService(
                resumeRepository,
                resumeParserService,
                candidateRepository,
                tempStorageDir.toString()
        );
        Candidate candidate = new Candidate("Prem Mishra", "prem@example.com", null, "Pune", null, null, null);
        candidate.setId(5L);

        when(candidateRepository.findById(5L)).thenReturn(Optional.of(candidate));
        when(candidateRepository.findByEmailIgnoreCase("prem@example.com")).thenReturn(Optional.of(candidate));
        when(resumeRepository.save(any(Resume.class))).thenAnswer(inv -> inv.getArgument(0));

        byte[] content = createSamplePdf("Prem Mishra Java Spring Boot");
        MockMultipartFile file = new MockMultipartFile("file", "cv.pdf", "application/pdf", content);

        Resume linkedById = linkingService.uploadResume(file, null, null, 5L);
        assertThat(linkedById.getCandidate()).isEqualTo(candidate);
        assertThat(linkedById.getCandidateName()).isEqualTo("Prem Mishra");
        assertThat(linkedById.getEmail()).isEqualTo("prem@example.com");

        Resume linkedByEmail = linkingService.uploadResume(file, "Prem Mishra", "PREM@example.com");
        assertThat(linkedByEmail.getCandidate()).isEqualTo(candidate);

        when(candidateRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> linkingService.uploadResume(file, null, null, 99L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void deleteResume_deletesFileAndAuditsOrRejectsIfReferencedByApplications() throws Exception {
        CandidateRepository candidateRepository = mock(CandidateRepository.class);
        JobApplicationRepository jobApplicationRepository = mock(JobApplicationRepository.class);
        AuditService auditService = mock(AuditService.class);
        ResumeService fullService = new ResumeService(
                resumeRepository,
                resumeParserService,
                candidateRepository,
                jobApplicationRepository,
                auditService,
                tempStorageDir.toString()
        );

        Path storedFile = Files.writeString(tempStorageDir.resolve("stored-delete.pdf"), "pdf");
        Resume resume = new Resume("Prem Mishra", "prem@example.com", "cv.pdf", "stored-delete.pdf", "application/pdf", 3L);
        resume.setId(44L);

        when(resumeRepository.findById(44L)).thenReturn(Optional.of(resume));
        when(jobApplicationRepository.existsByResumeId(44L)).thenReturn(true);

        assertThatThrownBy(() -> fullService.deleteResume(44L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("existing job applications");
        verify(resumeRepository, never()).delete(any(Resume.class));

        when(jobApplicationRepository.existsByResumeId(44L)).thenReturn(false);
        fullService.deleteResume(44L);

        verify(resumeRepository).delete(resume);
        assertThat(Files.exists(storedFile)).isFalse();
        verify(auditService).record(eq(AuditAction.RESUME_DELETED), eq("Resume"), eq(44L), any(String.class));
    }

    @Test
    void uploadAndDeleteResume_synchronizesAndCleansUpEmbeddings() throws Exception {
        CandidateRepository candidateRepository = mock(CandidateRepository.class);
        JobApplicationRepository jobApplicationRepository = mock(JobApplicationRepository.class);
        AuditService auditService = mock(AuditService.class);
        EmbeddingService embeddingService = mock(EmbeddingService.class);
        ResumeService fullService = new ResumeService(
                resumeRepository,
                resumeParserService,
                candidateRepository,
                jobApplicationRepository,
                auditService,
                embeddingService,
                tempStorageDir.toString()
        );

        byte[] pdfBytes = createSamplePdf("Java Spring Boot developer");
        MockMultipartFile file = new MockMultipartFile("file", "cv.pdf", "application/pdf", pdfBytes);
        when(resumeRepository.save(any(Resume.class))).thenAnswer(inv -> {
            Resume r = inv.getArgument(0);
            r.setId(88L);
            return r;
        });

        Resume uploaded = fullService.uploadResume(file, "Prem", "prem@example.com");
        verify(embeddingService).syncResumeEmbeddingsSafely(uploaded);

        when(resumeRepository.findById(88L)).thenReturn(Optional.of(uploaded));
        when(jobApplicationRepository.existsByResumeId(88L)).thenReturn(false);
        fullService.deleteResume(88L);
        verify(embeddingService).deleteResumeEmbeddings(88L);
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

    private byte[] createBlankPdf() throws Exception {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            document.addPage(new PDPage());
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
