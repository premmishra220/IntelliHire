package com.intellihire.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.intellihire.entity.ApplicationStatus;
import com.intellihire.entity.Role;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.LocalDateTime;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

class EmailServiceTest {

    private JavaMailSender mailSender;
    private EmailTemplateService templateService;
    private EmailService configuredEmailService;

    @BeforeEach
    void setUp() {
        mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        templateService = new EmailTemplateService();
        configuredEmailService = new EmailService(
                mailSender,
                templateService,
                true,
                "smtp.gmail.com",
                "noreply@intellihire.example",
                "app-password-placeholder",
                "no-reply@intellihire.local",
                "http://localhost:5173"
        );
    }

    @Test
    void sendAllNotificationEvents_buildsBrandedHtmlAndDispatchesViaJavaMailSender() throws Exception {
        assertThat(configuredEmailService.isSmtpConfigured()).isTrue();

        assertThat(configuredEmailService.sendRegistrationConfirmation(
                "prem@example.com", "Prem <script>Mishra", Role.CANDIDATE
        )).isTrue();

        assertThat(configuredEmailService.sendJobApplicationConfirmation(
                "prem@example.com", "Prem Mishra", 10L, "Java Backend Engineer", "Acme Hiring",
                "cv.pdf", ApplicationStatus.APPLIED
        )).isTrue();

        assertThat(configuredEmailService.sendNewApplicationRecruiterNotification(
                "recruiter@acme.com", "Alice HR", 10L, "Java Backend Engineer", "Acme Hiring",
                "Prem Mishra", "prem@example.com", "cv.pdf"
        )).isTrue();

        assertThat(configuredEmailService.sendApplicationStatusUpdate(
                "prem@example.com", "Prem Mishra", 10L, "Java Backend Engineer", "Acme Hiring",
                ApplicationStatus.APPLIED, ApplicationStatus.SHORTLISTED
        )).isTrue();

        assertThat(configuredEmailService.sendPasswordResetEmail(
                "prem@example.com", "raw-token-value", LocalDateTime.of(2026, 12, 11, 2, 0)
        )).isTrue();

        assertThat(configuredEmailService.sendEmailVerificationOtp(
                "prem@example.com", "Prem Mishra", "482910", LocalDateTime.of(2026, 12, 11, 2, 5), 5L
        )).isTrue();

        SmtpEmailOtpNotifier otpNotifier = new SmtpEmailOtpNotifier(configuredEmailService);
        otpNotifier.sendOtp("prem@example.com", "Prem Mishra", "482910", LocalDateTime.of(2026, 12, 11, 2, 5), 5L);

        verify(mailSender, org.mockito.Mockito.times(7)).send(any(MimeMessage.class));

        String otpHtml = templateService.renderEmailVerificationOtp(
                "Prem <img src=x>", "prem@example.com", "482910", LocalDateTime.of(2026, 12, 11, 2, 5), 5L
        );
        assertThat(otpHtml).contains("482910").contains("5 minutes").contains("&lt;img src=x&gt;");

        String escapedHtml = templateService.renderRegistrationConfirmation(
                "Prem <script>Mishra", "prem@example.com", Role.CANDIDATE, "http://localhost:5173"
        );
        assertThat(escapedHtml).contains("IntelliHire");
        assertThat(escapedHtml).contains("&lt;script&gt;Mishra");
        assertThat(escapedHtml).doesNotContain("<script>Mishra");
    }

    @Test
    void sendEmail_skipsGracefullyWhenSmtpCredentialsMissingLocally() {
        EmailService unconfigured = new EmailService(
                mailSender,
                templateService,
                true,
                "smtp.gmail.com",
                "",
                "",
                "no-reply@intellihire.local",
                "http://localhost:5173"
        );

        assertThat(unconfigured.isSmtpConfigured()).isFalse();
        assertThat(unconfigured.sendRegistrationConfirmation("prem@example.com", "Prem Mishra", Role.CANDIDATE))
                .isFalse();
        assertThat(unconfigured.sendPasswordResetEmail("prem@example.com", "token-123", LocalDateTime.now().plusMinutes(15)))
                .isFalse();

        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void sendEmail_absorbsMailFailuresWithoutThrowingExceptions() {
        doThrow(new MailSendException("SMTP timeout")).when(mailSender).send(any(MimeMessage.class));

        boolean result = configuredEmailService.sendApplicationStatusUpdate(
                "prem@example.com", "Prem Mishra", 10L, "Java Dev", "Acme",
                ApplicationStatus.SHORTLISTED, ApplicationStatus.INTERVIEW
        );

        assertThat(result).isFalse();
    }

    @Test
    void emailPasswordResetNotifier_delegatesToEmailService() {
        EmailService mockEmailService = mock(EmailService.class);
        EmailPasswordResetNotifier notifier = new EmailPasswordResetNotifier(mockEmailService);
        LocalDateTime expiry = LocalDateTime.of(2026, 12, 11, 3, 0);

        notifier.sendResetToken("prem@example.com", "single-use-token", expiry);

        verify(mockEmailService).sendPasswordResetEmail("prem@example.com", "single-use-token", expiry);
    }
}
