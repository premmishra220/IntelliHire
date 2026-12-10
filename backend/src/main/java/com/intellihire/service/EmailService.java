package com.intellihire.service;

import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.Role;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

/**
 * Reusable SMTP email notification service for IntelliHire lifecycle events.
 * Safely skips sending when SMTP credentials are absent locally and absorbs mail delivery
 * exceptions so primary database transactions are never rolled back.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;
    private final EmailTemplateService templateService;
    private final boolean mailEnabled;
    private final String mailHost;
    private final String mailUsername;
    private final String mailPassword;
    private final String fromAddress;
    private final String appBaseUrl;

    @Autowired
    public EmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            EmailTemplateService templateService,
            @Value("${intellihire.mail.enabled:true}") boolean mailEnabled,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${spring.mail.username:}") String mailUsername,
            @Value("${spring.mail.password:}") String mailPassword,
            @Value("${intellihire.mail.from:no-reply@intellihire.local}") String fromAddress,
            @Value("${intellihire.mail.app-base-url:http://localhost:5173}") String appBaseUrl
    ) {
        this(
                mailSenderProvider.getIfAvailable(),
                templateService,
                mailEnabled,
                mailHost,
                mailUsername,
                mailPassword,
                fromAddress,
                appBaseUrl
        );
    }

    public EmailService(
            JavaMailSender mailSender,
            EmailTemplateService templateService,
            boolean mailEnabled,
            String mailHost,
            String mailUsername,
            String mailPassword,
            String fromAddress,
            String appBaseUrl
    ) {
        this.mailSender = mailSender;
        this.templateService = templateService;
        this.mailEnabled = mailEnabled;
        this.mailHost = mailHost;
        this.mailUsername = mailUsername;
        this.mailPassword = mailPassword;
        this.fromAddress = hasText(fromAddress) ? fromAddress.trim() : "no-reply@intellihire.local";
        this.appBaseUrl = hasText(appBaseUrl) ? appBaseUrl.trim() : "http://localhost:5173";
    }

    /**
     * Returns {@code true} when email delivery is enabled and SMTP host/credentials are configured.
     */
    public boolean isSmtpConfigured() {
        return mailEnabled
                && mailSender != null
                && hasText(mailHost)
                && hasText(mailUsername)
                && hasText(mailPassword);
    }

    /**
     * Sends a welcome email after successful user registration.
     */
    public boolean sendRegistrationConfirmation(String email, String fullName, Role role) {
        String subject = "Welcome to IntelliHire – Account Confirmed";
        String body = templateService.renderRegistrationConfirmation(fullName, email, role, appBaseUrl);
        return sendHtmlEmail("REGISTRATION_CONFIRMATION", email, subject, body);
    }

    /**
     * Sends an application confirmation receipt to the candidate.
     */
    public boolean sendJobApplicationConfirmation(
            String candidateEmail,
            String candidateName,
            Long applicationId,
            String jobTitle,
            String companyName,
            String resumeName,
            ApplicationStatus status
    ) {
        String subject = "Application Received: " + safeSubjectTitle(jobTitle) + " at " + safeCompany(companyName);
        String body = templateService.renderApplicationConfirmation(
                candidateName, applicationId, jobTitle, companyName, resumeName, status, appBaseUrl
        );
        return sendHtmlEmail("APPLICATION_CONFIRMATION", candidateEmail, subject, body);
    }

    /**
     * Notifies the job's owning recruiter when a candidate submits a new application.
     */
    public boolean sendNewApplicationRecruiterNotification(
            String recruiterEmail,
            String recruiterName,
            Long applicationId,
            String jobTitle,
            String companyName,
            String candidateName,
            String candidateEmail,
            String resumeName
    ) {
        String subject = "New Application for " + safeSubjectTitle(jobTitle) + " – " + safeText(candidateName, "Candidate");
        String body = templateService.renderRecruiterNewApplication(
                recruiterName, applicationId, jobTitle, companyName, candidateName, candidateEmail, resumeName, appBaseUrl
        );
        return sendHtmlEmail("RECRUITER_NEW_APPLICATION", recruiterEmail, subject, body);
    }

    /**
     * Notifies the candidate when their application status transitions to a new stage.
     */
    public boolean sendApplicationStatusUpdate(
            String candidateEmail,
            String candidateName,
            Long applicationId,
            String jobTitle,
            String companyName,
            ApplicationStatus previousStatus,
            ApplicationStatus newStatus
    ) {
        String statusLabel = newStatus != null ? newStatus.name() : "UPDATED";
        String subject = "Application Update (" + statusLabel + "): " + safeSubjectTitle(jobTitle);
        String body = templateService.renderApplicationStatusUpdate(
                candidateName, applicationId, jobTitle, companyName, previousStatus, newStatus, appBaseUrl
        );
        return sendHtmlEmail("APPLICATION_STATUS_UPDATE", candidateEmail, subject, body);
    }

    /**
     * Sends a password reset email containing the expiring single-use reset token.
     */
    public boolean sendPasswordResetEmail(String email, String rawToken, LocalDateTime expiresAt) {
        if (!hasText(rawToken)) {
            log.warn("Skipped [PASSWORD_RESET] email for '{}': reset token was missing.", email);
            return false;
        }
        String subject = "IntelliHire – Password Reset Instructions";
        String body = templateService.renderPasswordReset(email, rawToken, expiresAt, appBaseUrl);
        return sendHtmlEmail("PASSWORD_RESET", email, subject, body);
    }

    /**
     * Sends a 6-digit email verification OTP without ever logging the plaintext OTP.
     */
    public boolean sendEmailVerificationOtp(
            String email,
            String fullName,
            String rawOtp,
            LocalDateTime expiresAt,
            long expirationMinutes
    ) {
        if (!hasText(rawOtp)) {
            log.warn("Skipped [EMAIL_OTP_VERIFICATION] email for '{}': OTP value was missing.", email);
            return false;
        }
        String subject = "IntelliHire – Verify Your Email Address";
        String body = templateService.renderEmailVerificationOtp(
                fullName, email, rawOtp, expiresAt, expirationMinutes
        );
        return sendHtmlEmail("EMAIL_OTP_VERIFICATION", email, subject, body);
    }

    /**
     * Sends an HTML email via {@link JavaMailSender}, swallowing delivery failures so callers
     * never roll back committed application state.
     *
     * @return {@code true} if the message was handed to SMTP successfully, {@code false} if skipped or failed
     */
    public boolean sendHtmlEmail(String eventType, String recipientEmail, String subject, String htmlBody) {
        if (!hasText(recipientEmail) || !hasText(subject) || !hasText(htmlBody)) {
            log.warn("Skipped [{}] email notification due to missing recipient, subject, or body.", eventType);
            return false;
        }

        if (!isSmtpConfigured()) {
            log.info(
                    "Email notification [{}] skipped for '{}': SMTP credentials are not configured locally (set MAIL_USERNAME and MAIL_PASSWORD).",
                    eventType,
                    recipientEmail.trim()
            );
            return false;
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, StandardCharsets.UTF_8.name());
            helper.setFrom(fromAddress);
            helper.setTo(recipientEmail.trim());
            helper.setSubject(subject);
            helper.setText(htmlBody, true);

            mailSender.send(mimeMessage);
            log.info("Sent [{}] email notification to '{}'.", eventType, recipientEmail.trim());
            return true;
        } catch (Exception ex) {
            log.warn(
                    "Failed to send [{}] email notification to '{}': {}",
                    eventType,
                    recipientEmail.trim(),
                    ex.getMessage()
            );
            return false;
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private String safeSubjectTitle(String jobTitle) {
        return safeText(jobTitle, "Open Role");
    }

    private String safeCompany(String companyName) {
        return safeText(companyName, "IntelliHire");
    }

    private String safeText(String value, String fallback) {
        return hasText(value) ? value.trim() : fallback;
    }
}
