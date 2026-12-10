package com.intellihire.repository;

import com.intellihire.entity.JobApplication;
import java.util.List;
import java.util.Optional;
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
    @EntityGraph(attributePaths = {"candidate", "jobDescription", "resume"})
    List<JobApplication> findAll();

    @Override
    @EntityGraph(attributePaths = {"candidate", "jobDescription", "resume"})
    Optional<JobApplication> findById(Long id);

    /**
     * Retrieves all applications submitted by a specific candidate.
     *
     * @param candidateId ID of the candidate
     * @return list of matching {@link JobApplication} entities
     */
    @EntityGraph(attributePaths = {"candidate", "jobDescription", "resume"})
    List<JobApplication> findByCandidateId(Long candidateId);

    /**
     * Retrieves all applications submitted for a specific job description.
     *
     * @param jobDescriptionId ID of the job description
     * @return list of matching {@link JobApplication} entities
     */
    @EntityGraph(attributePaths = {"candidate", "jobDescription", "resume"})
    List<JobApplication> findByJobDescriptionId(Long jobDescriptionId);
}
