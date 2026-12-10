package com.intellihire.repository;

import com.intellihire.entity.Recruiter;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link Recruiter} persistence and ownership lookups.
 */
public interface RecruiterRepository extends JpaRepository<Recruiter, Long> {

    @Override
    @EntityGraph(attributePaths = {"user"})
    Optional<Recruiter> findById(Long id);

    @EntityGraph(attributePaths = {"user"})
    Optional<Recruiter> findByUserId(Long userId);

    @EntityGraph(attributePaths = {"user"})
    Optional<Recruiter> findByUserEmailIgnoreCase(String email);

    boolean existsByUserId(Long userId);

    @EntityGraph(attributePaths = {"user"})
    @Query("""
            SELECT r FROM Recruiter r
            JOIN r.user u
            WHERE (:keyword IS NULL
                    OR LOWER(r.companyName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(r.industry, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(r.companyLocation, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:industry IS NULL OR LOWER(COALESCE(r.industry, '')) LIKE LOWER(CONCAT('%', :industry, '%')))
              AND (:location IS NULL OR LOWER(COALESCE(r.companyLocation, '')) LIKE LOWER(CONCAT('%', :location, '%')))
            """)
    Page<Recruiter> searchRecruiters(
            @Param("keyword") String keyword,
            @Param("industry") String industry,
            @Param("location") String location,
            Pageable pageable
    );
}
