package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.intellihire.dto.ResumeJobMatchDTO;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Resume;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ResumeJobMatchingServiceTest {

    private ResumeRepository resumeRepository;
    private JobDescriptionRepository jobDescriptionRepository;
    private ResumeJobMatchingService resumeJobMatchingService;

    @BeforeEach
    void setUp() {
        resumeRepository = mock(ResumeRepository.class);
        jobDescriptionRepository = mock(JobDescriptionRepository.class);
        resumeJobMatchingService = new ResumeJobMatchingService(resumeRepository, jobDescriptionRepository);
    }

    @Test
    void matchResumeWithJob_matchesCaseInsensitivelyAndHandlesSpaces() {
        Resume resume = createResume(1L, "Prem Mishra", "Experienced in java, SPRING\n  Boot, and mysql databases.");
        JobDescription job = createJob(10L, "Backend Developer", "  Java , Spring   Boot , MySQL ");

        when(resumeRepository.findById(1L)).thenReturn(Optional.of(resume));
        when(jobDescriptionRepository.findById(10L)).thenReturn(Optional.of(job));

        ResumeJobMatchDTO result = resumeJobMatchingService.matchResumeWithJob(1L, 10L);

        assertThat(result.getResumeId()).isEqualTo(1L);
        assertThat(result.getJobId()).isEqualTo(10L);
        assertThat(result.getCandidateName()).isEqualTo("Prem Mishra");
        assertThat(result.getJobTitle()).isEqualTo("Backend Developer");
        assertThat(result.getMatchedSkills()).containsExactly("Java", "Spring Boot", "MySQL");
        assertThat(result.getMissingSkills()).isEmpty();
        assertThat(result.getMatchPercentage()).isEqualTo(100.0);
        assertThat(result.getMatchExplanation()).contains("Matched 3 of 3 required skills (100.00%)");
    }

    @Test
    void matchResumeWithJob_deduplicatesRequiredSkillsAndPreservesReadableNames() {
        Resume resume = createResume(2L, "Ananya Sharma", "Skilled in Java and Spring Boot REST APIs.");
        JobDescription job = createJob(20L, "Java Engineer", "Java, Spring Boot, , java,  spring   boot , Docker, docker");

        when(resumeRepository.findById(2L)).thenReturn(Optional.of(resume));
        when(jobDescriptionRepository.findById(20L)).thenReturn(Optional.of(job));

        ResumeJobMatchDTO result = resumeJobMatchingService.matchResumeWithJob(2L, 20L);

        assertThat(result.getMatchedSkills()).containsExactly("Java", "Spring Boot");
        assertThat(result.getMissingSkills()).containsExactly("Docker");
        assertThat(result.getMatchPercentage()).isEqualTo(66.67);
    }

    @Test
    void matchResumeWithJob_avoidsFalseSubstringMatchesBetweenJavaAndJavaScript() {
        Resume resume = createResume(3L, "Rohan Verma", "Frontend engineer using JavaScript, TypeScript, and React.");
        JobDescription job = createJob(30L, "Full Stack Engineer", "Java, JavaScript, SQL, MySQL");

        when(resumeRepository.findById(3L)).thenReturn(Optional.of(resume));
        when(jobDescriptionRepository.findById(30L)).thenReturn(Optional.of(job));

        ResumeJobMatchDTO result = resumeJobMatchingService.matchResumeWithJob(3L, 30L);

        assertThat(result.getMatchedSkills()).containsExactly("JavaScript");
        assertThat(result.getMissingSkills()).containsExactly("Java", "SQL", "MySQL");
        assertThat(result.getMatchPercentage()).isEqualTo(25.0);
    }

    @Test
    void matchResumeWithJob_handlesSpecialCharacterSkillsWithoutFalsePositives() {
        Resume resume = createResume(4L, "Neha Patel", "Systems programming with C++, C#, and .NET Core.");
        JobDescription job = createJob(40L, "Systems Developer", "C, C++, C#, .NET");

        when(resumeRepository.findById(4L)).thenReturn(Optional.of(resume));
        when(jobDescriptionRepository.findById(40L)).thenReturn(Optional.of(job));

        ResumeJobMatchDTO result = resumeJobMatchingService.matchResumeWithJob(4L, 40L);

        assertThat(result.getMatchedSkills()).containsExactly("C++", "C#", ".NET");
        assertThat(result.getMissingSkills()).containsExactly("C");
        assertThat(result.getMatchPercentage()).isEqualTo(75.0);
    }

    @Test
    void matchResumeWithJob_calculatesExactMatchPercentageForPartialMatch() {
        Resume resume = createResume(5L, "Karan Singh", "Built services with Java 21 and PostgreSQL.");
        JobDescription job = createJob(50L, "Backend Engineer", "Java 21, Spring Boot, PostgreSQL, Docker");

        when(resumeRepository.findById(5L)).thenReturn(Optional.of(resume));
        when(jobDescriptionRepository.findById(50L)).thenReturn(Optional.of(job));

        ResumeJobMatchDTO result = resumeJobMatchingService.matchResumeWithJob(5L, 50L);

        assertThat(result.getMatchedSkills()).containsExactly("Java 21", "PostgreSQL");
        assertThat(result.getMissingSkills()).containsExactly("Spring Boot", "Docker");
        assertThat(result.getMatchPercentage()).isEqualTo(50.0);
    }

    @Test
    void matchResumeWithJob_throwsIllegalArgumentWhenResumeTextIsMissingOrEmpty() {
        Resume emptyTextResume = createResume(6L, "Test User", "   ");
        JobDescription job = createJob(60L, "Java Developer", "Java, Spring Boot");

        when(resumeRepository.findById(6L)).thenReturn(Optional.of(emptyTextResume));
        when(jobDescriptionRepository.findById(60L)).thenReturn(Optional.of(job));

        assertThatThrownBy(() -> resumeJobMatchingService.matchResumeWithJob(6L, 60L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("extracted text");
    }

    @Test
    void matchResumeWithJob_throwsIllegalArgumentWhenRequiredSkillsAreMissingOrEmpty() {
        Resume resume = createResume(7L, "Test User", "Java, Spring Boot");
        JobDescription blankSkillsJob = createJob(70L, "Java Developer", " , , \n ");

        when(resumeRepository.findById(7L)).thenReturn(Optional.of(resume));
        when(jobDescriptionRepository.findById(70L)).thenReturn(Optional.of(blankSkillsJob));

        assertThatThrownBy(() -> resumeJobMatchingService.matchResumeWithJob(7L, 70L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("required skills");
    }

    @Test
    void matchResumeWithJob_throwsEntityNotFoundWhenResumeOrJobMissing() {
        when(resumeRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> resumeJobMatchingService.matchResumeWithJob(99L, 1L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("99");

        Resume resume = createResume(1L, "Test User", "Java");
        when(resumeRepository.findById(1L)).thenReturn(Optional.of(resume));
        when(jobDescriptionRepository.findById(88L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> resumeJobMatchingService.matchResumeWithJob(1L, 88L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("88");
    }

    @Test
    void matchResumeWithJob_throwsIllegalArgumentWhenIdsInvalid() {
        assertThatThrownBy(() -> resumeJobMatchingService.matchResumeWithJob(null, 1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Resume ID");
        assertThatThrownBy(() -> resumeJobMatchingService.matchResumeWithJob(1L, 0L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Job ID");

        verifyNoInteractions(resumeRepository, jobDescriptionRepository);
    }

    private Resume createResume(Long id, String candidateName, String extractedText) {
        Resume resume = new Resume(
                candidateName,
                "candidate@example.com",
                "resume.pdf",
                "stored-" + id + ".pdf",
                "application/pdf",
                1024L
        );
        resume.setId(id);
        resume.setExtractedText(extractedText);
        return resume;
    }

    private JobDescription createJob(Long id, String jobTitle, String requiredSkills) {
        JobDescription job = new JobDescription(
                jobTitle,
                "IntelliHire",
                "Job description text",
                requiredSkills,
                "2+ years",
                "Remote",
                "Full-time"
        );
        job.setId(id);
        return job;
    }
}
