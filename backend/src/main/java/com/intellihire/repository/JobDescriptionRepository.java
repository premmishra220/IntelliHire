package com.intellihire.repository;

import com.intellihire.entity.JobDescription;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    long countByRecruiterId(Long recruiterId);

    long countByRecruiterIdAndActiveTrue(Long recruiterId);

    @EntityGraph(attributePaths = {"recruiter"})
    @Query("""
            SELECT j FROM JobDescription j
            WHERE j.recruiter.id = :recruiterId
              AND (:active IS NULL OR j.active = :active)
              AND (:location IS NULL OR LOWER(COALESCE(j.location, '')) LIKE LOWER(CONCAT('%', :location, '%')))
              AND (
                    :keyword IS NULL
                    OR LOWER(j.jobTitle) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(j.companyName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(j.requiredSkills, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(j.jobDescription) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  )
            """)
    Page<JobDescription> searchRecruiterJobs(
            @Param("recruiterId") Long recruiterId,
            @Param("keyword") String keyword,
            @Param("active") Boolean active,
            @Param("location") String location,
            Pageable pageable
    );

    long countByActiveTrue();

    @EntityGraph(attributePaths = {"recruiter", "recruiter.user"})
    @Query("""
            SELECT j FROM JobDescription j
            LEFT JOIN j.recruiter rec
            WHERE (:recruiterId IS NULL OR rec.id = :recruiterId)
              AND (:active IS NULL OR j.active = :active)
              AND (:location IS NULL OR LOWER(COALESCE(j.location, '')) LIKE LOWER(CONCAT('%', :location, '%')))
              AND (
                    :keyword IS NULL
                    OR LOWER(j.jobTitle) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(j.companyName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(j.requiredSkills, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(j.jobDescription) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  )
            """)
    Page<JobDescription> searchAllJobs(
            @Param("recruiterId") Long recruiterId,
            @Param("keyword") String keyword,
            @Param("active") Boolean active,
            @Param("location") String location,
            Pageable pageable
    );
}
