package com.intellihire.repository;

import com.intellihire.entity.Resume;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for performing CRUD and lookup operations on {@link Resume} entities.
 */
public interface ResumeRepository extends JpaRepository<Resume, Long> {

    /**
     * Finds a resume matching the candidate's email address.
     *
     * @param email the candidate email to search for
     * @return an {@link Optional} containing the matching resume, or empty if none is found
     */
    Optional<Resume> findByEmail(String email);
}
