package com.intellihire.service;

import com.intellihire.dto.CandidateRankingDTO;
import com.intellihire.dto.PagedResponseDTO;
import com.intellihire.dto.ResumeJobMatchDTO;
import com.intellihire.dto.SemanticMatchDTO;
import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.Candidate;
import com.intellihire.entity.JobApplication;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Recruiter;
import com.intellihire.entity.Resume;
import com.intellihire.repository.JobApplicationRepository;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.RecruiterRepository;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service layer for ranking job applicants using IntelliHire's existing deterministic skill matching
 * ({@link ResumeJobMatchingService}), optional AI semantic matching ({@link SemanticMatchingService}),
 * reliable numeric experience alignment, and application workflow tie-breaking.
 *
 * <h3>Final Ranking Score Formula ({@code matchScore}, 0.00–100.00)</h3>
 * <ul>
 *   <li>If the applicant has no resume or empty extracted resume text, {@code matchScore} defaults to
 *       {@code 0.00} with {@code resumeDataValid = false}; no fake rule-based or semantic score is invented.</li>
 *   <li>Otherwise, base domain weights are allocated as:
 *       <ul>
 *         <li><b>Required Skills Match</b> ({@link ResumeJobMatchingService}): weight {@code 0.60}</li>
 *         <li><b>Semantic AI Alignment</b> ({@link SemanticMatchingService}, only when {@code includeSemantic=true} and available): weight {@code 0.25}</li>
 *         <li><b>Experience Alignment</b> (only when both candidate and job specify parseable numeric years alongside at least one match signal): weight {@code 0.15}</li>
 *       </ul>
 *       Weights are re-normalized strictly across whichever components are actually available so the resulting
 *       {@code matchScore} remains on a 0.00–100.00 scale without fabricating missing inputs. When only
 *       rule-based skill matching is active and no numeric experience comparison applies, {@code matchScore}
 *       equals the exact deterministic skill match percentage.</li>
 *   <li><b>Tie-breaking & Competition Ranking:</b> Standard competition ranking ({@code 1, 1, 3}) is assigned by
 *       {@code matchScore} descending across all applicants for the job. Ties in {@code matchScore} are ordered
 *       deterministically by matched skills count (desc), missing skills count (asc), application status progression
 *       ({@code SELECTED > INTERVIEW > SHORTLISTED > APPLIED > REJECTED}), earliest {@code appliedAt} (asc), and {@code candidateId} (asc).</li>
 * </ul>
 */
@Service
public class CandidateRankingService {

    static final double WEIGHT_RULE_BASED = 0.60;
    static final double WEIGHT_SEMANTIC = 0.25;
    static final double WEIGHT_EXPERIENCE = 0.15;

