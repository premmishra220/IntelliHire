package com.intellihire.repository;

import com.intellihire.entity.JobDescription;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for performing CRUD and search operations on {@link JobDescription} entities.
 */
public interface JobDescriptionRepository extends JpaRepository<JobDescription, Long> {

    /**
     * Finds all job descriptions posted by the specified company, ignoring case.
     *
     * @param companyName company name to match
     * @return list of matching {@link JobDescription} entities
     */
    List<JobDescription> findByCompanyNameIgnoreCase(String companyName);

    /**
     * Searches for job descriptions whose title contains the given keyword, ignoring case.
     *
     * @param jobTitle partial or full job title keyword to search for
     * @return list of matching {@link JobDescription} entities
     */
    List<JobDescription> findByJobTitleContainingIgnoreCase(String jobTitle);

    /**
     * Finds paginated job descriptions owned by the specified recruiter.
     *
     * @param recruiterId ID of the owning recruiter
     * @param pageable    pagination and sorting configuration
     * @return page of {@link JobDescription} entities
     */
    Page<JobDescription> findByRecruiterId(Long recruiterId, Pageable pageable);
}
