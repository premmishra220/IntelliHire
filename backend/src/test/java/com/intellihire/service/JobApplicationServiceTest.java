package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.intellihire.dto.ApplicationStatusUpdateDTO;
import com.intellihire.dto.JobApplicationRequestDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.JobApplication;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Recruiter;
import com.intellihire.entity.Resume;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.CandidateRepository;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class JobApplicationServiceTest {

    private JobApplicationRepository jobApplicationRepository;
    private CandidateRepository candidateRepository;
    private JobDescriptionRepository jobDescriptionRepository;
    private ResumeRepository resumeRepository;
    private JobApplicationService jobApplicationService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        jobApplicationRepository = mock(JobApplicationRepository.class);
        candidateRepository = mock(CandidateRepository.class);
        jobDescriptionRepository = mock(JobDescriptionRepository.class);
        resumeRepository = mock(ResumeRepository.class);
        jobApplicationService = new JobApplicationService(
                jobApplicationRepository,
                candidateRepository,
                jobDescriptionRepository,
                resumeRepository
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createApplication_persistsWithAppliedStatusAndReturnsDto() {
        Candidate candidate = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        JobDescription job = sampleJob(2L, "Java Backend Developer", "Google");
        Resume resume = sampleResume(6L, "Prem_Resume.pdf", candidate);

        when(candidateRepository.findById(1L)).thenReturn(Optional.of(candidate));
        when(jobDescriptionRepository.findById(2L)).thenReturn(Optional.of(job));
        when(resumeRepository.findById(6L)).thenReturn(Optional.of(resume));
        when(jobApplicationRepository.existsByCandidateIdAndJobDescriptionId(1L, 2L)).thenReturn(false);
        when(jobApplicationRepository.save(any(JobApplication.class))).thenAnswer(inv -> {
            JobApplication saved = inv.getArgument(0);
            saved.setId(10L);
            LocalDateTime now = LocalDateTime.of(2026, 12, 10, 21, 25);
            saved.setAppliedAt(now);
            saved.setUpdatedAt(now);
            return saved;
        });

        JobApplicationResponseDTO response = jobApplicationService.createApplication(
                new JobApplicationRequestDTO(1L, 2L, 6L)
        );

        assertThat(response.getId()).isEqualTo(10L);
        assertThat(response.getCandidateId()).isEqualTo(1L);
        assertThat(response.getCandidateName()).isEqualTo("Prem Mishra");
        assertThat(response.getJobId()).isEqualTo(2L);
        assertThat(response.getJobTitle()).isEqualTo("Java Backend Developer");
        assertThat(response.getResumeId()).isEqualTo(6L);
        assertThat(response.getResumeFileName()).isEqualTo("Prem_Resume.pdf");
        assertThat(response.getStatus()).isEqualTo(ApplicationStatus.APPLIED);
        verify(jobApplicationRepository).save(any(JobApplication.class));
    }

    @Test
    void createApplication_rejectsDuplicateApplicationForSameCandidateAndJob() {
        Candidate candidate = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        JobDescription job = sampleJob(2L, "Java Backend Developer", "Google");
        Resume resume = sampleResume(6L, "Prem_Resume.pdf", candidate);

        when(candidateRepository.findById(1L)).thenReturn(Optional.of(candidate));
        when(jobDescriptionRepository.findById(2L)).thenReturn(Optional.of(job));
        when(resumeRepository.findById(6L)).thenReturn(Optional.of(resume));
        when(jobApplicationRepository.existsByCandidateIdAndJobDescriptionId(1L, 2L)).thenReturn(true);

        assertThatThrownBy(() -> jobApplicationService.createApplication(new JobApplicationRequestDTO(1L, 2L, 6L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already applied");

        verify(jobApplicationRepository, never()).save(any());
    }

    @Test
    void createApplication_rejectsResumeOwnedByDifferentCandidate() {
        Candidate applicant = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        Candidate otherCandidate = sampleCandidate(9L, "Other Candidate", "other@example.com");
        JobDescription job = sampleJob(2L, "Java Backend Developer", "Google");
        Resume otherResume = sampleResume(7L, "Other.pdf", otherCandidate);

        when(candidateRepository.findById(1L)).thenReturn(Optional.of(applicant));
        when(jobDescriptionRepository.findById(2L)).thenReturn(Optional.of(job));
        when(resumeRepository.findById(7L)).thenReturn(Optional.of(otherResume));

        assertThatThrownBy(() -> jobApplicationService.createApplication(new JobApplicationRequestDTO(1L, 2L, 7L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("belongs to another candidate");

        verify(jobApplicationRepository, never()).save(any());
    }

    @Test
    void createApplication_throwsEntityNotFoundWhenCandidateJobOrResumeMissing() {
        when(candidateRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> jobApplicationService.createApplication(new JobApplicationRequestDTO(99L, 2L, 6L)))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("Candidate not found");

        Candidate candidate = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        when(candidateRepository.findById(1L)).thenReturn(Optional.of(candidate));
        when(jobDescriptionRepository.findById(88L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> jobApplicationService.createApplication(new JobApplicationRequestDTO(1L, 88L, 6L)))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("Job description not found");

        JobDescription job = sampleJob(2L, "Java Backend Developer", "Google");
        when(jobDescriptionRepository.findById(2L)).thenReturn(Optional.of(job));
        when(resumeRepository.findById(77L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> jobApplicationService.createApplication(new JobApplicationRequestDTO(1L, 2L, 77L)))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("Resume not found");
    }

    @Test
    void getApplications_supportsAllByIdByCandidateAndByJob() {
        Candidate candidate = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        JobDescription job = sampleJob(2L, "Java Backend Developer", "Google");
        Resume resume = sampleResume(6L, "Prem_Resume.pdf", candidate);
        JobApplication application = sampleApplication(10L, candidate, job, resume, ApplicationStatus.APPLIED);

        when(jobApplicationRepository.findAll()).thenReturn(List.of(application));
        when(jobApplicationRepository.findById(10L)).thenReturn(Optional.of(application));
        when(candidateRepository.existsById(1L)).thenReturn(true);
        when(jobApplicationRepository.findByCandidateId(1L)).thenReturn(List.of(application));
        when(jobDescriptionRepository.existsById(2L)).thenReturn(true);
        when(jobApplicationRepository.findByJobDescriptionId(2L)).thenReturn(List.of(application));

        assertThat(jobApplicationService.getAllApplications()).hasSize(1);
        assertThat(jobApplicationService.getApplicationById(10L).getId()).isEqualTo(10L);
        assertThat(jobApplicationService.getApplicationsByCandidate(1L)).hasSize(1);
        assertThat(jobApplicationService.getApplicationsByJob(2L)).hasSize(1);

        when(candidateRepository.existsById(99L)).thenReturn(false);
        assertThatThrownBy(() -> jobApplicationService.getApplicationsByCandidate(99L))
                .isInstanceOf(EntityNotFoundException.class);

        when(jobDescriptionRepository.existsById(88L)).thenReturn(false);
        assertThatThrownBy(() -> jobApplicationService.getApplicationsByJob(88L))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void updateApplicationStatus_transitionsStatusAndSaves() {
        Candidate candidate = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        JobDescription job = sampleJob(2L, "Java Backend Developer", "Google");
        Resume resume = sampleResume(6L, "Prem_Resume.pdf", candidate);
        JobApplication application = sampleApplication(10L, candidate, job, resume, ApplicationStatus.APPLIED);

        when(jobApplicationRepository.findById(10L)).thenReturn(Optional.of(application));
        when(jobApplicationRepository.save(any(JobApplication.class))).thenAnswer(inv -> inv.getArgument(0));

        JobApplicationResponseDTO shortlisted = jobApplicationService.updateApplicationStatus(
                10L, new ApplicationStatusUpdateDTO(ApplicationStatus.SHORTLISTED)
        );
        assertThat(shortlisted.getStatus()).isEqualTo(ApplicationStatus.SHORTLISTED);

        JobApplicationResponseDTO interview = jobApplicationService.updateApplicationStatus(
                10L, new ApplicationStatusUpdateDTO(ApplicationStatus.INTERVIEW)
        );
        assertThat(interview.getStatus()).isEqualTo(ApplicationStatus.INTERVIEW);

        JobApplicationResponseDTO selected = jobApplicationService.updateApplicationStatus(
                10L, new ApplicationStatusUpdateDTO(ApplicationStatus.SELECTED)
        );
        assertThat(selected.getStatus()).isEqualTo(ApplicationStatus.SELECTED);
    }

    @Test
    void deleteApplication_andInvalidInputs_handledSafely() {
        Candidate candidate = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        JobDescription job = sampleJob(2L, "Java Backend Developer", "Google");
        Resume resume = sampleResume(6L, "Prem_Resume.pdf", candidate);
        JobApplication application = sampleApplication(10L, candidate, job, resume, ApplicationStatus.REJECTED);

        when(jobApplicationRepository.findById(10L)).thenReturn(Optional.of(application));
        jobApplicationService.deleteApplication(10L);
        verify(jobApplicationRepository).delete(application);

        assertThatThrownBy(() -> jobApplicationService.getApplicationById(0L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> jobApplicationService.updateApplicationStatus(10L, new ApplicationStatusUpdateDTO(null)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(candidateRepository, jobDescriptionRepository, resumeRepository);
    }

    @Test
    void updateApplicationStatus_rejectsInvalidWorkflowTransitions() {
        Candidate candidate = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        JobDescription job = sampleJob(2L, "Java Backend Developer", "Google");
        Resume resume = sampleResume(6L, "Prem_Resume.pdf", candidate);
        JobApplication rejectedApp = sampleApplication(10L, candidate, job, resume, ApplicationStatus.REJECTED);

        when(jobApplicationRepository.findById(10L)).thenReturn(Optional.of(rejectedApp));

        assertThatThrownBy(() -> jobApplicationService.updateApplicationStatus(
                10L, new ApplicationStatusUpdateDTO(ApplicationStatus.SELECTED)
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid application status transition");
    }

    @Test
    void recruiterOwnership_enforcesScopedAccessAndBlocksCrossRecruiterModification() {
        User ownerUser = new User("R1", "r1@acme.com", "hash", Role.RECRUITER);
        Recruiter owner = new Recruiter(ownerUser, "Acme", null, null, null, null, null, null);
        owner.setId(1L);

        Candidate candidate = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        JobDescription ownedJob = sampleJob(2L, "Java Backend Developer", "Acme");
        ownedJob.setRecruiter(owner);
        Resume resume = sampleResume(6L, "Prem_Resume.pdf", candidate);
        JobApplication application = sampleApplication(10L, candidate, ownedJob, resume, ApplicationStatus.APPLIED);

        when(jobApplicationRepository.findById(10L)).thenReturn(Optional.of(application));
        when(jobDescriptionRepository.findById(2L)).thenReturn(Optional.of(ownedJob));
        when(jobApplicationRepository.findByJobDescriptionRecruiterUserEmailIgnoreCase("r1@acme.com"))
                .thenReturn(List.of(application));

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "r1@acme.com", null, List.of(new SimpleGrantedAuthority("ROLE_RECRUITER"))
        ));
        assertThat(jobApplicationService.getAllApplications()).hasSize(1);
        assertThat(jobApplicationService.getApplicationById(10L).getId()).isEqualTo(10L);

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "r2@other.com", null, List.of(new SimpleGrantedAuthority("ROLE_RECRUITER"))
        ));
        assertThatThrownBy(() -> jobApplicationService.getApplicationById(10L))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> jobApplicationService.getApplicationsByJob(2L))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> jobApplicationService.updateApplicationStatus(
                10L, new ApplicationStatusUpdateDTO(ApplicationStatus.SHORTLISTED)
        ))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void emailNotifications_sendOnCreateAndStatusChangeWithoutDuplicates() {
        EmailService emailService = mock(EmailService.class);
        JobApplicationService serviceWithEmail = new JobApplicationService(
                jobApplicationRepository,
                candidateRepository,
                jobDescriptionRepository,
                resumeRepository,
                emailService
        );

        User ownerUser = new User("Alice Recruiter", "alice@acme.com", "hash", Role.RECRUITER);
        Recruiter owner = new Recruiter(ownerUser, "Acme Hiring", null, null, null, null, null, null);
        owner.setId(5L);

        Candidate candidate = sampleCandidate(1L, "Prem Mishra", "prem@example.com");
        JobDescription job = sampleJob(2L, "Java Backend Developer", "Acme Hiring");
        job.setRecruiter(owner);
        Resume resume = sampleResume(6L, "Prem_Resume.pdf", candidate);
        JobApplication savedApp = sampleApplication(10L, candidate, job, resume, ApplicationStatus.APPLIED);

        when(candidateRepository.findById(1L)).thenReturn(Optional.of(candidate));
        when(jobDescriptionRepository.findById(2L)).thenReturn(Optional.of(job));
        when(resumeRepository.findById(6L)).thenReturn(Optional.of(resume));
        when(jobApplicationRepository.existsByCandidateIdAndJobDescriptionId(1L, 2L)).thenReturn(false);
        when(jobApplicationRepository.save(any(JobApplication.class))).thenReturn(savedApp);
        when(jobApplicationRepository.findById(10L)).thenReturn(Optional.of(savedApp));

        serviceWithEmail.createApplication(new JobApplicationRequestDTO(1L, 2L, 6L));

        verify(emailService).sendJobApplicationConfirmation(
                "prem@example.com", "Prem Mishra", 10L, "Java Backend Developer", "Acme Hiring",
                "Prem_Resume.pdf", ApplicationStatus.APPLIED
        );
        verify(emailService).sendNewApplicationRecruiterNotification(
                "alice@acme.com", "Alice Recruiter", 10L, "Java Backend Developer", "Acme Hiring",
                "Prem Mishra", "prem@example.com", "Prem_Resume.pdf"
        );

        // Unchanged status must NOT emit a duplicate status-update email
        serviceWithEmail.updateApplicationStatus(10L, new ApplicationStatusUpdateDTO(ApplicationStatus.APPLIED));
        verify(emailService, never()).sendApplicationStatusUpdate(any(), any(), any(), any(), any(), any(), any());

        // Real transition sends exactly one update email
        serviceWithEmail.updateApplicationStatus(10L, new ApplicationStatusUpdateDTO(ApplicationStatus.SHORTLISTED));
        verify(emailService).sendApplicationStatusUpdate(
                "prem@example.com", "Prem Mishra", 10L, "Java Backend Developer", "Acme Hiring",
                ApplicationStatus.APPLIED, ApplicationStatus.SHORTLISTED
        );
    }

    private Candidate sampleCandidate(Long id, String name, String email) {
        Candidate candidate = new Candidate(name, email, null, "Pune", "1 year", "Backend Dev", "B.Tech");
        candidate.setId(id);
        return candidate;
    }

    private JobDescription sampleJob(Long id, String title, String company) {
        JobDescription job = new JobDescription(title, company, "Spring Boot APIs", "Java, Spring Boot", "1 yr", "Pune", "Full Time");
        job.setId(id);
        return job;
    }

    private Resume sampleResume(Long id, String fileName, Candidate owner) {
        Resume resume = new Resume(owner.getFullName(), owner.getEmail(), fileName, "stored-" + id + ".pdf", "application/pdf", 1024L);
        resume.setId(id);
        resume.setCandidate(owner);
        return resume;
    }

    private JobApplication sampleApplication(
            Long id,
            Candidate candidate,
            JobDescription job,
            Resume resume,
            ApplicationStatus status
    ) {
        JobApplication application = new JobApplication(candidate, job, resume, status);
        application.setId(id);
        LocalDateTime now = LocalDateTime.of(2026, 12, 10, 21, 25);
        application.setAppliedAt(now);
        application.setUpdatedAt(now);
        return application;
    }
}
