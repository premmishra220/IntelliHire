package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.JobDescriptionResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.RecruiterRequestDTO;
import com.intellihire.dto.RecruiterResponseDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.JobApplication;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Recruiter;
import com.intellihire.entity.Resume;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.RecruiterRepository;
import com.intellihire.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

class RecruiterServiceTest {

    private RecruiterRepository recruiterRepository;
    private UserRepository userRepository;
    private JobDescriptionRepository jobDescriptionRepository;
    private JobApplicationRepository jobApplicationRepository;
    private RecruiterService recruiterService;

    @BeforeEach
    void setUp() {
        recruiterRepository = mock(RecruiterRepository.class);
        userRepository = mock(UserRepository.class);
        jobDescriptionRepository = mock(JobDescriptionRepository.class);
        jobApplicationRepository = mock(JobApplicationRepository.class);
        recruiterService = new RecruiterService(
                recruiterRepository,
                userRepository,
                jobDescriptionRepository,
                jobApplicationRepository
        );
    }

    @Test
    void createProfile_linksToRecruiterUserAndNormalizesFields() {
        User recruiterUser = new User("Riya Verma", "riya@company.com", "hash", Role.RECRUITER);
        recruiterUser.setId(10L);

        RecruiterRequestDTO request = new RecruiterRequestDTO(
                "  Acme AI Labs  ",
                "  https://acme.ai ",
                "  AI hiring startup  ",
                " Software ",
                " Bengaluru ",
                " Talent Lead ",
                " +91 9876543210 "
        );

        when(userRepository.findByEmailIgnoreCase("riya@company.com")).thenReturn(Optional.of(recruiterUser));
        when(recruiterRepository.existsByUserId(10L)).thenReturn(false);
        when(recruiterRepository.save(any(Recruiter.class))).thenAnswer(inv -> {
            Recruiter saved = inv.getArgument(0);
            saved.setId(1L);
            saved.setCreatedAt(LocalDateTime.now());
            saved.setUpdatedAt(LocalDateTime.now());
            return saved;
        });

        RecruiterResponseDTO response = recruiterService.createProfile("RIYA@company.com", request);

        assertThat(response.getId()).isEqualTo(1L);
        assertThat(response.getUserId()).isEqualTo(10L);
        assertThat(response.getCompanyName()).isEqualTo("Acme AI Labs");
        assertThat(response.getCompanyWebsite()).isEqualTo("https://acme.ai");
        assertThat(response.getRecruiterDesignation()).isEqualTo("Talent Lead");
    }

