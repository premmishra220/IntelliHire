package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.intellihire.entity.JobDescription;
import com.intellihire.repository.JobDescriptionRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JobDescriptionServiceTest {

    private JobDescriptionRepository jobDescriptionRepository;
    private JobDescriptionService jobDescriptionService;

    @BeforeEach
    void setUp() {
        jobDescriptionRepository = mock(JobDescriptionRepository.class);
        jobDescriptionService = new JobDescriptionService(jobDescriptionRepository);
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
}
