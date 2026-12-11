package com.intellihire.service;

import com.intellihire.dto.AdminApplicationStatsDTO;
import com.intellihire.dto.AdminDashboardDTO;
import com.intellihire.dto.AdminDashboardStatsDTO;
import com.intellihire.dto.AdminJobActivityDTO;
import com.intellihire.dto.CandidateResponseDTO;
import com.intellihire.dto.JobApplicationResponseDTO;
import com.intellihire.dto.JobDescriptionResponseDTO;
import com.intellihire.dto.JobStatusUpdateDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.RecruiterResponseDTO;
import com.intellihire.dto.ResumeSummaryDTO;
import com.intellihire.dto.UserResponseDTO;
import com.intellihire.dto.UserRoleUpdateDTO;
import com.intellihire.dto.UserStatusUpdateDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.AuditAction;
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
import com.intellihire.repository.RecruiterRepository;
import com.intellihire.repository.ResumeRepository;
import com.intellihire.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service layer providing platform-wide administration, user governance, analytics,
 * job monitoring, and read/filter operations across candidates, recruiters, jobs, and applications.
 */
@Service
public class AdminService {

    private static final int RECENT_LIMIT = 5;
    private static final int MAX_RECENT_LIMIT = 50;

    private final UserRepository userRepository;
    private final CandidateRepository candidateRepository;
    private final RecruiterRepository recruiterRepository;
    private final ResumeRepository resumeRepository;
    private final JobDescriptionRepository jobDescriptionRepository;
    private final JobApplicationRepository jobApplicationRepository;
    private final CandidateService candidateService;
    private final RecruiterService recruiterService;
    private final AuditService auditService;

    public AdminService(
            UserRepository userRepository,
            CandidateRepository candidateRepository,
            RecruiterRepository recruiterRepository,
            ResumeRepository resumeRepository,
            JobDescriptionRepository jobDescriptionRepository,
            JobApplicationRepository jobApplicationRepository,
            CandidateService candidateService,
            RecruiterService recruiterService
    ) {
        this(
                userRepository,
                candidateRepository,
                recruiterRepository,
                resumeRepository,
                jobDescriptionRepository,
                jobApplicationRepository,
                candidateService,
                recruiterService,
                null
        );
    }

    @Autowired
    public AdminService(
            UserRepository userRepository,
            CandidateRepository candidateRepository,
            RecruiterRepository recruiterRepository,
            ResumeRepository resumeRepository,
            JobDescriptionRepository jobDescriptionRepository,
            JobApplicationRepository jobApplicationRepository,
            CandidateService candidateService,
            RecruiterService recruiterService,
            AuditService auditService
    ) {
        this.userRepository = userRepository;
        this.candidateRepository = candidateRepository;
        this.recruiterRepository = recruiterRepository;
        this.resumeRepository = resumeRepository;
        this.jobDescriptionRepository = jobDescriptionRepository;
        this.jobApplicationRepository = jobApplicationRepository;
        this.candidateService = candidateService;
        this.recruiterService = recruiterService;
        this.auditService = auditService;
    }

    /**
     * Returns aggregated platform statistics and recent activity for the admin dashboard.
     */
    @Transactional(readOnly = true)
    public AdminDashboardDTO getDashboard() {
        AdminDashboardStatsDTO stats = getDashboardStatistics();
        List<UserResponseDTO> recentUsers = getRecentUsers(RECENT_LIMIT);
        List<JobApplicationResponseDTO> recentApplications = getRecentApplications(RECENT_LIMIT);
        List<JobDescriptionResponseDTO> recentJobs = jobDescriptionRepository
                .searchAllJobs(
                        null,
                        null,
                        null,
                        null,
                        PageRequest.of(0, RECENT_LIMIT, Sort.by(Sort.Direction.DESC, "createdAt", "id"))
                )
                .getContent()
                .stream()
                .map(this::toJobResponseDTO)
                .toList();

        return new AdminDashboardDTO(stats, recentUsers, recentApplications, recentJobs);
    }

