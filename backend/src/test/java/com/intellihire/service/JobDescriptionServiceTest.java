package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Recruiter;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.RecruiterRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class JobDescriptionServiceTest {

    private JobDescriptionRepository jobDescriptionRepository;
    private JobDescriptionService jobDescriptionService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        jobDescriptionRepository = mock(JobDescriptionRepository.class);
        jobDescriptionService = new JobDescriptionService(jobDescriptionRepository);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createJob_normalizesAndPersistsJob() {
        JobDescription input = new JobDescription(
                "  Senior Java Engineer  ",
                "  Acme Corp  ",
                "  Build Spring Boot microservices  ",
                "  Java 21, Spring Boot, MySQL  ",
                "  3+ years ",
                " Remote ",
                " Full-time "
        );
        when(jobDescriptionRepository.save(any(JobDescription.class))).thenAnswer(inv -> {
            JobDescription saved = inv.getArgument(0);
            saved.setId(1L);
            return saved;
        });

        JobDescription saved = jobDescriptionService.createJob(input);

        assertThat(saved.getId()).isEqualTo(1L);
        assertThat(saved.getJobTitle()).isEqualTo("Senior Java Engineer");
        assertThat(saved.getCompanyName()).isEqualTo("Acme Corp");
        assertThat(saved.getJobDescription()).isEqualTo("Build Spring Boot microservices");
        assertThat(saved.getRequiredSkills()).isEqualTo("Java 21, Spring Boot, MySQL");
        verify(jobDescriptionRepository).save(any(JobDescription.class));
    }

    @Test
    void createJob_rejectsBlankTitleOrDescription() {
        JobDescription invalid = new JobDescription("  ", "Acme", "Valid description", null, null, null, null);

        assertThatThrownBy(() -> jobDescriptionService.createJob(invalid))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Job title");

        verifyNoInteractions(jobDescriptionRepository);
    }

    @Test
    void getJobById_throwsEntityNotFoundWhenMissing() {
        when(jobDescriptionRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> jobDescriptionService.getJobById(99L))
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void updateJob_updatesExistingRecord() {
        JobDescription existing = new JobDescription(
                "Java Developer", "Acme", "Old desc", "Java", "1 year", "NYC", "Full-time"
        );
        existing.setId(10L);

        JobDescription update = new JobDescription(
                "Senior Java Developer", "Acme", "New desc", "Java 21, Spring AI", "3 years", "Remote", "Full-time"
        );

        when(jobDescriptionRepository.findById(10L)).thenReturn(Optional.of(existing));
        when(jobDescriptionRepository.save(any(JobDescription.class))).thenAnswer(inv -> inv.getArgument(0));

        JobDescription result = jobDescriptionService.updateJob(10L, update);

        assertThat(result.getId()).isEqualTo(10L);
        assertThat(result.getJobTitle()).isEqualTo("Senior Java Developer");
        assertThat(result.getJobDescription()).isEqualTo("New desc");
        assertThat(result.getRequiredSkills()).isEqualTo("Java 21, Spring AI");
        verify(jobDescriptionRepository).save(existing);
    }

    @Test
    void deleteJob_deletesExistingRecord() {
        JobDescription existing = new JobDescription("Java Dev", "Acme", "Desc", null, null, null, null);
        existing.setId(5L);
        when(jobDescriptionRepository.findById(5L)).thenReturn(Optional.of(existing));

        jobDescriptionService.deleteJob(5L);

        verify(jobDescriptionRepository).delete(existing);
    }

    @Test
    void searchByCompanyAndTitle_delegatesTrimmedQueries() {
        JobDescription job = new JobDescription("Java Engineer", "Google", "Desc", "Java", "2 years", "Remote", "Full-time");
        when(jobDescriptionRepository.findByCompanyNameIgnoreCase("Google")).thenReturn(List.of(job));
        when(jobDescriptionRepository.findByJobTitleContainingIgnoreCase("Java")).thenReturn(List.of(job));

        assertThat(jobDescriptionService.searchByCompany("  Google  ")).containsExactly(job);
        assertThat(jobDescriptionService.searchByTitle("  Java  ")).containsExactly(job);
    }

    @Test
    void recruiterOwnership_linksOnCreateAndBlocksCrossRecruiterEdits() {
        RecruiterRepository recruiterRepository = mock(RecruiterRepository.class);
        JobDescriptionService ownedService = new JobDescriptionService(jobDescriptionRepository, recruiterRepository);

        User ownerUser = new User("Recruiter One", "r1@acme.com", "hash", Role.RECRUITER);
        Recruiter ownerRecruiter = new Recruiter(ownerUser, "Acme AI", null, null, null, null, null, null);
        ownerRecruiter.setId(1L);

        when(recruiterRepository.findByUserEmailIgnoreCase("r1@acme.com")).thenReturn(Optional.of(ownerRecruiter));
        when(jobDescriptionRepository.save(any(JobDescription.class))).thenAnswer(inv -> {
            JobDescription j = inv.getArgument(0);
            j.setId(50L);
            return j;
        });

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "r1@acme.com", null, List.of(new SimpleGrantedAuthority("ROLE_RECRUITER"))
        ));

        JobDescription created = ownedService.createJob(
                new JobDescription("Java Engineer", null, "Build REST APIs", "Java", "2 yrs", "Pune", "Full Time")
        );
        assertThat(created.getRecruiter()).isEqualTo(ownerRecruiter);
        assertThat(created.getCompanyName()).isEqualTo("Acme AI");

        when(jobDescriptionRepository.findById(50L)).thenReturn(Optional.of(created));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "r2@other.com", null, List.of(new SimpleGrantedAuthority("ROLE_RECRUITER"))
        ));

        JobDescription update = new JobDescription("Updated", "Other", "Desc", "Java", "2 yrs", "Pune", "Full Time");
        assertThatThrownBy(() -> ownedService.updateJob(50L, update))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> ownedService.deleteJob(50L))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void createUpdateAndDeleteJob_synchronizesAndCleansUpEmbeddings() {
        EmbeddingService embeddingService = mock(EmbeddingService.class);
        JobDescriptionService syncedService = new JobDescriptionService(
                jobDescriptionRepository, null, null, embeddingService
        );

        JobDescription input = new JobDescription("Java Engineer", "Acme", "Build APIs", "Java, MySQL", "2 yrs", "Pune", "Full Time");
        when(jobDescriptionRepository.save(any(JobDescription.class))).thenAnswer(inv -> {
            JobDescription j = inv.getArgument(0);
            if (j.getId() == null) {
                j.setId(77L);
            }
            return j;
        });

        JobDescription created = syncedService.createJob(input);
        when(jobDescriptionRepository.findById(77L)).thenReturn(Optional.of(created));
        JobDescription update = new JobDescription("Senior Java Engineer", "Acme", "Build Spring Boot APIs", "Java, Spring Boot", "3 yrs", "Pune", "Full Time");
        JobDescription updated = syncedService.updateJob(77L, update);
        verify(embeddingService, times(2)).syncJobEmbeddingsSafely(updated);

        syncedService.deleteJob(77L);
        verify(embeddingService).deleteJobEmbeddings(77L);
    }
}
