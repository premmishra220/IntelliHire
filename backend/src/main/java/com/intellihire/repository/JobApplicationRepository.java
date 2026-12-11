package com.intellihire.repository;

import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.JobApplication;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for performing CRUD and query operations on {@link JobApplication} entities.
 */
public interface JobApplicationRepository extends JpaRepository<JobApplication, Long> {

    /**
     * Checks whether a candidate has already applied to the given job description.
     *
     * @param candidateId      ID of the candidate
     * @param jobDescriptionId ID of the job description
     * @return {@code true} if an application already exists
     */
    boolean existsByCandidateIdAndJobDescriptionId(Long candidateId, Long jobDescriptionId);

    boolean existsByResumeId(Long resumeId);

    @Override
    @EntityGraph(attributePaths = {"candidate", "jobDescription", "jobDescription.recruiter", "jobDescription.recruiter.user", "resume"})
    List<JobApplication> findAll();

    @Override
    @EntityGraph(attributePaths = {"candidate", "jobDescription", "jobDescription.recruiter", "jobDescription.recruiter.user", "resume"})
    Optional<JobApplication> findById(Long id);

    /**
     * Retrieves all applications submitted by a specific candidate.
     *
     * @param candidateId ID of the candidate
     * @return list of matching {@link JobApplication} entities
     */
    @EntityGraph(attributePaths = {"candidate", "jobDescription", "jobDescription.recruiter", "jobDescription.recruiter.user", "resume"})
    List<JobApplication> findByCandidateId(Long candidateId);

    /**
     * Retrieves all applications submitted for a specific job description.
     *
     * @param jobDescriptionId ID of the job description
     * @return list of matching {@link JobApplication} entities
     */
    @EntityGraph(attributePaths = {"candidate", "jobDescription", "jobDescription.recruiter", "jobDescription.recruiter.user", "resume"})
    List<JobApplication> findByJobDescriptionId(Long jobDescriptionId);

    /**
     * Retrieves all applications for jobs owned by the recruiter identified by email.
     */
    @EntityGraph(attributePaths = {"candidate", "jobDescription", "jobDescription.recruiter", "jobDescription.recruiter.user", "resume"})
    List<JobApplication> findByJobDescriptionRecruiterUserEmailIgnoreCase(String email);

    /**
     * Retrieves paginated applications for jobs owned by a recruiter.
     */
    @EntityGraph(attributePaths = {"candidate", "jobDescription", "jobDescription.recruiter", "jobDescription.recruiter.user", "resume"})
    Page<JobApplication> findByJobDescriptionRecruiterId(Long recruiterId, Pageable pageable);

    /**
     * Retrieves paginated applications filtered by status for jobs owned by a recruiter.
     */
    @EntityGraph(attributePaths = {"candidate", "jobDescription", "jobDescription.recruiter", "jobDescription.recruiter.user", "resume"})
    Page<JobApplication> findByJobDescriptionRecruiterIdAndStatus(
            Long recruiterId,
            ApplicationStatus status,
            Pageable pageable
    );

    /**
     * Retrieves paginated applications submitted by a specific candidate.
     */
    @EntityGraph(attributePaths = {"candidate", "jobDescription", "jobDescription.recruiter", "jobDescription.recruiter.user", "resume"})
    Page<JobApplication> findByCandidateId(Long candidateId, Pageable pageable);

    /**
     * Retrieves paginated applications filtered by status for a specific candidate.
     */
    @EntityGraph(attributePaths = {"candidate", "jobDescription", "jobDescription.recruiter", "jobDescription.recruiter.user", "resume"})
    Page<JobApplication> findByCandidateIdAndStatus(
            Long candidateId,
            ApplicationStatus status,
            Pageable pageable
    );

    /**
     * Aggregates application counts grouped by {@link ApplicationStatus} for a candidate.
     */
    @Query("""
            SELECT ja.status, COUNT(ja)
            FROM JobApplication ja
            WHERE ja.candidate.id = :candidateId
            GROUP BY ja.status
            """)
    List<Object[]> countApplicationsByStatusForCandidate(@Param("candidateId") Long candidateId);

    @Query("""
            SELECT ja.status, COUNT(ja)
            FROM JobApplication ja
            WHERE ja.jobDescription.recruiter.id = :recruiterId
            GROUP BY ja.status
            """)
    List<Object[]> countApplicationsByStatusForRecruiter(@Param("recruiterId") Long recruiterId);

    @EntityGraph(attributePaths = {"candidate", "jobDescription", "jobDescription.recruiter", "resume"})
    @Query("""
            SELECT ja FROM JobApplication ja
            WHERE ja.jobDescription.recruiter.id = :recruiterId
              AND (:status IS NULL OR ja.status = :status)
              AND (:jobId IS NULL OR ja.jobDescription.id = :jobId)
            """)
    Page<JobApplication> findRecruiterApplicationsFiltered(
            @Param("recruiterId") Long recruiterId,
            @Param("status") ApplicationStatus status,
            @Param("jobId") Long jobId,
            Pageable pageable
    );

    @Query("""
            SELECT ja.status, COUNT(ja)
            FROM JobApplication ja
            GROUP BY ja.status
            """)
    List<Object[]> countAllApplicationsByStatus();

    @Query("""
            SELECT ja.jobDescription.id, ja.status, COUNT(ja)
            FROM JobApplication ja
            WHERE ja.jobDescription.id IN :jobIds
            GROUP BY ja.jobDescription.id, ja.status
            """)
    List<Object[]> countApplicationsByStatusForJobIds(@Param("jobIds") Collection<Long> jobIds);

    @EntityGraph(attributePaths = {"candidate", "jobDescription", "jobDescription.recruiter", "resume"})
    @Query("""
            SELECT ja FROM JobApplication ja
            WHERE (:status IS NULL OR ja.status = :status)
              AND (:candidateId IS NULL OR ja.candidate.id = :candidateId)
              AND (:jobId IS NULL OR ja.jobDescription.id = :jobId)
            """)
    Page<JobApplication> findAdminApplicationsFiltered(
            @Param("status") ApplicationStatus status,
            @Param("candidateId") Long candidateId,
            @Param("jobId") Long jobId,
            Pageable pageable
    );
}
