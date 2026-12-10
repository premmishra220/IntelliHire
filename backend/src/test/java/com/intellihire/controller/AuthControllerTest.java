package com.intellihire.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.intellihire.dto.AuthResponseDTO;
import com.intellihire.dto.ForgotPasswordRequestDTO;
import com.intellihire.dto.LoginRequestDTO;
import com.intellihire.dto.MessageResponseDTO;
import com.intellihire.dto.RegisterRequestDTO;
import com.intellihire.dto.ResendOtpRequestDTO;
import com.intellihire.dto.ResetPasswordRequestDTO;
import com.intellihire.dto.UserResponseDTO;
import com.intellihire.dto.VerifyEmailRequestDTO;
import com.intellihire.entity.Role;
import com.intellihire.exception.GlobalExceptionHandler;
import com.intellihire.exception.TooManyRequestsException;
import com.intellihire.service.AuthService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class AuthControllerTest {

    private AuthService authService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        AuthController controller = new AuthController(authService);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void register_returns201AndNeverExposesPassword() throws Exception {
        UserResponseDTO user = new UserResponseDTO(1L, "Prem Mishra", "prem@example.com", Role.CANDIDATE, true, LocalDateTime.now());
        AuthResponseDTO response = new AuthResponseDTO("jwt-token", "Bearer", 86400000L, user);
        when(authService.register(any(RegisterRequestDTO.class))).thenReturn(response);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Prem Mishra",
                                  "email": "prem@example.com",
                                  "password": "StrongPassword123!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("jwt-token"))
                .andExpect(jsonPath("$.user.email").value("prem@example.com"))
                .andExpect(jsonPath("$.user.password").doesNotExist());
    }

    @Test
    void register_returns400OnInvalidPayload() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "",
                                  "email": "bad-email",
                                  "password": "123"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void login_returns200Or401OnBadCredentials() throws Exception {
        UserResponseDTO user = new UserResponseDTO(1L, "Prem Mishra", "prem@example.com", Role.RECRUITER, true, LocalDateTime.now());
        when(authService.login(any(LoginRequestDTO.class)))
                .thenReturn(new AuthResponseDTO("jwt-token", "Bearer", 86400000L, user));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "prem@example.com",
                                  "password": "StrongPassword123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("jwt-token"))
                .andExpect(jsonPath("$.user.role").value("RECRUITER"));

        when(authService.login(any(LoginRequestDTO.class)))
                .thenThrow(new BadCredentialsException("Invalid credentials"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "prem@example.com",
                                  "password": "WrongPassword"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void meLogoutForgotAndReset_workAsExpected() throws Exception {
        UserResponseDTO user = new UserResponseDTO(1L, "Prem Mishra", "prem@example.com", Role.CANDIDATE, true, LocalDateTime.now());
        when(authService.getCurrentUser("prem@example.com")).thenReturn(user);
        when(authService.logout("Bearer jwt-token")).thenReturn(new MessageResponseDTO("Logged out successfully"));
        when(authService.forgotPassword(any(ForgotPasswordRequestDTO.class)))
                .thenReturn(new MessageResponseDTO("If an account exists for that email, password reset instructions have been processed."));
        when(authService.resetPassword(any(ResetPasswordRequestDTO.class)))
                .thenReturn(new MessageResponseDTO("Password has been reset successfully"));

        mockMvc.perform(get("/api/auth/me")
                        .principal(new UsernamePasswordAuthenticationToken(
                                "prem@example.com",
                                null,
                                List.of(new SimpleGrantedAuthority("ROLE_CANDIDATE"))
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("prem@example.com"))
                .andExpect(jsonPath("$.password").doesNotExist());

        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer jwt-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Logged out successfully"));

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"prem@example.com\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"sample-token\",\"newPassword\":\"NewStrongPass123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Password has been reset successfully"));
    }

    @Test
    void verifyEmailAndResendOtp_handleValidationErrorsAndRateLimits() throws Exception {
        when(authService.verifyEmail(any(VerifyEmailRequestDTO.class)))
                .thenReturn(new MessageResponseDTO("Email verified successfully"));
        when(authService.resendOtp(any(ResendOtpRequestDTO.class)))
                .thenReturn(new MessageResponseDTO("Verification OTP sent to your email address"));

        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"prem@example.com\",\"otp\":\"482910\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Email verified successfully"));

        // Non-6-digit OTP rejected by @Pattern validation
        mockMvc.perform(post("/api/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"prem@example.com\",\"otp\":\"12ab\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/resend-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"prem@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Verification OTP sent to your email address"));

        when(authService.resendOtp(any(ResendOtpRequestDTO.class)))
                .thenThrow(new TooManyRequestsException("Please wait before requesting another verification OTP"));
        mockMvc.perform(post("/api/auth/resend-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"prem@example.com\"}"))
                .andExpect(status().isTooManyRequests());
    }
}
