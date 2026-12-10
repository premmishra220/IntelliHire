package com.intellihire.repository;

import com.intellihire.entity.Candidate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for performing CRUD and search operations on {@link Candidate} entities.
 */
public interface CandidateRepository extends JpaRepository<Candidate, Long> {

    /**
     * Finds a candidate by email address, ignoring case.
     *
     * @param email candidate email to match
     * @return an {@link Optional} containing the matching candidate
     */
    Optional<Candidate> findByEmailIgnoreCase(String email);

    /**
     * Finds a candidate profile linked to the given user ID.
     */
    Optional<Candidate> findByUserId(Long userId);

    /**
     * Finds a candidate profile linked to the authenticated user's email.
     */
    Optional<Candidate> findByUserEmailIgnoreCase(String email);

    /**
     * Checks whether a candidate profile is already linked to the given user ID.
     */
    boolean existsByUserId(Long userId);

    /**
     * Checks whether any candidate exists with the given email, ignoring case.
     *
     * @param email candidate email to check
     * @return {@code true} if a candidate exists with that email
     */
    boolean existsByEmailIgnoreCase(String email);

    /**
     * Checks whether another candidate (different ID) already uses the given email, ignoring case.
     *
     * @param email candidate email to check
     * @param id    candidate ID to exclude from the check
     * @return {@code true} if another candidate owns the email
     */
    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    /**
     * Searches candidates whose full name contains the given keyword, ignoring case.
     *
     * @param keyword partial or full candidate name keyword
     * @return list of matching {@link Candidate} entities
     */
    List<Candidate> findByFullNameContainingIgnoreCase(String keyword);

    /**
     * Searches candidates whose linked resumes contain the given skill keyword inside {@code extractedText}.
     *
     * @param skill skill keyword to match case-insensitively
     * @return list of distinct matching {@link Candidate} entities
     */
    @Query("""
            SELECT DISTINCT c
            FROM Candidate c
            JOIN c.resumes r
            WHERE r.extractedText IS NOT NULL
              AND LOWER(r.extractedText) LIKE LOWER(CONCAT('%', :skill, '%'))
            """)
    List<Candidate> searchBySkillInResumes(@Param("skill") String skill);

    /**
     * Searches candidates paginated with optional keyword, location, and resume-skill filters for admin management.
     */
    @Query("""
            SELECT DISTINCT c
            FROM Candidate c
            LEFT JOIN c.resumes r
            WHERE (:keyword IS NULL
                    OR LOWER(c.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(c.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(c.currentDesignation, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
              AND (:location IS NULL OR LOWER(COALESCE(c.location, '')) LIKE LOWER(CONCAT('%', :location, '%')))
              AND (:skill IS NULL OR (r.extractedText IS NOT NULL AND LOWER(r.extractedText) LIKE LOWER(CONCAT('%', :skill, '%'))))
            """)
    Page<Candidate> searchAdminCandidates(
            @Param("keyword") String keyword,
            @Param("location") String location,
            @Param("skill") String skill,
            Pageable pageable
    );
}
