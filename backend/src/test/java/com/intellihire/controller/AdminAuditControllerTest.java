package com.intellihire.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.dto.AuditLogResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.entity.AuditAction;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.AuditService;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AdminAuditControllerTest {

    private AuditService auditService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        auditService = mock(AuditService.class);
        AdminAuditController controller = new AdminAuditController(auditService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void allAdminAuditEndpoints_return200AndSupportFilteringPagination() throws Exception {
        AuditLogResponseDTO dto = new AuditLogResponseDTO(
                1L, 10L, "rec@acme.com", "RECRUITER", AuditAction.JOB_CREATED,
                "JobDescription", 20L, "Created job posting 'Java Engineer'", "127.0.0.1",
                LocalDateTime.of(2026, 12, 11, 10, 0)
        );
        PagedResponseDTO<AuditLogResponseDTO> paged = new PagedResponseDTO<>(List.of(dto), 0, 20, 1, 1, true);

        when(auditService.getAuditLogs(eq(10L), eq(AuditAction.JOB_CREATED), eq("JobDescription"),
                eq("Java"), any(), any(), any(Pageable.class))).thenReturn(paged);
        when(auditService.getAuditLogById(1L)).thenReturn(dto);
        when(auditService.getAuditLogsByUser(eq(10L), any(Pageable.class))).thenReturn(paged);
        when(auditService.getAuditLogsByAction(eq(AuditAction.JOB_CREATED), any(Pageable.class))).thenReturn(paged);
        when(auditService.getAuditLogsByDateRange(any(LocalDateTime.class), any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(paged);

        mockMvc.perform(get("/api/admin/audit-logs")
                        .param("userId", "10")
                        .param("action", "JOB_CREATED")
                        .param("entityType", "JobDescription")
                        .param("keyword", "Java")
                        .param("startDate", "2026-12-01T00:00:00")
                        .param("endDate", "2026-12-31T23:59:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].action").value("JOB_CREATED"));

        mockMvc.perform(get("/api/admin/audit-logs/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userEmail").value("rec@acme.com"));

        mockMvc.perform(get("/api/admin/audit-logs/user/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].userId").value(10));

        mockMvc.perform(get("/api/admin/audit-logs/action").param("action", "JOB_CREATED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].entityId").value(20));

        mockMvc.perform(get("/api/admin/audit-logs/date-range")
                        .param("startDate", "2026-12-01T00:00:00")
                        .param("endDate", "2026-12-31T23:59:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void auditValidationAndImmutability_enforceBadRequestNotFoundAndReadOnly() throws Exception {
        when(auditService.getAuditLogById(0L)).thenThrow(new IllegalArgumentException("Audit log ID must be a positive number"));
        when(auditService.getAuditLogById(999L)).thenThrow(new EntityNotFoundException("Audit log not found with id: 999"));

        mockMvc.perform(get("/api/admin/audit-logs/0")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/audit-logs/999")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/audit-logs").param("sortBy", "password")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/audit-logs/action").param("action", "INVALID_ACTION")).andExpect(status().isBadRequest());

        // Audit logs cannot be modified or deleted through REST APIs
        mockMvc.perform(put("/api/admin/audit-logs/1")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(delete("/api/admin/audit-logs/1")).andExpect(status().isMethodNotAllowed());
    }
}
