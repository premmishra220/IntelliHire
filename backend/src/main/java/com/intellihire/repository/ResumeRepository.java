package com.intellihire.repository;

import com.intellihire.entity.Resume;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    /**
     * Finds all resumes linked to the specified candidate ID.
     *
     * @param candidateId ID of the owning candidate
     * @return list of linked {@link Resume} entities
     */
    List<Resume> findByCandidateId(Long candidateId);

    /**
     * Finds all resumes linked to the specified candidate ordered by upload timestamp descending.
     */
    List<Resume> findByCandidateIdOrderByUploadedAtDesc(Long candidateId);

    /**
     * Finds paginated resumes linked to the specified candidate ID.
     */
    Page<Resume> findByCandidateId(Long candidateId, Pageable pageable);

    List<Resume> findByCandidateIdIn(Collection<Long> candidateIds);
}
