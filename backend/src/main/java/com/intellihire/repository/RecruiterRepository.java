package com.intellihire.repository;

import com.intellihire.entity.Recruiter;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