    private static final Logger log = LoggerFactory.getLogger(CandidateRankingService.class);
    private static final Pattern RANGE_YEARS_PATTERN = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*(?:-|to)\\s*(\\d+(?:\\.\\d+)?)\\s*(?:\\+?\\s*(?:years?|yrs?))?"
    );
    private static final Pattern YEARS_PATTERN = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*\\+?\\s*(?:years?|yrs?)"
    );
    private static final Pattern MONTHS_PATTERN = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*\\+?\\s*(?:months?|mos?)"
    );

    private static final Comparator<CandidateRankingDTO> CANONICAL_RANK_ORDER =
            Comparator.comparingDouble(CandidateRankingDTO::getMatchScore).reversed()
                    .thenComparing(
                            Comparator.comparingInt((CandidateRankingDTO dto) -> safeListSize(dto.getMatchedSkills()))
                                    .reversed()
                    )
                    .thenComparingInt(dto -> safeListSize(dto.getMissingSkills()))
                    .thenComparing(
                            Comparator.comparingInt((CandidateRankingDTO dto) -> statusPriority(dto.getApplicationStatus()))
                                    .reversed()
                    )
                    .thenComparing(
                            CandidateRankingDTO::getAppliedAt,
                            Comparator.nullsLast(Comparator.naturalOrder())
                    )
                    .thenComparing(
                            CandidateRankingDTO::getCandidateId,
                            Comparator.nullsLast(Comparator.naturalOrder())
                    );

    private final RecruiterRepository recruiterRepository;
    private final JobDescriptionRepository jobDescriptionRepository;
    private final JobApplicationRepository jobApplicationRepository;
    private final ResumeJobMatchingService resumeJobMatchingService;
    private final SemanticMatchingService semanticMatchingService;

    public CandidateRankingService(
            RecruiterRepository recruiterRepository,
            JobDescriptionRepository jobDescriptionRepository,
            JobApplicationRepository jobApplicationRepository,
            ResumeJobMatchingService resumeJobMatchingService
    ) {
        this(
                recruiterRepository,
                jobDescriptionRepository,
                jobApplicationRepository,
                resumeJobMatchingService,
                null
        );
    }

    @Autowired
    public CandidateRankingService(
            RecruiterRepository recruiterRepository,
            JobDescriptionRepository jobDescriptionRepository,
            JobApplicationRepository jobApplicationRepository,
            ResumeJobMatchingService resumeJobMatchingService,
            SemanticMatchingService semanticMatchingService
    ) {
        this.recruiterRepository = Objects.requireNonNull(recruiterRepository, "RecruiterRepository must not be null");
        this.jobDescriptionRepository = Objects.requireNonNull(jobDescriptionRepository, "JobDescriptionRepository must not be null");
        this.jobApplicationRepository = Objects.requireNonNull(jobApplicationRepository, "JobApplicationRepository must not be null");
        this.resumeJobMatchingService = Objects.requireNonNull(resumeJobMatchingService, "ResumeJobMatchingService must not be null");
        this.semanticMatchingService = semanticMatchingService;
    }

    /**
     * Ranks applicants for a job owned by the authenticated recruiter with optional filtering, sorting, and pagination.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<CandidateRankingDTO> getJobCandidateRankings(
            String authenticatedEmail,
            Long jobId,
            ApplicationStatus status,
            Long candidateIdFilter,
            String keyword,
            boolean includeSemantic,
            Pageable pageable
    ) {
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        JobDescription job = getJobOrThrow(jobId);
        enforceRecruiterOwnership(recruiter, job);

        return evaluateAndPageRankings(job, status, candidateIdFilter, keyword, includeSemantic, pageable);
    }

    /**
     * Retrieves a single candidate's ranking evaluation for a job owned by the authenticated recruiter.
     */
    @Transactional(readOnly = true)
    public CandidateRankingDTO getCandidateRankingForJob(
            String authenticatedEmail,
            Long jobId,
            Long candidateId,
            boolean includeSemantic
    ) {
        Recruiter recruiter = getRecruiterByEmail(authenticatedEmail);
        JobDescription job = getJobOrThrow(jobId);
        enforceRecruiterOwnership(recruiter, job);

        return findCandidateRanking(job, candidateId, includeSemantic);
    }

    /**
     * Administrator endpoint helper: ranks applicants for any job on the platform without recruiter-ownership checks.
     */
    @Transactional(readOnly = true)
    public PagedResponseDTO<CandidateRankingDTO> getAdminJobCandidateRankings(
            Long jobId,
            ApplicationStatus status,
            Long candidateIdFilter,
            String keyword,
            boolean includeSemantic,
            Pageable pageable
    ) {
        JobDescription job = getJobOrThrow(jobId);
        return evaluateAndPageRankings(job, status, candidateIdFilter, keyword, includeSemantic, pageable);
    }

    /**
     * Administrator endpoint helper: retrieves a single candidate's ranking evaluation for any job on the platform.
     */
    @Transactional(readOnly = true)
    public CandidateRankingDTO getAdminCandidateRankingForJob(
            Long jobId,
            Long candidateId,
            boolean includeSemantic
    ) {
        JobDescription job = getJobOrThrow(jobId);
        return findCandidateRanking(job, candidateId, includeSemantic);
    }

    private PagedResponseDTO<CandidateRankingDTO> evaluateAndPageRankings(
            JobDescription job,
            ApplicationStatus status,
            Long candidateIdFilter,
            String keyword,
            boolean includeSemantic,
            Pageable pageable
    ) {
        if (candidateIdFilter != null && candidateIdFilter <= 0) {
            throw new IllegalArgumentException("Candidate ID must be a positive number");
        }
        Pageable effectivePageable = pageable != null
                ? pageable
                : PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "matchScore"));

        List<RankedEntry> allRanked = buildRankedEntries(job, includeSemantic);

        String normalizedKeyword = trimToNull(keyword);
        List<CandidateRankingDTO> filtered = allRanked.stream()
                .filter(entry -> status == null || entry.dto().getApplicationStatus() == status)
                .filter(entry -> candidateIdFilter == null || candidateIdFilter.equals(entry.dto().getCandidateId()))
                .filter(entry -> matchesKeyword(entry, normalizedKeyword))
                .map(RankedEntry::dto)
                .toList();

        Comparator<CandidateRankingDTO> comparator = resolveComparator(effectivePageable.getSort());
        List<CandidateRankingDTO> sorted = filtered.stream()
                .sorted(comparator)
                .toList();

        return paginateList(sorted, effectivePageable);
    }

    private CandidateRankingDTO findCandidateRanking(
            JobDescription job,
            Long candidateId,
            boolean includeSemantic
    ) {
        Long validCandidateId = requirePositiveId(candidateId, "Candidate ID");
        List<RankedEntry> allRanked = buildRankedEntries(job, includeSemantic);
        return allRanked.stream()
                .map(RankedEntry::dto)
                .filter(dto -> validCandidateId.equals(dto.getCandidateId()))
                .findFirst()
                .orElseThrow(() -> new EntityNotFoundException(
                        "No ranking found for candidate id " + validCandidateId + " on job id " + job.getId()
                ));
    }

    private List<RankedEntry> buildRankedEntries(JobDescription job, boolean includeSemantic) {
        List<JobApplication> rawApplications = jobApplicationRepository.findByJobDescriptionId(job.getId());
        if (rawApplications == null || rawApplications.isEmpty()) {
            return List.of();
        }

        List<JobApplication> uniqueApplications = deduplicateApplicationsByCandidate(rawApplications);
        if (uniqueApplications.isEmpty()) {
            return List.of();
        }

        List<String> requiredSkills = resumeJobMatchingService.extractRequiredSkills(job);
        List<EvaluatedApplicant> evaluated = new ArrayList<>(uniqueApplications.size());
        for (JobApplication application : uniqueApplications) {
            evaluated.add(evaluateApplicant(application, job, requiredSkills, includeSemantic));
        }

        evaluated.sort((left, right) -> CANONICAL_RANK_ORDER.compare(left.dto(), right.dto()));

        List<RankedEntry> ranked = new ArrayList<>(evaluated.size());
        int currentRank = 0;
        double previousScore = Double.NaN;

        for (int i = 0; i < evaluated.size(); i++) {
            EvaluatedApplicant item = evaluated.get(i);
            CandidateRankingDTO dto = item.dto();
            double score = dto.getMatchScore();
            if (i == 0 || Double.compare(score, previousScore) != 0) {
                currentRank = i + 1;
                previousScore = score;
            }
            dto.setCandidateRank(currentRank);
            ranked.add(new RankedEntry(dto, item.candidateDesignation()));
        }

        return ranked;
    }

    private List<JobApplication> deduplicateApplicationsByCandidate(List<JobApplication> rawApplications) {
        Map<Long, JobApplication> deduplicated = new LinkedHashMap<>();
        for (JobApplication application : rawApplications) {
            if (application == null || application.getCandidate() == null || application.getCandidate().getId() == null) {
                continue;
            }
            Long candidateId = application.getCandidate().getId();
            deduplicated.merge(candidateId, application, this::selectPreferredApplication);
        }
        return List.copyOf(deduplicated.values());
    }

    private JobApplication selectPreferredApplication(JobApplication existing, JobApplication incoming) {
        boolean existingHasText = hasValidResumeText(existing.getResume());
        boolean incomingHasText = hasValidResumeText(incoming.getResume());
        if (existingHasText != incomingHasText) {
            return incomingHasText ? incoming : existing;
        }

        int existingPriority = statusPriority(existing.getStatus());
        int incomingPriority = statusPriority(incoming.getStatus());
        if (existingPriority != incomingPriority) {
            return incomingPriority > existingPriority ? incoming : existing;
        }

        LocalDateTime existingApplied = existing.getAppliedAt();
        LocalDateTime incomingApplied = incoming.getAppliedAt();
        if (existingApplied != null && incomingApplied != null && !existingApplied.equals(incomingApplied)) {
            return incomingApplied.isAfter(existingApplied) ? incoming : existing;
        }

        if (existing.getId() != null && incoming.getId() != null) {
            return incoming.getId() > existing.getId() ? incoming : existing;
        }
        return existing;
    }

    private EvaluatedApplicant evaluateApplicant(
            JobApplication application,
            JobDescription job,
            List<String> requiredSkills,
            boolean includeSemantic
    ) {
        Candidate candidate = application.getCandidate();
        Resume resume = application.getResume();
        boolean resumeValid = hasValidResumeText(resume);

        Long resumeId = resume != null ? resume.getId() : null;
        String candidateName = candidate.getFullName();
        String candidateExperience = trimToNull(candidate.getExperience());
        String candidateDesignation = trimToNull(candidate.getCurrentDesignation());
        ApplicationStatus status = application.getStatus();

        if (!resumeValid) {
            String explanation = "Resume is missing or contains no extracted text; no resume-job match score could be computed (baseline ranking score 0.00).";
            CandidateRankingDTO dto = new CandidateRankingDTO(
                    0,
                    application.getId(),
                    candidate.getId(),
                    candidateName,
                    resumeId,
                    job.getId(),
                    job.getJobTitle(),
                    0.0,
                    null,
                    null,
                    null,
                    candidateExperience,
                    List.of(),
                    requiredSkills,
                    List.of(),
                    status,
                    application.getAppliedAt(),
                    false,
                    "MISSING_RESUME_DATA",
                    explanation
            );
            return new EvaluatedApplicant(dto, candidateDesignation);
        }

        Double ruleBasedScore = null;
        List<String> matchedSkills = List.of();
        List<String> missingSkills = List.of();
        if (!requiredSkills.isEmpty()) {
            ResumeJobMatchDTO ruleMatch = resumeJobMatchingService.evaluateMatch(resume, job);
            ruleBasedScore = ruleMatch.getMatchPercentage();
            matchedSkills = ruleMatch.getMatchedSkills();
            missingSkills = ruleMatch.getMissingSkills();
        }

        Double semanticScore = null;
        List<String> relevantExperience = List.of();
        boolean semanticUnavailable = false;
        if (includeSemantic && semanticMatchingService != null
                && job.getJobDescription() != null && !job.getJobDescription().isBlank()) {
            try {
                SemanticMatchDTO semanticMatch = semanticMatchingService.evaluateSemanticMatch(
                        resume.getExtractedText(),
                        job.getJobDescription(),
                        job.getRequiredSkills()
                );
                if (semanticMatch != null) {
                    semanticScore = clampScore(semanticMatch.semanticMatchScore());
                    relevantExperience = semanticMatch.relevantExperience();
                }
            } catch (RuntimeException ex) {
                semanticUnavailable = true;
                log.warn(
                        "Semantic matching unavailable while ranking candidateId={} for jobId={}: {}",
                        candidate.getId(),
                        job.getId(),
                        ex.getMessage()
                );
            }
        }

        Double experienceScore = computeExperienceScore(
                candidateExperience,
                job.getExperienceRequired()
        );

        ScoreComputation computation = computeCompositeScore(
                ruleBasedScore,
                semanticScore,
                experienceScore,
                matchedSkills.size(),
                requiredSkills.size(),
                semanticUnavailable
        );

        CandidateRankingDTO dto = new CandidateRankingDTO(
                0,
                application.getId(),
                candidate.getId(),
                candidateName,
                resumeId,
                job.getId(),
                job.getJobTitle(),
                computation.finalScore(),
                ruleBasedScore,
                semanticScore,
                computation.usedExperience() ? experienceScore : null,
                candidateExperience,
                matchedSkills,
                missingSkills,
                relevantExperience,
                status,
                application.getAppliedAt(),
                true,
                computation.scoreSource(),
                computation.explanation()
        );
        return new EvaluatedApplicant(dto, candidateDesignation);
    }

    private ScoreComputation computeCompositeScore(
            Double ruleBasedScore,
            Double semanticScore,
            Double experienceScore,
            int matchedCount,
            int totalRequiredCount,
            boolean semanticUnavailable
    ) {
        if (ruleBasedScore == null && semanticScore == null) {
            String note = "Job has no required skills defined and semantic matching was not available; assigned baseline score 0.00.";
            return new ScoreComputation(0.0, "MISSING_JOB_SKILLS", false, note);
        }

        double weightSum = 0.0;
        double weightedTotal = 0.0;
        if (ruleBasedScore != null) {
            weightSum += WEIGHT_RULE_BASED;
            weightedTotal += WEIGHT_RULE_BASED * ruleBasedScore;
        }
        if (semanticScore != null) {
            weightSum += WEIGHT_SEMANTIC;
            weightedTotal += WEIGHT_SEMANTIC * semanticScore;
        }

        boolean useExperience = experienceScore != null;
        if (useExperience) {
            weightSum += WEIGHT_EXPERIENCE;
            weightedTotal += WEIGHT_EXPERIENCE * experienceScore;
        }

        double finalScore = roundTwoDecimals(weightedTotal / weightSum);
        String scoreSource = resolveScoreSource(ruleBasedScore != null, semanticScore != null, useExperience);

        List<String> parts = new ArrayList<>();
        if (ruleBasedScore != null) {
            double pctWeight = roundTwoDecimals((WEIGHT_RULE_BASED / weightSum) * 100.0);
            parts.add(String.format(
                    Locale.ROOT,
                    "Required skills match %.2f%% (%d/%d skills, normalized weight %.2f%%)",
                    ruleBasedScore,
                    matchedCount,
                    totalRequiredCount,
                    pctWeight
            ));
        }
        if (semanticScore != null) {
            double pctWeight = roundTwoDecimals((WEIGHT_SEMANTIC / weightSum) * 100.0);
            parts.add(String.format(
                    Locale.ROOT,
                    "Semantic AI score %.2f%% (normalized weight %.2f%%)",
                    semanticScore,
                    pctWeight
            ));
        }
        if (useExperience) {
            double pctWeight = roundTwoDecimals((WEIGHT_EXPERIENCE / weightSum) * 100.0);
            parts.add(String.format(
                    Locale.ROOT,
                    "Experience alignment %.2f%% (normalized weight %.2f%%)",
                    experienceScore,
                    pctWeight
            ));
        }

        StringBuilder explanation = new StringBuilder();
        explanation.append(String.format(Locale.ROOT, "Final match score %.2f%% computed from: ", finalScore))
                .append(String.join("; ", parts))
                .append(".");
        if (semanticUnavailable) {
            explanation.append(" Semantic AI scoring was unavailable during evaluation, so no AI score was fabricated.");
        }
        return new ScoreComputation(finalScore, scoreSource, useExperience, explanation.toString());
    }

    private String resolveScoreSource(boolean hasRule, boolean hasSemantic, boolean hasExperience) {
        if (hasRule && hasSemantic && hasExperience) {
            return "HYBRID_FULL";
        }
        if (hasRule && hasSemantic) {
            return "HYBRID_RULE_AND_SEMANTIC";
        }
        if (hasRule && hasExperience) {
            return "RULE_BASED_AND_EXPERIENCE";
        }
        if (hasRule) {
            return "RULE_BASED";
        }
        if (hasSemantic && hasExperience) {
            return "SEMANTIC_AND_EXPERIENCE";
        }
        return "SEMANTIC_ONLY";
    }

    /**
     * Computes numeric experience alignment ONLY when both candidate experience and job experience requirement
     * express parseable numeric durations (or fresher/entry-level = 0 years). Returns {@code null} otherwise.
     */
    static Double computeExperienceScore(String candidateExperienceRaw, String jobExperienceRequiredRaw) {
        Double candidateYears = parseCandidateExperienceYears(candidateExperienceRaw);
        Double requiredMinYears = parseRequiredMinimumYears(jobExperienceRequiredRaw);
        if (candidateYears == null || requiredMinYears == null) {
            return null;
        }
        if (requiredMinYears <= 0.0 || candidateYears >= requiredMinYears) {
            return 100.0;
        }
        return roundTwoDecimals((candidateYears / requiredMinYears) * 100.0);
    }

    static Double parseCandidateExperienceYears(String raw) {
        String text = normalizeExperienceText(raw);
        if (text == null) {
            return null;
        }
        if (isFresherKeyword(text)) {
            return 0.0;
        }
        Matcher rangeMatcher = RANGE_YEARS_PATTERN.matcher(text);
        if (rangeMatcher.find()) {
            double low = Double.parseDouble(rangeMatcher.group(1));
            double high = Double.parseDouble(rangeMatcher.group(2));
            return (low + high) / 2.0;
        }
        Matcher yearsMatcher = YEARS_PATTERN.matcher(text);
        if (yearsMatcher.find()) {
            return Double.parseDouble(yearsMatcher.group(1));
        }
        Matcher monthsMatcher = MONTHS_PATTERN.matcher(text);
        if (monthsMatcher.find()) {
            return Double.parseDouble(monthsMatcher.group(1)) / 12.0;
        }
        if (text.matches("\\d+(?:\\.\\d+)?\\+?")) {
            return Double.parseDouble(text.replace("+", ""));
        }
        return null;
    }

    static Double parseRequiredMinimumYears(String raw) {
        String text = normalizeExperienceText(raw);
        if (text == null) {
            return null;
        }
        if (isFresherKeyword(text)) {
            return 0.0;
        }
        Matcher rangeMatcher = RANGE_YEARS_PATTERN.matcher(text);
        if (rangeMatcher.find()) {
            return Double.parseDouble(rangeMatcher.group(1));
        }
        Matcher yearsMatcher = YEARS_PATTERN.matcher(text);
        if (yearsMatcher.find()) {
            return Double.parseDouble(yearsMatcher.group(1));
        }
        Matcher monthsMatcher = MONTHS_PATTERN.matcher(text);
        if (monthsMatcher.find()) {
            return Double.parseDouble(monthsMatcher.group(1)) / 12.0;
        }
        if (text.matches("\\d+(?:\\.\\d+)?\\+?")) {
            return Double.parseDouble(text.replace("+", ""));
        }
        return null;
    }

    private static String normalizeExperienceText(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isFresherKeyword(String text) {
        return text.contains("fresher")
                || text.contains("entry level")
                || text.contains("entry-level")
                || text.contains("no experience");
    }

    private boolean hasValidResumeText(Resume resume) {
        return resume != null && resume.getExtractedText() != null && !resume.getExtractedText().isBlank();
    }

    private boolean matchesKeyword(RankedEntry entry, String normalizedKeyword) {
        if (normalizedKeyword == null) {
            return true;
        }
        String lower = normalizedKeyword.toLowerCase(Locale.ROOT);
        String name = entry.dto().getCandidateName();
        if (name != null && name.toLowerCase(Locale.ROOT).contains(lower)) {
            return true;
        }
        String designation = entry.candidateDesignation();
        if (designation != null && designation.toLowerCase(Locale.ROOT).contains(lower)) {
            return true;
        }
        String exp = entry.dto().getCandidateExperience();
        return exp != null && exp.toLowerCase(Locale.ROOT).contains(lower);
    }

    private Comparator<CandidateRankingDTO> resolveComparator(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return CANONICAL_RANK_ORDER;
        }
        Sort.Order order = sort.iterator().next();
        String property = order.getProperty();
        boolean ascending = order.isAscending();

        if ("matchScore".equals(property)) {
            return ascending ? CANONICAL_RANK_ORDER.reversed() : CANONICAL_RANK_ORDER;
        }

        Comparator<CandidateRankingDTO> primary;
        switch (property) {
            case "candidateRank" -> primary = Comparator.comparingInt(CandidateRankingDTO::getCandidateRank);
            case "ruleBasedMatchScore" -> primary = Comparator.comparing(
                    CandidateRankingDTO::getRuleBasedMatchScore,
                    Comparator.nullsFirst(Comparator.naturalOrder())
            );
            case "semanticMatchScore" -> primary = Comparator.comparing(
                    CandidateRankingDTO::getSemanticMatchScore,
                    Comparator.nullsFirst(Comparator.naturalOrder())
            );
            case "appliedAt" -> primary = Comparator.comparing(
                    CandidateRankingDTO::getAppliedAt,
                    Comparator.nullsLast(Comparator.naturalOrder())
            );
            case "candidateName" -> primary = Comparator.comparing(
                    dto -> dto.getCandidateName() == null ? "" : dto.getCandidateName(),
                    String.CASE_INSENSITIVE_ORDER
            );
            case "status" -> primary = Comparator.comparingInt(
                    dto -> statusPriority(dto.getApplicationStatus())
            );
            default -> {
                return CANONICAL_RANK_ORDER;
            }
        }
        if (!ascending) {
            primary = primary.reversed();
        }
        return primary.thenComparing(CANONICAL_RANK_ORDER);
    }

    private PagedResponseDTO<CandidateRankingDTO> paginateList(List<CandidateRankingDTO> items, Pageable pageable) {
        long totalElements = items.size();
        int pageSize = pageable.getPageSize();
        int pageNumber = pageable.getPageNumber();
        int fromIndex = pageNumber * pageSize;

        List<CandidateRankingDTO> slice;
        if (fromIndex >= items.size()) {
            slice = List.of();
        } else {
            int toIndex = Math.min(fromIndex + pageSize, items.size());
            slice = items.subList(fromIndex, toIndex);
        }

        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / pageSize);
        boolean last = totalPages == 0 || pageNumber >= totalPages - 1;
        return new PagedResponseDTO<>(slice, pageNumber, pageSize, totalElements, totalPages, last);
    }

    private Recruiter getRecruiterByEmail(String authenticatedEmail) {
        String email = trimToNull(authenticatedEmail);
        if (email == null) {
            throw new IllegalArgumentException("Authenticated user email must not be null or blank");
        }
        String normalized = email.toLowerCase(Locale.ROOT);
        return recruiterRepository.findByUserEmailIgnoreCase(normalized)
                .orElseThrow(() -> new EntityNotFoundException("Recruiter profile not found for user: " + normalized));
    }

    private JobDescription getJobOrThrow(Long jobId) {
        Long validJobId = requirePositiveId(jobId, "Job ID");
        return jobDescriptionRepository.findById(validJobId)
                .orElseThrow(() -> new EntityNotFoundException("Job description not found with id: " + validJobId));
    }

    private void enforceRecruiterOwnership(Recruiter recruiter, JobDescription job) {
        if (job.getRecruiter() == null || !job.getRecruiter().getId().equals(recruiter.getId())) {
            throw new AccessDeniedException("You do not have permission to access rankings for another recruiter's job");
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

    private static int safeListSize(List<String> list) {
        return list == null ? 0 : list.size();
    }

    private static int statusPriority(ApplicationStatus status) {
        if (status == null) {
            return 0;
        }
        return switch (status) {
            case SELECTED -> 5;
            case INTERVIEW -> 4;
            case SHORTLISTED -> 3;
            case APPLIED -> 2;
            case REJECTED -> 1;
        };
    }

    private static Double clampScore(Double score) {
        if (score == null || Double.isNaN(score) || Double.isInfinite(score)) {
            return null;
        }
        return roundTwoDecimals(Math.max(0.0, Math.min(100.0, score)));
    }

    private static double roundTwoDecimals(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private record EvaluatedApplicant(CandidateRankingDTO dto, String candidateDesignation) {
    }

    private record RankedEntry(CandidateRankingDTO dto, String candidateDesignation) {
    }

    private record ScoreComputation(
            double finalScore,
            String scoreSource,
            boolean usedExperience,
            String explanation
    ) {
    }
}
