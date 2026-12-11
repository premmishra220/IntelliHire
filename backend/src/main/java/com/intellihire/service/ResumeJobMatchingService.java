package com.intellihire.service;

import com.intellihire.dto.ResumeJobMatchDTO;
import com.intellihire.entity.JobDescription;
import com.intellihire.entity.Resume;
import com.intellihire.repository.JobDescriptionRepository;
import com.intellihire.repository.ResumeRepository;
import jakarta.persistence.EntityNotFoundException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service layer for performing Java-based skill matching between a {@link Resume}
 * and a {@link JobDescription}.
 */
@Service
public class ResumeJobMatchingService {

    private static final String SKILL_BOUNDARY_CHAR_CLASS = "[a-z0-9_+#]";

    private final ResumeRepository resumeRepository;
    private final JobDescriptionRepository jobDescriptionRepository;

    /**
     * Constructs a {@code ResumeJobMatchingService} with its required repositories.
     *
     * @param resumeRepository         repository used to fetch {@link Resume} records
     * @param jobDescriptionRepository repository used to fetch {@link JobDescription} records
     */
    public ResumeJobMatchingService(
            ResumeRepository resumeRepository,
            JobDescriptionRepository jobDescriptionRepository
    ) {
        this.resumeRepository = resumeRepository;
        this.jobDescriptionRepository = jobDescriptionRepository;
    }

    /**
     * Matches a persisted resume's extracted text against a job description's required skills
     * using normalized, boundary-aware, case-insensitive Java skill matching.
     *
     * @param resumeId ID of the {@link Resume} to evaluate
     * @param jobId    ID of the target {@link JobDescription}
     * @return a {@link ResumeJobMatchDTO} summarizing matched skills, missing skills, and match percentage
     * @throws IllegalArgumentException if IDs are invalid, resume extracted text is empty, or required skills are missing
     * @throws EntityNotFoundException  if no resume or job description exists for the given IDs
     */
    @Transactional(readOnly = true)
    public ResumeJobMatchDTO matchResumeWithJob(Long resumeId, Long jobId) {
        if (resumeId == null || resumeId <= 0) {
            throw new IllegalArgumentException("Resume ID must be a positive number");
        }
        if (jobId == null || jobId <= 0) {
            throw new IllegalArgumentException("Job ID must be a positive number");
        }

        Resume resume = resumeRepository.findById(resumeId)
                .orElseThrow(() -> new EntityNotFoundException("Resume not found with id: " + resumeId));

        JobDescription jobDescription = jobDescriptionRepository.findById(jobId)
                .orElseThrow(() -> new EntityNotFoundException("Job description not found with id: " + jobId));

        return evaluateMatch(resume, jobDescription);
    }

    /**
     * Evaluates deterministic skill matching directly against loaded {@link Resume} and {@link JobDescription} entities.
     *
     * @param resume         loaded {@link Resume} entity
     * @param jobDescription loaded {@link JobDescription} entity
     * @return a {@link ResumeJobMatchDTO} summarizing matched skills, missing skills, and match percentage
     * @throws IllegalArgumentException if resume extracted text or job required skills are missing/empty
     */
    public ResumeJobMatchDTO evaluateMatch(Resume resume, JobDescription jobDescription) {
        if (resume == null) {
            throw new IllegalArgumentException("Resume must not be null for matching");
        }
        if (jobDescription == null) {
            throw new IllegalArgumentException("Job description must not be null for matching");
        }

        String normalizedResumeText = normalizeForComparison(resume.getExtractedText());
        if (normalizedResumeText.isEmpty()) {
            throw new IllegalArgumentException(
                    "Resume with id " + resume.getId() + " does not contain extracted text for matching"
            );
        }

        List<String> totalRequiredSkills = extractRequiredSkills(jobDescription);
        if (totalRequiredSkills.isEmpty()) {
            throw new IllegalArgumentException(
                    "Job description with id " + jobDescription.getId() + " does not contain required skills for matching"
            );
        }

        List<String> matchedSkills = new ArrayList<>();
        List<String> missingSkills = new ArrayList<>();

        for (String skill : totalRequiredSkills) {
            String normalizedSkill = normalizeForComparison(skill);
            if (containsCompleteSkill(normalizedResumeText, normalizedSkill)) {
                matchedSkills.add(skill);
            } else {
                missingSkills.add(skill);
            }
        }

        double matchPercentage = calculateMatchPercentage(matchedSkills.size(), totalRequiredSkills.size());
        String matchExplanation = buildMatchExplanation(
                matchedSkills,
                missingSkills,
                totalRequiredSkills.size(),
                matchPercentage
        );

        return new ResumeJobMatchDTO(
                resume.getId(),
                jobDescription.getId(),
                resume.getCandidateName(),
                jobDescription.getJobTitle(),
                List.copyOf(matchedSkills),
                List.copyOf(missingSkills),
                matchPercentage,
                matchExplanation
        );
    }

    /**
     * Parses, trims, and deduplicates the required skills declared on a {@link JobDescription}
     * while preserving readable casing.
     */
    public List<String> extractRequiredSkills(JobDescription jobDescription) {
        if (jobDescription == null) {
            return List.of();
        }
        return parseRequiredSkills(jobDescription.getRequiredSkills());
    }

    private List<String> parseRequiredSkills(String requiredSkills) {
        if (requiredSkills == null || requiredSkills.isBlank()) {
            return List.of();
        }
        Map<String, String> uniqueSkills = new LinkedHashMap<>();
        String[] tokens = requiredSkills.split("[,;\\r\\n]+");
        for (String token : tokens) {
            String readableSkill = normalizeReadableSkill(token);
            if (!readableSkill.isEmpty()) {
                uniqueSkills.putIfAbsent(readableSkill.toLowerCase(Locale.ROOT), readableSkill);
            }
        }
        return List.copyOf(uniqueSkills.values());
    }

    private String normalizeReadableSkill(String skill) {
        if (skill == null) {
            return "";
        }
        return skill.trim().replaceAll("\\s+", " ");
    }

    private String normalizeForComparison(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        return text.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private boolean containsCompleteSkill(String normalizedResumeText, String normalizedSkill) {
        if (normalizedSkill.isEmpty()) {
            return false;
        }
        String regex = "(?<!" + SKILL_BOUNDARY_CHAR_CLASS + ")"
                + Pattern.quote(normalizedSkill)
                + "(?!" + SKILL_BOUNDARY_CHAR_CLASS + ")";
        return Pattern.compile(regex).matcher(normalizedResumeText).find();
    }

    private double calculateMatchPercentage(int matchedCount, int totalRequiredCount) {
        if (totalRequiredCount <= 0) {
            return 0.0;
        }
        double rawPercentage = ((double) matchedCount / totalRequiredCount) * 100.0;
        return Math.round(rawPercentage * 100.0) / 100.0;
    }

    private String buildMatchExplanation(
            List<String> matchedSkills,
            List<String> missingSkills,
            int totalRequiredCount,
            double matchPercentage
    ) {
        return String.format(
                Locale.ROOT,
                "Matched %d of %d required skills (%.2f%%). Matched skills: %s. Missing skills: %s.",
                matchedSkills.size(),
                totalRequiredCount,
                matchPercentage,
                matchedSkills.isEmpty() ? "None" : String.join(", ", matchedSkills),
                missingSkills.isEmpty() ? "None" : String.join(", ", missingSkills)
        );
    }
}
