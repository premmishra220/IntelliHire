package com.intellihire.repository;

import com.intellihire.entity.EmailOtpToken;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link EmailOtpToken} persistence and rate-limit checks.
 */
public interface EmailOtpTokenRepository extends JpaRepository<EmailOtpToken, Long> {

    Optional<EmailOtpToken> findTopByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    List<EmailOtpToken> findByUserIdAndUsedFalse(Long userId);

    long countByUserIdAndCreatedAtAfter(Long userId, LocalDateTime since);

    void deleteByUserId(Long userId);
}
