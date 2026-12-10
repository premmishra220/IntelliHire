package com.intellihire.service;

import com.intellihire.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

/**
 * Service responsible for generating, parsing, validating, and hashing JWT tokens.
 */
@Service
public class JwtService {

    private static final int MIN_SECRET_BYTES = 32;

    private final String jwtSecret;
    private final long jwtExpirationMs;

    /**
     * Constructs a {@code JwtService} from externalized environment configuration.
     *
     * @param jwtSecret       configured JWT secret (Base64 or raw string >= 32 bytes)
     * @param jwtExpirationMs token lifetime in milliseconds
     */
    public JwtService(
            @Value("${intellihire.security.jwt.secret:}") String jwtSecret,
            @Value("${intellihire.security.jwt.expiration-ms:86400000}") long jwtExpirationMs
    ) {
        this.jwtSecret = jwtSecret;
        this.jwtExpirationMs = jwtExpirationMs;
    }

    /**
     * Generates a signed HS256 JWT access token for the given user.
     *
     * @param user authenticated {@link User}
     * @return compact JWT string
     */
    public String generateToken(User user) {
        if (user == null || user.getEmail() == null || user.getRole() == null) {
            throw new IllegalArgumentException("User email and role are required to generate JWT");
        }
        Date issuedAt = new Date();
        Date expiresAt = new Date(issuedAt.getTime() + jwtExpirationMs);
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.getEmail())
                .claim("userId", user.getId())
                .claim("role", user.getRole().name())
                .issuedAt(issuedAt)
                .expiration(expiresAt)
                .signWith(getSigningKey())
                .compact();
    }

    /**
     * Extracts the subject (normalized email) from a verified JWT.
     */
    public String extractEmail(String token) {
        return extractAllClaims(token).getSubject();
    }

    /**
     * Extracts the expiration timestamp of a verified JWT as {@link LocalDateTime}.
     */
    public LocalDateTime extractExpiration(String token) {
        Date expiration = extractAllClaims(token).getExpiration();
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(expiration.getTime()), ZoneId.systemDefault());
    }

    /**
     * Validates that the token belongs to the given user and has not expired.
     */
    public boolean isTokenValid(String token, UserDetails userDetails) {
        if (token == null || token.isBlank() || userDetails == null) {
            return false;
        }
        String subject = extractEmail(token);
        return subject != null
                && subject.equalsIgnoreCase(userDetails.getUsername())
                && !isTokenExpired(token);
    }

    public long getJwtExpirationMs() {
        return jwtExpirationMs;
    }

    /**
     * Computes a SHA-256 hexadecimal digest of a raw token string for secure storage.
     */
    public String hashToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("Token must not be blank");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private boolean isTokenExpired(String token) {
        return extractAllClaims(token).getExpiration().before(new Date());
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey getSigningKey() {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException(
                    "JWT secret is not configured. Set the JWT_SECRET environment variable (minimum 32 bytes)."
            );
        }

        byte[] keyBytes;
        try {
            byte[] decoded = Decoders.BASE64.decode(jwtSecret.trim());
            keyBytes = decoded.length >= MIN_SECRET_BYTES
                    ? decoded
                    : jwtSecret.trim().getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException ex) {
            keyBytes = jwtSecret.trim().getBytes(StandardCharsets.UTF_8);
        }

        if (keyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "JWT secret is too short. Configure JWT_SECRET with at least 32 bytes (256 bits)."
            );
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
