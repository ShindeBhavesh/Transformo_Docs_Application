package com.docconvert.dto;

import jakarta.validation.constraints.*;
import lombok.*;
import java.util.List;

public class AuthDTOs {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SignupRequest {
        @NotBlank(message = "Username is required")
        @Size(min = 3, max = 50, message = "Username must be between 3 and 50 characters")
        @Pattern(regexp = "^[a-zA-Z0-9_]+$", message = "Username can only contain letters, numbers, and underscores")
        private String username;

        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email format")
        private String email;

        @NotBlank(message = "Password is required")
        @Size(min = 8, message = "Password must be at least 8 characters")
        @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).*$",
                message = "Password must contain at least one uppercase letter, one lowercase letter, and one number")
        private String password;

        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 100, message = "Full name must be between 2 and 100 characters")
        private String fullName;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LoginRequest {
        @NotBlank(message = "Username is required")
        private String username;

        @NotBlank(message = "Password is required")
        private String password;

        private String twoFactorCode;
        private Boolean rememberMe = false;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AuthResponse {
        private String token;
        private String refreshToken;
        private String tokenType;
        private Long expiresIn;
        private String username;
        private String email;
        private String fullName;
        private Long userId;
        private String role;
        private Boolean twoFactorRequired;
        private Boolean twoFactorEnabled;
        private String message;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class UserDTO {
        private Long id;
        private String username;
        private String email;
        private String fullName;
        private String avatarUrl;
        private String phoneNumber;
        private String timezone;
        private String locale;
        private String theme;
        private String role;
        private Boolean twoFactorEnabled;
        private Boolean emailVerified;
        private Long storageUsed;
        private Long storageLimit;
        private String formattedStorageUsed;
        private String formattedStorageLimit;
        private String createdAt;
        private String lastLogin;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateProfileRequest {
        @Size(min = 2, max = 100)
        private String fullName;
        private String phoneNumber;
        private String timezone;
        private String locale;
        private String theme;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChangePasswordRequest {
        @NotBlank(message = "Current password is required")
        private String currentPassword;

        @NotBlank(message = "New password is required")
        @Size(min = 8, message = "Password must be at least 8 characters")
        private String newPassword;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ForgotPasswordRequest {
        @NotBlank(message = "Email is required")
        @Email(message = "Invalid email format")
        private String email;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ResetPasswordRequest {
        @NotBlank
        private String token;

        @NotBlank
        @Size(min = 8)
        private String newPassword;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RefreshTokenRequest {
        @NotBlank
        private String refreshToken;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TwoFactorSetupResponse {
        private String secret;
        private String qrCodeUrl;
        private String qrCodeImage;
        private List<String> backupCodes;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TwoFactorVerifyRequest {
        @NotBlank
        private String code;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SessionDTO {
        private Long id;
        private String deviceName;
        private String deviceType;
        private String browser;
        private String os;
        private String ipAddress;
        private String location;
        private Boolean isCurrent;
        private String lastActivityAt;
        private String createdAt;
    }
}