    /**
     * Computes platform-wide user, candidate, recruiter, resume, job, and application counts.
     */
    @Transactional(readOnly = true)
    public AdminDashboardStatsDTO getDashboardStatistics() {
        long totalUsers = userRepository.count();
        long enabledUsers = userRepository.countByEnabledTrue();

        Map<Role, Long> roleCounts = new EnumMap<>(Role.class);
        for (Role role : Role.values()) {
            roleCounts.put(role, 0L);
        }
        List<Object[]> roleRows = userRepository.countUsersByRole();
        if (roleRows != null) {
            for (Object[] row : roleRows) {
                if (row != null && row.length >= 2 && row[0] instanceof Role role && row[1] instanceof Number num) {
                    roleCounts.put(role, num.longValue());
                }
            }
        }

        long totalCandidates = candidateRepository.count();
        long totalRecruiters = recruiterRepository.count();
        long totalResumes = resumeRepository.count();

        long totalJobs = jobDescriptionRepository.count();
        long activeJobs = jobDescriptionRepository.countByActiveTrue();
        long inactiveJobs = Math.max(0L, totalJobs - activeJobs);

        AdminApplicationStatsDTO appStats = getApplicationStatistics();

        return new AdminDashboardStatsDTO(
                totalUsers,
                enabledUsers,
                roleCounts.get(Role.ADMIN),
                roleCounts.get(Role.RECRUITER),
                roleCounts.get(Role.CANDIDATE),
                totalCandidates,
                totalRecruiters,
                totalResumes,
                totalJobs,
                activeJobs,
                inactiveJobs,
                appStats.getTotalApplications(),
                appStats.getAppliedCount(),
                appStats.getShortlistedCount(),
                appStats.getInterviewCount(),
                appStats.getSelectedCount(),
                appStats.getRejectedCount()
        );
    }

