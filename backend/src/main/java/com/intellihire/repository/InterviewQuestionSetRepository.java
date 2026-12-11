package com.intellihire.repository;

import com.intellihire.entity.InterviewGenerationSource;
import com.intellihire.entity.InterviewQuestionSet;
import com.intellihire.entity.QuestionDifficulty;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for persisting and querying {@link InterviewQuestionSet} history.
 */
public interface InterviewQuestionSetRepository extends JpaRepository<InterviewQuestionSet, Long> {

    @EntityGraph(attributePaths = {
            "user",
            "resume",
            "resume.candidate",
            "resume.candidate.user",
            "jobDescription",
            "jobDescription.recruiter",
            "jobDescription.recruiter.user"
    })
    Optional<InterviewQuestionSet> findDetailedById(Long id);

    @EntityGraph(attributePaths = {"user", "resume", "jobDescription"})
    @Query("""
            SELECT iqs FROM InterviewQuestionSet iqs
            WHERE (:sourceType IS NULL OR iqs.sourceType = :sourceType)
              AND (:resumeId IS NULL OR iqs.resume.id = :resumeId)
              AND (:jobId IS NULL OR iqs.jobDescription.id = :jobId)
              AND (:difficulty IS NULL OR iqs.difficultyFilter = :difficulty)
            """)
    Page<InterviewQuestionSet> searchAdminQuestionSets(
            @Param("sourceType") InterviewGenerationSource sourceType,
            @Param("resumeId") Long resumeId,
            @Param("jobId") Long jobId,
            @Param("difficulty") QuestionDifficulty difficulty,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"user", "resume", "jobDescription"})
    @Query("""
            SELECT iqs FROM InterviewQuestionSet iqs
            WHERE iqs.jobDescription IS NOT NULL
              AND iqs.jobDescription.recruiter.id = :recruiterId
              AND (:sourceType IS NULL OR iqs.sourceType = :sourceType)
              AND (:resumeId IS NULL OR iqs.resume.id = :resumeId)
              AND (:jobId IS NULL OR iqs.jobDescription.id = :jobId)
              AND (:difficulty IS NULL OR iqs.difficultyFilter = :difficulty)
            """)
    Page<InterviewQuestionSet> searchRecruiterQuestionSets(
            @Param("recruiterId") Long recruiterId,
            @Param("sourceType") InterviewGenerationSource sourceType,
            @Param("resumeId") Long resumeId,
            @Param("jobId") Long jobId,
            @Param("difficulty") QuestionDifficulty difficulty,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"user", "resume", "jobDescription"})
    @Query("""
            SELECT iqs FROM InterviewQuestionSet iqs
            LEFT JOIN iqs.resume r
            LEFT JOIN r.candidate c
            LEFT JOIN c.user cu
            WHERE iqs.sourceType = com.intellihire.entity.InterviewGenerationSource.RESUME
              AND (iqs.user.id = :userId OR cu.id = :userId OR LOWER(r.email) = LOWER(:email))
              AND (:resumeId IS NULL OR r.id = :resumeId)
              AND (:difficulty IS NULL OR iqs.difficultyFilter = :difficulty)
            """)
    Page<InterviewQuestionSet> searchCandidateQuestionSets(
            @Param("userId") Long userId,
            @Param("email") String email,
            @Param("resumeId") Long resumeId,
            @Param("difficulty") QuestionDifficulty difficulty,
            Pageable pageable
    );

    List<InterviewQuestionSet> findByUserId(Long userId);

    List<InterviewQuestionSet> findByResumeId(Long resumeId);

    List<InterviewQuestionSet> findByJobDescriptionId(Long jobId);
}
