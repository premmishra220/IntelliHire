package com.intellihire.controller;

import com.intellihire.config.OpenApiConfig;
import com.intellihire.dto.AuditLogResponseDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.entity.AuditAction;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.service.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDateTime;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read-only REST controller exposing immutable platform audit trail records to administrators.
 */
@RestController
@RequestMapping("/api/admin/audit-logs")
@Tag(name = "Audit Trail", description = "Immutable platform activity and security audit logs restricted to ADMIN role.")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
public class AdminAuditController {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id", "createdAt", "userId", "userEmail", "userRole", "action", "entityType", "entityId"
    );

    private final AuditService auditService;

    public AdminAuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    /**
     * Searches and filters audit logs with pagination and sorting.
     */
    @Operation(
            summary = "List and filter audit logs",
            description = "Returns paginated audit trail entries with optional filtering by userId, action, entityType, keyword, and ISO-8601 date range. Requires ADMIN role."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Audit logs retrieved"),
            @ApiResponse(responseCode = "400", description = "Invalid filter, date range, or sort parameters",
                    content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Requires ADMIN role")
    })
    @GetMapping
    public ResponseEntity<PagedResponseDTO<AuditLogResponseDTO>> getAuditLogs(
            @RequestParam(value = "userId", required = false) Long userId,
            @RequestParam(value = "action", required = false) AuditAction action,
            @RequestParam(value = "entityType", required = false) String entityType,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "startDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam(value = "endDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        return ResponseEntity.ok(
                auditService.getAuditLogs(userId, action, entityType, keyword, startDate, endDate, pageable)
        );
    }

    /**
     * Retrieves a single immutable audit log entry by ID.
     */
    @Operation(summary = "Get audit log by ID", description = "Retrieves a single immutable audit record by ID. Requires ADMIN role.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Audit log found"),
            @ApiResponse(responseCode = "400", description = "Invalid audit log ID"),
            @ApiResponse(responseCode = "404", description = "Audit log not found")
    })
    @GetMapping("/{id}")
    public ResponseEntity<AuditLogResponseDTO> getAuditLogById(
            @Parameter(description = "Audit log ID", example = "1") @PathVariable("id") Long id
    ) {
        return ResponseEntity.ok(auditService.getAuditLogById(id));
    }

    /**
     * Retrieves paginated audit logs for a specific user ID.
     */
    @Operation(summary = "Get audit logs by user ID", description = "Lists paginated activity recorded for the specified user ID. Requires ADMIN role.")
    @GetMapping("/user/{userId}")
    public ResponseEntity<PagedResponseDTO<AuditLogResponseDTO>> getAuditLogsByUser(
            @Parameter(description = "User ID", example = "10") @PathVariable("userId") Long userId,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        return ResponseEntity.ok(auditService.getAuditLogsByUser(userId, pageable));
    }

    /**
     * Retrieves paginated audit logs filtered by {@link AuditAction}.
     */
    @Operation(summary = "Get audit logs by action", description = "Lists paginated audit events matching the requested AuditAction. Requires ADMIN role.")
    @GetMapping("/action")
    public ResponseEntity<PagedResponseDTO<AuditLogResponseDTO>> getAuditLogsByAction(
            @Parameter(description = "Audit action enum value", required = true, example = "JOB_CREATED")
            @RequestParam("action") AuditAction action,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        return ResponseEntity.ok(auditService.getAuditLogsByAction(action, pageable));
    }

    /**
     * Retrieves paginated audit logs falling within an inclusive ISO-8601 timestamp window.
     */
    @Operation(summary = "Get audit logs by date range", description = "Lists paginated audit events between startDate and endDate (ISO-8601 date-time). Requires ADMIN role.")
    @GetMapping("/date-range")
    public ResponseEntity<PagedResponseDTO<AuditLogResponseDTO>> getAuditLogsByDateRange(
            @Parameter(description = "Start timestamp (ISO-8601)", required = true, example = "2026-12-01T00:00:00")
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @Parameter(description = "End timestamp (ISO-8601)", required = true, example = "2026-12-31T23:59:59")
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir
    ) {
        Pageable pageable = buildPageable(page, size, sortBy, sortDir);
        return ResponseEntity.ok(auditService.getAuditLogsByDateRange(startDate, endDate, pageable));
    }

    private Pageable buildPageable(int page, int size, String sortBy, String sortDir) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must be 0 or greater");
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new IllegalArgumentException("Unsupported sort field: " + sortBy);
        }
        Sort.Direction direction;
        if ("asc".equalsIgnoreCase(sortDir)) {
            direction = Sort.Direction.ASC;
        } else if ("desc".equalsIgnoreCase(sortDir)) {
            direction = Sort.Direction.DESC;
        } else {
            throw new IllegalArgumentException("Sort direction must be 'asc' or 'desc'");
        }
        return PageRequest.of(page, size, Sort.by(direction, sortBy));
    }
}
