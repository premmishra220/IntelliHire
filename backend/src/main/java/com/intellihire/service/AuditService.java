package com.intellihire.service;

import com.intellihire.dto.AuditLogResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.entity.AuditAction;
import com.intellihire.entity.AuditLog;
import com.intellihire.entity.User;
import com.intellihire.repository.AuditLogRepository;
import com.intellihire.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Reusable audit logging and admin audit-query service.
 * Captures authenticated user identity and request IP safely without exposing secrets
 * or rolling back primary business transactions if audit persistence fails.
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);
    private static final int MAX_DESCRIPTION_LENGTH = 500;
    private static final int MAX_IP_LENGTH = 64;

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final AuditPersistenceHelper auditPersistenceHelper;

    public AuditService(AuditLogRepository auditLogRepository, UserRepository userRepository) {
        this(auditLogRepository, userRepository, null);
    }

    @Autowired
    public AuditService(
            AuditLogRepository auditLogRepository,
            UserRepository userRepository,
            AuditPersistenceHelper auditPersistenceHelper
    ) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
        this.auditPersistenceHelper = auditPersistenceHelper;
    }

    /**
     * Records an audit event resolving actor details from the active {@link SecurityContextHolder}.
     */
    public void record(AuditAction action, String entityType, Long entityId, String description) {
        recordInternal(null, null, null, action, entityType, entityId, description);
    }

    /**
     * Records an audit event for an explicit user entity (used for registration, login, and verification).
     */
    public void recordForUser(
            User actor,
            AuditAction action,
            String entityType,
            Long entityId,
            String description
    ) {
        if (actor == null) {
            record(action, entityType, entityId, description);
            return;
        }
        String roleName = actor.getRole() != null ? actor.getRole().name() : null;
        recordInternal(actor.getId(), actor.getEmail(), roleName, action, entityType, entityId, description);
    }

    /**
     * Records an audit event with an explicit fallback actor email when SecurityContext is not populated.
     */
    public void recordWithFallbackEmail(
            String fallbackEmail,
            AuditAction action,
            String entityType,
            Long entityId,
            String description
    ) {
        recordInternal(null, fallbackEmail, null, action, entityType, entityId, description);
    }

    @Transactional(readOnly = true)
    public PagedResponseDTO<AuditLogResponseDTO> getAuditLogs(
            Long userId,
            AuditAction action,
            String entityType,
            String keyword,
            LocalDateTime startDate,
            LocalDateTime endDate,
            Pageable pageable
    ) {
        if (userId != null) {
            requirePositiveId(userId, "User ID");
        }
        validateDateRangeIfBothPresent(startDate, endDate);
        Page<AuditLog> page = auditLogRepository.searchAuditLogs(
                userId,
                action,
                trimToNull(entityType),
                trimToNull(keyword),
                startDate,
                endDate,
                pageable
        );
        return toPagedResponse(page);
    }

    @Transactional(readOnly = true)
    public AuditLogResponseDTO getAuditLogById(Long id) {
        Long validId = requirePositiveId(id, "Audit log ID");
        AuditLog entry = auditLogRepository.findById(validId)
                .orElseThrow(() -> new EntityNotFoundException("Audit log not found with id: " + validId));
        return toResponseDTO(entry);
    }

    @Transactional(readOnly = true)
    public PagedResponseDTO<AuditLogResponseDTO> getAuditLogsByUser(Long userId, Pageable pageable) {
        Long validUserId = requirePositiveId(userId, "User ID");
        return toPagedResponse(auditLogRepository.findByUserId(validUserId, pageable));
    }

    @Transactional(readOnly = true)
    public PagedResponseDTO<AuditLogResponseDTO> getAuditLogsByAction(AuditAction action, Pageable pageable) {
        if (action == null) {
            throw new IllegalArgumentException("Audit action must not be null");
        }
        return toPagedResponse(auditLogRepository.findByAction(action, pageable));
    }

    @Transactional(readOnly = true)
    public PagedResponseDTO<AuditLogResponseDTO> getAuditLogsByDateRange(
            LocalDateTime startDate,
            LocalDateTime endDate,
            Pageable pageable
    ) {
        if (startDate == null || endDate == null) {
            throw new IllegalArgumentException("Both startDate and endDate are required");
        }
        validateDateRangeIfBothPresent(startDate, endDate);
        return toPagedResponse(auditLogRepository.findByCreatedAtBetween(startDate, endDate, pageable));
    }

    private void recordInternal(
            Long explicitUserId,
            String explicitEmail,
            String explicitRole,
            AuditAction action,
            String entityType,
            Long entityId,
            String description
    ) {
        if (action == null) {
            return;
        }
        try {
            ActorDetails actor = resolveActor(explicitUserId, explicitEmail, explicitRole);
            String safeEntityType = truncate(trimToNull(entityType) != null ? entityType.trim() : "System", 80);
            String safeDescription = truncate(
                    trimToNull(description) != null ? description.trim() : action.name(),
                    MAX_DESCRIPTION_LENGTH
            );
            String ipAddress = extractClientIpAddress();

            AuditLog entry = new AuditLog(
                    actor.userId(),
                    actor.email(),
                    actor.role(),
                    action,
                    safeEntityType,
                    entityId,
                    safeDescription,
                    ipAddress
            );

            if (auditPersistenceHelper != null) {
                auditPersistenceHelper.saveInNewTransaction(entry);
            } else {
                auditLogRepository.save(entry);
            }
        } catch (Exception ex) {
            log.warn("Audit logging failed for action [{}] on {}({}): {}",
                    action, entityType, entityId, ex.getMessage());
        }
    }

    private ActorDetails resolveActor(Long explicitUserId, String explicitEmail, String explicitRole) {
        Long userId = explicitUserId;
        String email = trimToNull(explicitEmail);
        String role = trimToNull(explicitRole);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            if (email == null) {
                email = trimToNull(auth.getName());
            }
            if (role == null) {
                role = auth.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .filter(a -> a != null && !a.isBlank())
                        .map(a -> a.startsWith("ROLE_") ? a.substring("ROLE_".length()) : a)
                        .findFirst()
                        .orElse(null);
            }
        }

        if (email != null) {
            email = email.toLowerCase(Locale.ROOT);
            if (userRepository != null && (userId == null || role == null)) {
                var userOpt = userRepository.findByEmailIgnoreCase(email);
                if (userOpt.isPresent()) {
                    User user = userOpt.get();
                    if (userId == null) {
                        userId = user.getId();
                    }
                    if (role == null && user.getRole() != null) {
                        role = user.getRole().name();
                    }
                }
            }
        }

        return new ActorDetails(userId, email, role);
    }

    private String extractClientIpAddress() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servletAttrs)) {
            return "SYSTEM";
        }
        HttpServletRequest request = servletAttrs.getRequest();
        if (request == null) {
            return "SYSTEM";
        }

        String forwardedFor = request.getHeader("X-Forwarded-For");
        String candidate = null;
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            int commaIdx = forwardedFor.indexOf(',');
            candidate = commaIdx >= 0 ? forwardedFor.substring(0, commaIdx) : forwardedFor;
        }
        if (candidate == null || candidate.isBlank()) {
            candidate = request.getHeader("X-Real-IP");
        }
        if (candidate == null || candidate.isBlank()) {
            candidate = request.getRemoteAddr();
        }
        if (candidate == null || candidate.isBlank()) {
            return "UNKNOWN";
        }
        String sanitized = candidate.replaceAll("[\\r\\n]", "").trim();
        return truncate(sanitized, MAX_IP_LENGTH);
    }

    private void validateDateRangeIfBothPresent(LocalDateTime startDate, LocalDateTime endDate) {
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("startDate must be before or equal to endDate");
        }
    }

    private Long requirePositiveId(Long id, String label) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(label + " must be a positive number");
        }
        return id;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private PagedResponseDTO<AuditLogResponseDTO> toPagedResponse(Page<AuditLog> page) {
        List<AuditLogResponseDTO> content = page.getContent().stream()
                .map(this::toResponseDTO)
                .toList();
        return new PagedResponseDTO<>(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isLast()
        );
    }

    private AuditLogResponseDTO toResponseDTO(AuditLog entry) {
        return new AuditLogResponseDTO(
                entry.getId(),
                entry.getUserId(),
                entry.getUserEmail(),
                entry.getUserRole(),
                entry.getAction(),
                entry.getEntityType(),
                entry.getEntityId(),
                entry.getDescription(),
                entry.getIpAddress(),
                entry.getCreatedAt()
        );
    }

    private record ActorDetails(Long userId, String email, String role) {
    }
}
