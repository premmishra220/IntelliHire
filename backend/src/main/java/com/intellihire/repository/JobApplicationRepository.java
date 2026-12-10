package com.intellihire.repository;

import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.JobApplication;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
