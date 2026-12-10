package com.intellihire.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.entity.JobDescription;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.JobDescriptionService;
import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class JobDescriptionControllerTest {

    private JobDescriptionService jobDescriptionService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        jobDescriptionService = mock(JobDescriptionService.class);
        JobDescriptionController controller = new JobDescriptionController(jobDescriptionService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void createJob_returns201Created() throws Exception {
        JobDescription created = sampleJob(1L, "Java Backend Developer", "Google");
        when(jobDescriptionService.createJob(any(JobDescription.class))).thenReturn(created);

        mockMvc.perform(post("/api/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "jobTitle": "Java Backend Developer",
                                  "companyName": "Google",
                                  "jobDescription": "Build scalable services",
                                  "requiredSkills": "Java 21, Spring Boot, MySQL",
                                  "experienceRequired": "2-4 years",
                                  "location": "Bengaluru",
                                  "employmentType": "Full-time"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.jobTitle").value("Java Backend Developer"))
                .andExpect(jsonPath("$.companyName").value("Google"));
    }

    @Test
    void getAllJobs_returnsList() throws Exception {
        when(jobDescriptionService.getAllJobs()).thenReturn(List.of(
                sampleJob(1L, "Java Engineer", "Google"),
                sampleJob(2L, "Backend Developer", "Microsoft")
        ));

        mockMvc.perform(get("/api/jobs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].jobTitle").value("Java Engineer"))
                .andExpect(jsonPath("$[1].companyName").value("Microsoft"));
    }

    @Test
    void getJobById_returnsJobOr404() throws Exception {
        when(jobDescriptionService.getJobById(1L)).thenReturn(sampleJob(1L, "Java Engineer", "Google"));
        when(jobDescriptionService.getJobById(99L)).thenThrow(new EntityNotFoundException("Job description not found with id: 99"));

        mockMvc.perform(get("/api/jobs/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.jobTitle").value("Java Engineer"));

        mockMvc.perform(get("/api/jobs/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void updateJob_returnsUpdatedJob() throws Exception {
        JobDescription updated = sampleJob(1L, "Senior Java Engineer", "Google");
        when(jobDescriptionService.updateJob(eq(1L), any(JobDescription.class))).thenReturn(updated);

        mockMvc.perform(put("/api/jobs/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "jobTitle": "Senior Java Engineer",
                                  "companyName": "Google",
                                  "jobDescription": "Updated description"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobTitle").value("Senior Java Engineer"));
    }

    @Test
    void deleteJob_returns204NoContentOr404() throws Exception {
        doNothing().when(jobDescriptionService).deleteJob(1L);
        doThrow(new EntityNotFoundException("Job description not found with id: 99"))
                .when(jobDescriptionService).deleteJob(99L);

        mockMvc.perform(delete("/api/jobs/1"))
                .andExpect(status().isNoContent());
        verify(jobDescriptionService).deleteJob(1L);

        mockMvc.perform(delete("/api/jobs/99"))
                .andExpect(status().isNotFound());
    }

    @Test
    void searchByCompanyAndTitle_returnMatchingJobs() throws Exception {
        JobDescription job = sampleJob(1L, "Java Backend Developer", "Google");
        when(jobDescriptionService.searchByCompany("Google")).thenReturn(List.of(job));
        when(jobDescriptionService.searchByTitle("Java")).thenReturn(List.of(job));

        mockMvc.perform(get("/api/jobs/search/company").param("name", "Google"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].companyName").value("Google"));

        mockMvc.perform(get("/api/jobs/search/title").param("keyword", "Java"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].jobTitle").value("Java Backend Developer"));
    }

    private JobDescription sampleJob(Long id, String title, String company) {
        JobDescription job = new JobDescription(
                title,
                company,
                "Build scalable Java services",
                "Java 21, Spring Boot, MySQL",
                "2-4 years",
                "Bengaluru",
                "Full-time"
        );
        job.setId(id);
        return job;
    }
}