    @Test
    void createProfile_rejectsDuplicateProfileAndNonRecruiterUsers() {
        User candidateUser = new User("Cand", "cand@example.com", "hash", Role.CANDIDATE);
        candidateUser.setId(20L);
        when(userRepository.findByEmailIgnoreCase("cand@example.com")).thenReturn(Optional.of(candidateUser));

        RecruiterRequestDTO request = new RecruiterRequestDTO("Acme", null, null, null, null, null, null);
        assertThatThrownBy(() -> recruiterService.createProfile("cand@example.com", request))
                .isInstanceOf(AccessDeniedException.class);

        User recruiterUser = new User("Riya", "riya@company.com", "hash", Role.RECRUITER);
        recruiterUser.setId(10L);
        when(userRepository.findByEmailIgnoreCase("riya@company.com")).thenReturn(Optional.of(recruiterUser));
        when(recruiterRepository.existsByUserId(10L)).thenReturn(true);

        assertThatThrownBy(() -> recruiterService.createProfile("riya@company.com", request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");

        verify(recruiterRepository, never()).save(any());
    }

    @Test
    void getMyProfileAndUpdateMyProfile_workForOwner() {
        User recruiterUser = new User("Riya Verma", "riya@company.com", "hash", Role.RECRUITER);
        recruiterUser.setId(10L);
        Recruiter recruiter = sampleRecruiter(1L, recruiterUser, "Old Corp");

        when(recruiterRepository.findByUserEmailIgnoreCase("riya@company.com")).thenReturn(Optional.of(recruiter));
        when(recruiterRepository.save(any(Recruiter.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(recruiterService.getMyProfile("riya@company.com").getCompanyName()).isEqualTo("Old Corp");

        RecruiterRequestDTO update = new RecruiterRequestDTO(
                "New Corp", "https://newcorp.io", "Updated desc", "FinTech", "Pune", "Hiring Manager", "hr@newcorp.io"
        );
        RecruiterResponseDTO updated = recruiterService.updateMyProfile("riya@company.com", update);

        assertThat(updated.getCompanyName()).isEqualTo("New Corp");
        assertThat(updated.getCompanyLocation()).isEqualTo("Pune");
        assertThat(updated.getRecruiterDesignation()).isEqualTo("Hiring Manager");
    }

    @Test
    void getRecruiterById_enforcesOwnershipForNonAdmins() {
        User ownerUser = new User("Riya", "riya@company.com", "hash", Role.RECRUITER);
        ownerUser.setId(10L);
        Recruiter recruiter = sampleRecruiter(1L, ownerUser, "Acme");

        when(recruiterRepository.findById(1L)).thenReturn(Optional.of(recruiter));

        assertThat(recruiterService.getRecruiterById(1L, "riya@company.com", false).getId()).isEqualTo(1L);
        assertThat(recruiterService.getRecruiterById(1L, "admin@intellihire.com", true).getId()).isEqualTo(1L);

        assertThatThrownBy(() -> recruiterService.getRecruiterById(1L, "other@company.com", false))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void getMyJobsAndMyApplications_returnPaginatedScopedResults() {
        User ownerUser = new User("Riya", "riya@company.com", "hash", Role.RECRUITER);
        ownerUser.setId(10L);
        Recruiter recruiter = sampleRecruiter(1L, ownerUser, "Acme");

        JobDescription job = new JobDescription("Java Engineer", "Acme", "Spring Boot", "Java", "2 yrs", "Pune", "Full Time");
        job.setId(5L);
        job.setRecruiter(recruiter);
        job.setCreatedAt(LocalDateTime.now());

        Candidate candidate = new Candidate("Prem", "prem@example.com", null, "Pune", "1 yr", "Dev", "B.Tech");
        candidate.setId(3L);
        Resume resume = new Resume("Prem", "prem@example.com", "cv.pdf", "s.pdf", "application/pdf", 1024L);
        resume.setId(6L);
        JobApplication application = new JobApplication(candidate, job, resume, ApplicationStatus.APPLIED);
        application.setId(9L);
        application.setAppliedAt(LocalDateTime.now());
        application.setUpdatedAt(LocalDateTime.now());

        Pageable pageable = PageRequest.of(0, 10);
        when(recruiterRepository.findByUserEmailIgnoreCase("riya@company.com")).thenReturn(Optional.of(recruiter));
        when(jobDescriptionRepository.findByRecruiterId(1L, pageable))
                .thenReturn(new PageImpl<>(List.of(job), pageable, 1));
        when(jobApplicationRepository.findByJobDescriptionRecruiterId(1L, pageable))
                .thenReturn(new PageImpl<>(List.of(application), pageable, 1));
        when(jobApplicationRepository.findByJobDescriptionRecruiterIdAndStatus(1L, ApplicationStatus.SHORTLISTED, pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        PagedResponseDTO<JobDescriptionResponseDTO> jobs = recruiterService.getMyJobs("riya@company.com", pageable);
        assertThat(jobs.getContent()).hasSize(1);
        assertThat(jobs.getContent().get(0).getRecruiterId()).isEqualTo(1L);
        assertThat(jobs.getTotalElements()).isEqualTo(1);

        PagedResponseDTO<JobApplicationResponseDTO> apps = recruiterService.getMyApplications("riya@company.com", null, pageable);
        assertThat(apps.getContent()).hasSize(1);
        assertThat(apps.getContent().get(0).getId()).isEqualTo(9L);

        PagedResponseDTO<JobApplicationResponseDTO> shortlistedApps =
                recruiterService.getMyApplications("riya@company.com", ApplicationStatus.SHORTLISTED, pageable);
        assertThat(shortlistedApps.getContent()).isEmpty();
    }

    private Recruiter sampleRecruiter(Long id, User user, String companyName) {
        Recruiter recruiter = new Recruiter(
                user,
                companyName,
                "https://acme.ai",
                "Description",
                "Tech",
                "Pune",
                "Recruiter",
                "hr@acme.ai"
        );
        recruiter.setId(id);
        recruiter.setCreatedAt(LocalDateTime.now());
        recruiter.setUpdatedAt(LocalDateTime.now());
        return recruiter;
    }
}