    /**
     * Returns the most recently registered user accounts (without password hashes).
     */
    @Transactional(readOnly = true)
    public List<UserResponseDTO> getRecentUsers(int limit) {
        validateLimit(limit);
        Page<User> page = userRepository.findAll(
                PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, "createdAt", "id"))
        );
        return page.getContent().stream()
                .map(this::toUserResponseDTO)
                .toList();
    }

    /**
     * Returns the most recently submitted job applications across the platform.
     */
    @Transactional(readOnly = true)
    public List<JobApplicationResponseDTO> getRecentApplications(int limit) {
        validateLimit(limit);
        Page<JobApplication> page = jobApplicationRepository.findAdminApplicationsFiltered(
                null,
                null,
                null,
                PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, "appliedAt", "id"))
        );
        return page.getContent().stream()
                .map(this::toApplicationResponseDTO)
                .toList();
    }

    /**
     * Lists paginated, searchable, and filterable user accounts.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<UserResponseDTO> getUsers(
            String keyword,
            Role role,
            Boolean enabled,
            Pageable pageable
    ) {
        Page<User> page = userRepository.searchUsers(trimToNull(keyword), role, enabled, pageable);
        return toPagedResponse(page, this::toUserResponseDTO);
    }

    /**
     * Retrieves a single user account summary by ID.
     */
    @Transactional(readOnly = true)
    public UserResponseDTO getUserById(Long userId) {
        return toUserResponseDTO(getUserEntity(userId));
    }

    /**
     * Enables or disables a user account while preventing an administrator from disabling themselves.
     */
    @Transactional
    public UserResponseDTO updateUserStatus(
            String authenticatedAdminEmail,
            Long userId,
            UserStatusUpdateDTO request
    ) {
        if (request == null || request.getEnabled() == null) {
            throw new IllegalArgumentException("Enabled status is required");
        }
        String adminEmail = normalizeEmail(authenticatedAdminEmail);
        User targetUser = getUserEntity(userId);
        if (targetUser.getEmail().equalsIgnoreCase(adminEmail) && !request.getEnabled()) {
            throw new IllegalArgumentException("Administrators cannot disable their own account");
        }
        targetUser.setEnabled(request.getEnabled());
        User saved = userRepository.save(targetUser);
        if (auditService != null) {
            auditService.recordWithFallbackEmail(
                    adminEmail,
                    AuditAction.ADMIN_USER_STATUS_CHANGED,
                    "User",
                    saved.getId(),
                    "Admin set user enabled=" + saved.isEnabled()
            );
        }
        return toUserResponseDTO(saved);
    }

    /**
     * Updates a user's assigned {@link Role} while preventing an administrator from demoting themselves.
     */
    @Transactional
    public UserResponseDTO updateUserRole(
            String authenticatedAdminEmail,
            Long userId,
            UserRoleUpdateDTO request
    ) {
        if (request == null || request.getRole() == null) {
            throw new IllegalArgumentException("Role is required");
        }
        String adminEmail = normalizeEmail(authenticatedAdminEmail);
        User targetUser = getUserEntity(userId);
        if (targetUser.getEmail().equalsIgnoreCase(adminEmail) && request.getRole() != Role.ADMIN) {
            throw new IllegalArgumentException("Administrators cannot demote or change their own ADMIN role");
        }
        Role previousRole = targetUser.getRole();
        targetUser.setRole(request.getRole());
        User saved = userRepository.save(targetUser);
        if (auditService != null) {
            auditService.recordWithFallbackEmail(
                    adminEmail,
                    AuditAction.ADMIN_USER_ROLE_CHANGED,
                    "User",
                    saved.getId(),
                    "Admin changed user role from " + previousRole + " to " + saved.getRole()
            );
        }
        return toUserResponseDTO(saved);
    }

    /**
     * Lists paginated, searchable, and filterable candidate profiles along with linked resume summaries.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<CandidateResponseDTO> getCandidates(
            String keyword,
            String location,
            String skill,
            Pageable pageable
    ) {
        Page<Candidate> page = candidateRepository.searchAdminCandidates(
                trimToNull(keyword),
                trimToNull(location),
                trimToNull(skill),
                pageable
        );
        List<Long> candidateIds = page.getContent().stream().map(Candidate::getId).toList();
        Map<Long, List<ResumeSummaryDTO>> resumesByCandidate = loadResumeSummariesByCandidateIds(candidateIds);

        List<CandidateResponseDTO> content = page.getContent().stream()
                .map(candidate -> toCandidateResponseDTO(
                        candidate,
                        resumesByCandidate.getOrDefault(candidate.getId(), List.of())
                ))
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

    /**
     * Retrieves a candidate profile and linked resume summaries via {@link CandidateService}.
     */
    @Transactional(readOnly = true)
    public CandidateResponseDTO getCandidateById(Long candidateId) {
        requirePositiveId(candidateId, "Candidate ID");
        return candidateService.getCandidateById(candidateId);
    }

    /**
     * Lists paginated uploaded resumes linked to a specific candidate.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<ResumeSummaryDTO> getCandidateResumes(Long candidateId, Pageable pageable) {
        Long validId = requirePositiveId(candidateId, "Candidate ID");
        if (!candidateRepository.existsById(validId)) {
            throw new EntityNotFoundException("Candidate not found with id: " + validId);
        }
        Page<Resume> page = resumeRepository.findByCandidateId(validId, pageable);
        return toPagedResponse(page, this::toResumeSummaryDTO);
    }

    /**
     * Lists paginated, searchable, and filterable recruiter profiles.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<RecruiterResponseDTO> getRecruiters(
            String keyword,
            String industry,
            String location,
            Pageable pageable
    ) {
        Page<Recruiter> page = recruiterRepository.searchRecruiters(
                trimToNull(keyword),
                trimToNull(industry),
                trimToNull(location),
                pageable
        );
        return toPagedResponse(page, this::toRecruiterResponseDTO);
    }

    /**
     * Retrieves a recruiter profile by ID via {@link RecruiterService}.
     */
    @Transactional(readOnly = true)
    public RecruiterResponseDTO getRecruiterById(String authenticatedAdminEmail, Long recruiterId) {
        requirePositiveId(recruiterId, "Recruiter ID");
        return recruiterService.getRecruiterById(recruiterId, normalizeEmail(authenticatedAdminEmail), true);
    }

    /**
     * Lists paginated job postings belonging to a specific recruiter.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<JobDescriptionResponseDTO> getRecruiterJobs(
            Long recruiterId,
            String keyword,
            Boolean active,
            String location,
            Pageable pageable
    ) {
        Long validId = requirePositiveId(recruiterId, "Recruiter ID");
        if (!recruiterRepository.existsById(validId)) {
            throw new EntityNotFoundException("Recruiter profile not found with id: " + validId);
        }
        Page<JobDescription> page = jobDescriptionRepository.searchRecruiterJobs(
                validId,
                trimToNull(keyword),
                active,
                trimToNull(location),
                pageable
        );
        return toPagedResponse(page, this::toJobResponseDTO);
    }

    /**
     * Lists paginated job postings across the platform with optional recruiter, keyword, active, and location filters.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<JobDescriptionResponseDTO> getJobs(
            Long recruiterId,
            String keyword,
            Boolean active,
            String location,
            Pageable pageable
    ) {
        if (recruiterId != null) {
            requirePositiveId(recruiterId, "Recruiter ID");
        }
        Page<JobDescription> page = jobDescriptionRepository.searchAllJobs(
                recruiterId,
                trimToNull(keyword),
                active,
                trimToNull(location),
                pageable
        );
        return toPagedResponse(page, this::toJobResponseDTO);
    }

    /**
     * Retrieves a single job posting by ID.
     */
    @Transactional(readOnly = true)
    public JobDescriptionResponseDTO getJobById(Long jobId) {
        return toJobResponseDTO(getJobEntity(jobId));
    }

    /**
     * Activates or deactivates any job posting on the platform.
     */
    @Transactional
    public JobDescriptionResponseDTO updateJobStatus(Long jobId, JobStatusUpdateDTO request) {
        if (request == null || request.getActive() == null) {
            throw new IllegalArgumentException("Active status is required");
        }
        JobDescription job = getJobEntity(jobId);
        job.setActive(request.getActive());
        JobDescription saved = jobDescriptionRepository.save(job);
        if (auditService != null) {
            auditService.record(
                    AuditAction.ADMIN_JOB_STATUS_CHANGED,
                    "JobDescription",
                    saved.getId(),
                    "Admin set job '" + saved.getJobTitle() + "' active=" + saved.isActive()
            );
        }
        return toJobResponseDTO(saved);
    }

    /**
     * Returns paginated job postings enriched with application funnel counts for activity monitoring.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<AdminJobActivityDTO> monitorJobActivity(
            Long recruiterId,
            String keyword,
            Boolean active,
            String location,
            Pageable pageable
    ) {
        if (recruiterId != null) {
            requirePositiveId(recruiterId, "Recruiter ID");
        }
        Page<JobDescription> page = jobDescriptionRepository.searchAllJobs(
                recruiterId,
                trimToNull(keyword),
                active,
                trimToNull(location),
                pageable
        );
        List<Long> jobIds = page.getContent().stream().map(JobDescription::getId).toList();
        Map<Long, EnumMap<ApplicationStatus, Long>> countsByJob = loadStatusCountsByJobIds(jobIds);

        List<AdminJobActivityDTO> content = page.getContent().stream()
                .map(job -> toJobActivityDTO(job, countsByJob.get(job.getId())))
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

    /**
     * Returns detailed application funnel activity metrics for a single job posting.
     */
    @Transactional(readOnly = true)
    public AdminJobActivityDTO getJobActivityById(Long jobId) {
        JobDescription job = getJobEntity(jobId);
        Map<Long, EnumMap<ApplicationStatus, Long>> countsByJob = loadStatusCountsByJobIds(List.of(job.getId()));
        return toJobActivityDTO(job, countsByJob.get(job.getId()));
    }

    /**
     * Lists paginated job applications across the platform with optional status, candidate, and job filters.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<JobApplicationResponseDTO> getApplications(
            ApplicationStatus status,
            Long candidateId,
            Long jobId,
            Pageable pageable
    ) {
        if (candidateId != null) {
            requirePositiveId(candidateId, "Candidate ID");
        }
        if (jobId != null) {
            requirePositiveId(jobId, "Job ID");
        }
        Page<JobApplication> page = jobApplicationRepository.findAdminApplicationsFiltered(
                status,
                candidateId,
                jobId,
                pageable
        );
        return toPagedResponse(page, this::toApplicationResponseDTO);
    }

    /**
     * Computes platform-wide job application counts grouped by status.
     */
    @Transactional(readOnly = true)
    public AdminApplicationStatsDTO getApplicationStatistics() {
        Map<ApplicationStatus, Long> counts = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) {
            counts.put(status, 0L);
        }

        List<Object[]> rows = jobApplicationRepository.countAllApplicationsByStatus();
        long total = 0L;
        if (rows != null) {
            for (Object[] row : rows) {
                if (row != null && row.length >= 2 && row[0] instanceof ApplicationStatus status && row[1] instanceof Number num) {
                    long count = num.longValue();
                    counts.put(status, count);
                    total += count;
                }
            }
        }

        return new AdminApplicationStatsDTO(
                total,
                counts.get(ApplicationStatus.APPLIED),
                counts.get(ApplicationStatus.SHORTLISTED),
                counts.get(ApplicationStatus.INTERVIEW),
                counts.get(ApplicationStatus.SELECTED),
                counts.get(ApplicationStatus.REJECTED)
        );
    }

    private User getUserEntity(Long userId) {
        Long validId = requirePositiveId(userId, "User ID");
        return userRepository.findById(validId)
                .orElseThrow(() -> new EntityNotFoundException("User not found with id: " + validId));
    }

    private JobDescription getJobEntity(Long jobId) {
        Long validId = requirePositiveId(jobId, "Job ID");
        return jobDescriptionRepository.findById(validId)
                .orElseThrow(() -> new EntityNotFoundException("Job description not found with id: " + validId));
    }

    private Map<Long, List<ResumeSummaryDTO>> loadResumeSummariesByCandidateIds(List<Long> candidateIds) {
        if (candidateIds == null || candidateIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Resume> resumes = resumeRepository.findByCandidateIdIn(candidateIds);
        if (resumes == null || resumes.isEmpty()) {
            return Collections.emptyMap();
        }
        return resumes.stream()
                .filter(resume -> resume.getCandidate() != null && resume.getCandidate().getId() != null)
                .collect(Collectors.groupingBy(
                        resume -> resume.getCandidate().getId(),
                        Collectors.mapping(this::toResumeSummaryDTO, Collectors.toList())
                ));
    }

    private Map<Long, EnumMap<ApplicationStatus, Long>> loadStatusCountsByJobIds(List<Long> jobIds) {
        if (jobIds == null || jobIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Object[]> rows = jobApplicationRepository.countApplicationsByStatusForJobIds(jobIds);
        Map<Long, EnumMap<ApplicationStatus, Long>> result = new HashMap<>();
        if (rows != null) {
            for (Object[] row : rows) {
                if (row != null
                        && row.length >= 3
                        && row[0] instanceof Long jobId
                        && row[1] instanceof ApplicationStatus status
                        && row[2] instanceof Number num) {
                    result.computeIfAbsent(jobId, id -> new EnumMap<>(ApplicationStatus.class))
                            .put(status, num.longValue());
                }
            }
        }
        return result;
    }

    private void validateLimit(int limit) {
        if (limit <= 0 || limit > MAX_RECENT_LIMIT) {
            throw new IllegalArgumentException("Limit must be between 1 and " + MAX_RECENT_LIMIT);
        }
    }

    private Long requirePositiveId(Long id, String label) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(label + " must be a positive number");
        }
        return id;
    }

    private String normalizeEmail(String email) {
        String normalized = trimToNull(email);
        if (normalized == null) {
            throw new IllegalArgumentException("Authenticated user email must not be null or blank");
        }
        return normalized.toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private <E, D> PagedResponseDTO<D> toPagedResponse(Page<E> page, Function<E, D> mapper) {
        List<D> content = page.getContent().stream().map(mapper).toList();
        return new PagedResponseDTO<>(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isLast()
        );
    }

    private UserResponseDTO toUserResponseDTO(User user) {
        return new UserResponseDTO(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.isEnabled(),
                user.isEmailVerified(),
                user.getCreatedAt()
        );
    }

    private CandidateResponseDTO toCandidateResponseDTO(Candidate candidate, List<ResumeSummaryDTO> resumes) {
        return new CandidateResponseDTO(
                candidate.getId(),
                candidate.getFullName(),
                candidate.getEmail(),
                candidate.getPhone(),
                candidate.getLocation(),
                candidate.getExperience(),
                candidate.getCurrentDesignation(),
                candidate.getEducation(),
                candidate.getCreatedAt(),
                resumes
        );
    }

    private ResumeSummaryDTO toResumeSummaryDTO(Resume resume) {
        boolean hasExtractedText = resume.getExtractedText() != null && !resume.getExtractedText().isBlank();
        return new ResumeSummaryDTO(
                resume.getId(),
                resume.getOriginalFileName(),
                resume.getFileType(),
                resume.getFileSize(),
                resume.getUploadedAt(),
                hasExtractedText
        );
    }

    private RecruiterResponseDTO toRecruiterResponseDTO(Recruiter recruiter) {
        User user = recruiter.getUser();
        return new RecruiterResponseDTO(
                recruiter.getId(),
                user != null ? user.getId() : null,
                user != null ? user.getFullName() : null,
                user != null ? user.getEmail() : null,
                recruiter.getCompanyName(),
                recruiter.getCompanyWebsite(),
                recruiter.getCompanyDescription(),
                recruiter.getIndustry(),
                recruiter.getCompanyLocation(),
                recruiter.getRecruiterDesignation(),
                recruiter.getContactInfo(),
                recruiter.getCreatedAt(),
                recruiter.getUpdatedAt()
        );
    }

    private JobDescriptionResponseDTO toJobResponseDTO(JobDescription job) {
        return new JobDescriptionResponseDTO(
                job.getId(),
                job.getRecruiter() != null ? job.getRecruiter().getId() : null,
                job.getJobTitle(),
                job.getCompanyName(),
                job.getJobDescription(),
                job.getRequiredSkills(),
                job.getExperienceRequired(),
                job.getLocation(),
                job.getEmploymentType(),
                job.getCreatedAt(),
                job.isActive()
        );
    }

    private AdminJobActivityDTO toJobActivityDTO(JobDescription job, EnumMap<ApplicationStatus, Long> counts) {
        long applied = counts != null ? counts.getOrDefault(ApplicationStatus.APPLIED, 0L) : 0L;
        long shortlisted = counts != null ? counts.getOrDefault(ApplicationStatus.SHORTLISTED, 0L) : 0L;
        long interview = counts != null ? counts.getOrDefault(ApplicationStatus.INTERVIEW, 0L) : 0L;
        long selected = counts != null ? counts.getOrDefault(ApplicationStatus.SELECTED, 0L) : 0L;
        long rejected = counts != null ? counts.getOrDefault(ApplicationStatus.REJECTED, 0L) : 0L;
        long total = applied + shortlisted + interview + selected + rejected;

        Recruiter recruiter = job.getRecruiter();
        String recruiterEmail = (recruiter != null && recruiter.getUser() != null)
                ? recruiter.getUser().getEmail()
                : null;

        return new AdminJobActivityDTO(
                job.getId(),
                job.getJobTitle(),
                job.getCompanyName(),
                recruiter != null ? recruiter.getId() : null,
                recruiterEmail,
                job.getLocation(),
                job.isActive(),
                job.getCreatedAt(),
                total,
                applied,
                shortlisted,
                interview,
                selected,
                rejected
        );
    }

    private JobApplicationResponseDTO toApplicationResponseDTO(JobApplication application) {
        Candidate candidate = application.getCandidate();
        JobDescription job = application.getJobDescription();
        Resume resume = application.getResume();

        return new JobApplicationResponseDTO(
                application.getId(),
                candidate != null ? candidate.getId() : null,
                candidate != null ? candidate.getFullName() : null,
                candidate != null ? candidate.getEmail() : null,
                job != null ? job.getId() : null,
                job != null ? job.getJobTitle() : null,
                job != null ? job.getCompanyName() : null,
                resume != null ? resume.getId() : null,
                resume != null ? resume.getOriginalFileName() : null,
                application.getStatus(),
                application.getAppliedAt(),
                application.getUpdatedAt()
        );
    }
}
