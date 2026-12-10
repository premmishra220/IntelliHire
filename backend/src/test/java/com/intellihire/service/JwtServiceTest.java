package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.intellihire.entity.Role;
import com.intellihire.entity.User;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

class JwtServiceTest {

    private String runtimeSecret;
    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        byte[] keyBytes = new byte[32];
        new SecureRandom().nextBytes(keyBytes);
        runtimeSecret = Base64.getEncoder().encodeToString(keyBytes);
        jwtService = new JwtService(runtimeSecret, 60_000L);
    }

    @Test
    void generateAndValidateToken_succeedsForMatchingUser() {
        User user = new User("Prem Mishra", "prem@example.com", "hashed", Role.RECRUITER);
        user.setId(1L);

        String token = jwtService.generateToken(user);
        UserDetails userDetails = org.springframework.security.core.userdetails.User.builder()
                .username("prem@example.com")
                .password("hashed")
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_RECRUITER")))
                .build();

        assertThat(jwtService.extractEmail(token)).isEqualTo("prem@example.com");
        assertThat(jwtService.extractExpiration(token)).isNotNull();
        assertThat(jwtService.isTokenValid(token, userDetails)).isTrue();
    }

    @Test
    void expiredToken_throwsExpiredJwtException() {
        JwtService expiredJwtService = new JwtService(runtimeSecret, -1_000L);
        User user = new User("Prem Mishra", "prem@example.com", "hashed", Role.CANDIDATE);
        user.setId(2L);

        String expiredToken = expiredJwtService.generateToken(user);

        assertThatThrownBy(() -> jwtService.extractEmail(expiredToken))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void tamperedToken_throwsJwtException() {
        User user = new User("Prem Mishra", "prem@example.com", "hashed", Role.CANDIDATE);
        String token = jwtService.generateToken(user);
        String tampered = token.substring(0, token.length() - 4) + "xxxx";

        assertThatThrownBy(() -> jwtService.extractEmail(tampered))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void missingOrShortSecret_throwsIllegalStateException() {
        User user = new User("Prem Mishra", "prem@example.com", "hashed", Role.CANDIDATE);
        JwtService missingSecretService = new JwtService("", 60_000L);
        JwtService shortSecretService = new JwtService("too-short-secret", 60_000L);

        assertThatThrownBy(() -> missingSecretService.generateToken(user))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
        assertThatThrownBy(() -> shortSecretService.generateToken(user))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }
}
