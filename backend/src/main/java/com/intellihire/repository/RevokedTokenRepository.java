package com.intellihire.repository;

import com.intellihire.entity.RevokedToken;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for tracking logged-out JWT digests.
 */
public interface RevokedTokenRepository extends JpaRepository<RevokedToken, Long> {

    boolean existsByTokenHash(String tokenHash);
}
