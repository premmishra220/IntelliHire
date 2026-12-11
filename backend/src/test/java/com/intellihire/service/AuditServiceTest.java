package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intellihire.dto.AuditLogResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.entity.AuditAction;
import com.intellihire.entity.AuditLog;
import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import com.intellihire.repository.AuditLogRepository;
import com.intellihire.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

class AuditServiceTest {

    private AuditLogRepository auditLogRepository;
    private UserRepository userRepository;
    private AuditPersistenceHelper persistenceHelper;
    private AuditService auditService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
        auditLogRepository = mock(AuditLogRepository.class);
        userRepository = mock(UserRepository.class);
        persistenceHelper = mock(AuditPersistenceHelper.class);
        auditService = new AuditService(auditLogRepository, userRepository, persistenceHelper);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void record_capturesAuthenticatedActorUserAndFirstForwardedIpSafely() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "RECRUITER@acme.com",
                        "N/A",
                        List.of(new SimpleGrantedAuthority("ROLE_RECRUITER"))
                )
        );
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "203.0.113.10, 10.0.0.5");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        User user = new User("Rec User", "recruiter@acme.com", "hash", Role.RECRUITER);
        user.setId(42L);
        when(userRepository.findByEmailIgnoreCase("recruiter@acme.com")).thenReturn(Optional.of(user));
        when(persistenceHelper.saveInNewTransaction(any(AuditLog.class))).thenAnswer(inv -> inv.getArgument(0));

        auditService.record(AuditAction.JOB_CREATED, "JobDescription", 99L, "Created Java Engineer role");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(persistenceHelper).saveInNewTransaction(captor.capture());

        AuditLog saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(42L);
        assertThat(saved.getUserEmail()).isEqualTo("recruiter@acme.com");
        assertThat(saved.getUserRole()).isEqualTo("RECRUITER");
        assertThat(saved.getAction()).isEqualTo(AuditAction.JOB_CREATED);
        assertThat(saved.getEntityType()).isEqualTo("JobDescription");
        assertThat(saved.getEntityId()).isEqualTo(99L);
        assertThat(saved.getIpAddress()).isEqualTo("203.0.113.10");
        assertThat(saved.getDescription()).isEqualTo("Created Java Engineer role");
    }

    @Test
    void record_absorbsPersistenceFailureSoMainOperationNeverBreaks() {
        when(persistenceHelper.saveInNewTransaction(any(AuditLog.class)))
                .thenThrow(new RuntimeException("Simulated audit DB failure"));

        assertThatCode(() -> auditService.recordForUser(
                null, AuditAction.RESUME_UPLOADED, "Resume", 5L, "Uploaded cv.pdf"
        )).doesNotThrowAnyException();
    }

    @Test
    void queryMethods_returnPagedDtosAndValidateInputs() {
        AuditLog entry = new AuditLog(
                10L, "admin@intellihire.com", "ADMIN", AuditAction.ADMIN_USER_ROLE_CHANGED,
                "User", 25L, "Admin changed user role from CANDIDATE to RECRUITER", "127.0.0.1"
        );
        entry.setId(1L);
        entry.setCreatedAt(LocalDateTime.now());
        Pageable pageable = PageRequest.of(0, 20);

        when(auditLogRepository.findById(1L)).thenReturn(Optional.of(entry));
        when(auditLogRepository.findById(999L)).thenReturn(Optional.empty());
        when(auditLogRepository.findByUserId(10L, pageable)).thenReturn(new PageImpl<>(List.of(entry), pageable, 1));
        when(auditLogRepository.findByAction(AuditAction.ADMIN_USER_ROLE_CHANGED, pageable))
                .thenReturn(new PageImpl<>(List.of(entry), pageable, 1));
        LocalDateTime start = LocalDateTime.now().minusDays(1);
        LocalDateTime end = LocalDateTime.now();
        when(auditLogRepository.findByCreatedAtBetween(start, end, pageable))
                .thenReturn(new PageImpl<>(List.of(entry), pageable, 1));
        when(auditLogRepository.searchAuditLogs(10L, AuditAction.ADMIN_USER_ROLE_CHANGED, "User", "role", start, end, pageable))
                .thenReturn(new PageImpl<>(List.of(entry), pageable, 1));

        AuditLogResponseDTO single = auditService.getAuditLogById(1L);
        assertThat(single.getAction()).isEqualTo(AuditAction.ADMIN_USER_ROLE_CHANGED);

        PagedResponseDTO<AuditLogResponseDTO> byUser = auditService.getAuditLogsByUser(10L, pageable);
        assertThat(byUser.getTotalElements()).isEqualTo(1);

        PagedResponseDTO<AuditLogResponseDTO> byAction = auditService.getAuditLogsByAction(AuditAction.ADMIN_USER_ROLE_CHANGED, pageable);
        assertThat(byAction.getContent()).hasSize(1);

        PagedResponseDTO<AuditLogResponseDTO> byRange = auditService.getAuditLogsByDateRange(start, end, pageable);
        assertThat(byRange.getContent()).hasSize(1);

        PagedResponseDTO<AuditLogResponseDTO> searched = auditService.getAuditLogs(
                10L, AuditAction.ADMIN_USER_ROLE_CHANGED, " User ", " role ", start, end, pageable
        );
        assertThat(searched.getTotalElements()).isEqualTo(1);

        assertThatThrownBy(() -> auditService.getAuditLogById(999L)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> auditService.getAuditLogById(0L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> auditService.getAuditLogsByUser(-1L, pageable)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> auditService.getAuditLogsByAction(null, pageable)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> auditService.getAuditLogsByDateRange(end, start, pageable))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("startDate");
    }
}
