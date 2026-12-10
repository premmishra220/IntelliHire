package com.intellihire.service;

import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.Role;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

/**
 * Loads and renders responsive IntelliHire HTML email templates with XSS-safe escaping.
 */
@Service
public class EmailTemplateService {

    private static final String TEMPLATE_BASE_PATH = "templates/email/";
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final Map<String, String> templateCache = new ConcurrentHashMap<>();

    public String renderRegistrationConfirmation(String fullName, String email, Role role, String appUrl) {
        String resolvedRole = role != null ? role.name() : Role.CANDIDATE.name();
        return render("welcome-registration.html", Map.of(
                "FULL_NAME", safeText(fullName, "User"),
                "EMAIL", safeText(email, ""),
                "ROLE", resolvedRole,
                "APP_URL", safeUrl(appUrl)
        ));
    }

    public String renderApplicationConfirmation(
            String candidateName,
            Long applicationId,
            String jobTitle,
            String companyName,
            String resumeName,
            ApplicationStatus status,
            String appUrl
    ) {
        return render("application-confirmation.html", Map.of(
                "CANDIDATE_NAME", safeText(candidateName, "Candidate"),
                "APPLICATION_ID", applicationId != null ? String.valueOf(applicationId) : "-",
                "JOB_TITLE", safeText(jobTitle, "Open Position"),
                "COMPANY_NAME", safeText(companyName, "Hiring Company"),
                "RESUME_NAME", safeText(resumeName, "Uploaded Resume"),
                "STATUS", status != null ? status.name() : ApplicationStatus.APPLIED.name(),
                "APP_URL", safeUrl(appUrl)
        ));
    }

    public String renderRecruiterNewApplication(
            String recruiterName,
            Long applicationId,
            String jobTitle,
            String companyName,
            String candidateName,
            String candidateEmail,
            String resumeName,
            String appUrl
    ) {
        return render("recruiter-new-application.html", Map.of(
                "RECRUITER_NAME", safeText(recruiterName, "Recruiter"),
                "APPLICATION_ID", applicationId != null ? String.valueOf(applicationId) : "-",
                "JOB_TITLE", safeText(jobTitle, "Open Position"),
                "COMPANY_NAME", safeText(companyName, "Your Company"),
                "CANDIDATE_NAME", safeText(candidateName, "Applicant"),
                "CANDIDATE_EMAIL", safeText(candidateEmail, ""),
                "RESUME_NAME", safeText(resumeName, "Resume"),
                "APP_URL", safeUrl(appUrl)
        ));
    }

    public String renderApplicationStatusUpdate(
            String candidateName,
            Long applicationId,
            String jobTitle,
            String companyName,
            ApplicationStatus previousStatus,
            ApplicationStatus newStatus,
            String appUrl
    ) {
        return render("application-status-update.html", Map.of(
                "CANDIDATE_NAME", safeText(candidateName, "Candidate"),
                "APPLICATION_ID", applicationId != null ? String.valueOf(applicationId) : "-",
                "JOB_TITLE", safeText(jobTitle, "Open Position"),
                "COMPANY_NAME", safeText(companyName, "Hiring Company"),
                "PREVIOUS_STATUS", previousStatus != null ? previousStatus.name() : "APPLIED",
                "NEW_STATUS", newStatus != null ? newStatus.name() : "UPDATED",
                "STATUS_MESSAGE", buildStatusGuidance(newStatus),
                "APP_URL", safeUrl(appUrl)
        ));
    }

    public String renderPasswordReset(String email, String rawToken, LocalDateTime expiresAt, String appUrl) {
        String baseUrl = safeUrl(appUrl);
        String resetUrl = baseUrl.endsWith("/")
                ? baseUrl + "reset-password"
                : baseUrl + "/reset-password";
        String expiryText = expiresAt != null ? DATE_TIME_FORMATTER.format(expiresAt) : "Soon";

        return render("password-reset.html", Map.of(
                "EMAIL", safeText(email, ""),
                "RESET_TOKEN", safeText(rawToken, ""),
                "EXPIRES_AT", expiryText,
                "RESET_URL", resetUrl
        ));
    }

    public String renderEmailVerificationOtp(
            String fullName,
            String email,
            String rawOtp,
            LocalDateTime expiresAt,
            long expirationMinutes
    ) {
        String expiryText = expiresAt != null ? DATE_TIME_FORMATTER.format(expiresAt) : "Soon";
        return render("email-verification-otp.html", Map.of(
                "FULL_NAME", safeText(fullName, "User"),
                "EMAIL", safeText(email, ""),
                "OTP_CODE", safeText(rawOtp, ""),
                "EXPIRATION_MINUTES", String.valueOf(expirationMinutes),
                "EXPIRES_AT", expiryText
        ));
    }

    private String render(String templateFileName, Map<String, String> placeholders) {
        String template = loadTemplate(templateFileName);
        String rendered = template;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            rendered = rendered.replace("{{" + entry.getKey() + "}}", HtmlUtils.htmlEscape(entry.getValue()));
        }
        return rendered;
    }

    private String loadTemplate(String templateFileName) {
        return templateCache.computeIfAbsent(templateFileName, fileName -> {
            ClassPathResource resource = new ClassPathResource(TEMPLATE_BASE_PATH + fileName);
            try (InputStream inputStream = resource.getInputStream()) {
                return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to load email template: " + fileName, ex);
            }
        });
    }

    private String safeText(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim();
    }

    private String safeUrl(String url) {
        if (url == null || url.isBlank()) {
            return "http://localhost:5173";
        }
        String trimmed = url.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        return "http://localhost:5173";
    }

    private String buildStatusGuidance(ApplicationStatus newStatus) {
        if (newStatus == null) {
            return "Log in to your Candidate Dashboard to inspect your latest application progress.";
        }
        return switch (newStatus) {
            case SHORTLISTED -> "Congratulations! The hiring team has shortlisted your application for review.";
            case INTERVIEW -> "Great news! Your application has moved forward to the interview stage.";
            case SELECTED -> "Congratulations! You have been selected for this role.";
            case REJECTED -> "Thank you for applying. Unfortunately, the hiring team is moving forward with other candidates.";
            case APPLIED -> "Your application has been recorded and is awaiting recruiter review.";
        };
    }
}
