package com.docconvert.service;

import com.docconvert.dto.AuthDTOs.*;
import com.docconvert.entity.User;
import com.docconvert.entity.UserActivityLog;
import com.docconvert.entity.UserSession;
import com.docconvert.repository.UserActivityLogRepository;
import com.docconvert.repository.UserRepository;
import com.docconvert.repository.UserSessionRepository;
import dev.samstevens.totp.code.*;
import dev.samstevens.totp.exceptions.QrGenerationException;
import dev.samstevens.totp.qr.QrData;
import dev.samstevens.totp.qr.QrGenerator;
import dev.samstevens.totp.qr.ZxingPngQrGenerator;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import dev.samstevens.totp.secret.SecretGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import dev.samstevens.totp.time.TimeProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

import static dev.samstevens.totp.util.Utils.getDataUriForImage;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final UserActivityLogRepository activityLogRepository;
    private final UserSessionRepository sessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final EmailService emailService;

    @Value("${jwt.expiration:86400000}")
    private long jwtExpiration;

    @Value("${jwt.refresh-expiration:604800000}")
    private long refreshExpiration;

    @Value("${app.2fa.issuer:DocConvert}")
    private String twoFactorIssuer;

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int LOCK_DURATION_MINUTES = 30;

    @Transactional
    public AuthResponse signup(SignupRequest request, String ipAddress, String userAgent) {
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new RuntimeException("Username already exists");
        }

        if (userRepository.existsByEmail(request.getEmail())) {
            throw new RuntimeException("Email already exists");
        }

        String verificationToken = UUID.randomUUID().toString();

        User user = User.builder()
                .username(request.getUsername())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName())
                .isActive(true)
                .emailVerified(false)
                .emailVerificationToken(verificationToken)
                .role(User.UserRole.USER)
                .storageLimit(10737418240L) // 10 GB
                .build();

        user = userRepository.save(user);

        logActivity(user, "SIGNUP", "User registered successfully", ipAddress, userAgent);

        // Send verification email
        try {
            emailService.sendVerificationEmail(user.getEmail(), user.getFullName(), verificationToken);
        } catch (Exception e) {
            log.error("Failed to send verification email", e);
        }

        String token = jwtTokenProvider.generateToken(user.getUsername());
        String refreshToken = jwtTokenProvider.generateRefreshToken(user.getUsername());

        createSession(user, token, refreshToken, ipAddress, userAgent);

        return AuthResponse.builder()
                .token(token)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(jwtExpiration)
                .username(user.getUsername())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .userId(user.getId())
                .role(user.getRole().name())
                .twoFactorEnabled(user.getTwoFactorEnabled())
                .message("Registration successful. Please verify your email.")
                .build();
    }

    @Transactional
    public AuthResponse login(LoginRequest request, String ipAddress, String userAgent) {
        User user = userRepository.findByUsername(request.getUsername())
                .or(() -> userRepository.findByEmail(request.getUsername()))
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));

        // Check if account is locked
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(LocalDateTime.now())) {
            throw new LockedException("Account is locked until " + user.getLockedUntil());
        }

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(user.getUsername(), request.getPassword())
            );

            // Reset failed attempts on successful login
            if (user.getFailedLoginAttempts() > 0) {
                userRepository.resetFailedLoginAttempts(user.getId());
            }

            // Check 2FA
            if (user.getTwoFactorEnabled()) {
                if (request.getTwoFactorCode() == null || request.getTwoFactorCode().isEmpty()) {
                    return AuthResponse.builder()
                            .twoFactorRequired(true)
                            .message("Two-factor authentication code required")
                            .build();
                }

                if (!verifyTwoFactorCode(user.getTwoFactorSecret(), request.getTwoFactorCode())) {
                    throw new BadCredentialsException("Invalid two-factor authentication code");
                }
            }

            // Update last login
            userRepository.updateLastLogin(user.getId(), LocalDateTime.now(), ipAddress);

            logActivity(user, "LOGIN", "User logged in successfully", ipAddress, userAgent);

            String token = jwtTokenProvider.generateToken(authentication);
            String refreshToken = jwtTokenProvider.generateRefreshToken(user.getUsername());

            createSession(user, token, refreshToken, ipAddress, userAgent);

            return AuthResponse.builder()
                    .token(token)
                    .refreshToken(refreshToken)
                    .tokenType("Bearer")
                    .expiresIn(jwtExpiration)
                    .username(user.getUsername())
                    .email(user.getEmail())
                    .fullName(user.getFullName())
                    .userId(user.getId())
                    .role(user.getRole().name())
                    .twoFactorEnabled(user.getTwoFactorEnabled())
                    .message("Login successful")
                    .build();

        } catch (BadCredentialsException e) {
            handleFailedLogin(user, ipAddress, userAgent);
            throw e;
        }
    }

    private void handleFailedLogin(User user, String ipAddress, String userAgent) {
        userRepository.incrementFailedLoginAttempts(user.getId());
        int attempts = user.getFailedLoginAttempts() + 1;

        if (attempts >= MAX_FAILED_ATTEMPTS) {
            user.setLockedUntil(LocalDateTime.now().plusMinutes(LOCK_DURATION_MINUTES));
            userRepository.save(user);
            logActivity(user, "ACCOUNT_LOCKED", "Account locked due to failed login attempts", ipAddress, userAgent);
        }

        logActivity(user, "FAILED_LOGIN", "Failed login attempt (" + attempts + "/" + MAX_FAILED_ATTEMPTS + ")", ipAddress, userAgent);
    }

    @Transactional
    public AuthResponse refreshToken(String refreshToken) {
        if (!jwtTokenProvider.validateToken(refreshToken)) {
            throw new RuntimeException("Invalid refresh token");
        }

        String username = jwtTokenProvider.getUsernameFromToken(refreshToken);
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found"));

        String newToken = jwtTokenProvider.generateToken(username);
        String newRefreshToken = jwtTokenProvider.generateRefreshToken(username);

        // Update session
        sessionRepository.findByRefreshToken(refreshToken).ifPresent(session -> {
            session.setSessionToken(newToken);
            session.setRefreshToken(newRefreshToken);
            session.setLastActivityAt(LocalDateTime.now());
            sessionRepository.save(session);
        });

        return AuthResponse.builder()
                .token(newToken)
                .refreshToken(newRefreshToken)
                .tokenType("Bearer")
                .expiresIn(jwtExpiration)
                .username(user.getUsername())
                .userId(user.getId())
                .build();
    }

    public UserDTO getCurrentUser(String username) {
        User user = getUserByUsername(username);
        return mapToUserDTO(user);
    }

    @Transactional
    public UserDTO updateProfile(String username, UpdateProfileRequest request) {
        User user = getUserByUsername(username);

        if (request.getFullName() != null) {
            user.setFullName(request.getFullName());
        }
        if (request.getPhoneNumber() != null) {
            user.setPhoneNumber(request.getPhoneNumber());
        }
        if (request.getTimezone() != null) {
            user.setTimezone(request.getTimezone());
        }
        if (request.getLocale() != null) {
            user.setLocale(request.getLocale());
        }
        if (request.getTheme() != null) {
            user.setTheme(request.getTheme());
        }

        user = userRepository.save(user);
        return mapToUserDTO(user);
    }

    @Transactional
    public void changePassword(String username, ChangePasswordRequest request, String ipAddress, String userAgent) {
        User user = getUserByUsername(username);

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new RuntimeException("Current password is incorrect");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        // Invalidate all other sessions
        sessionRepository.revokeOtherSessions(user.getId(), getCurrentSessionId(username), LocalDateTime.now());

        logActivity(user, "PASSWORD_CHANGED", "Password changed successfully", ipAddress, userAgent);

        // Send notification email
        try {
            emailService.sendPasswordChangedEmail(user.getEmail(), user.getFullName());
        } catch (Exception e) {
            log.error("Failed to send password changed email", e);
        }
    }

    @Transactional
    public void requestPasswordReset(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Email not found"));

        String token = UUID.randomUUID().toString();
        user.setPasswordResetToken(token);
        user.setPasswordResetExpires(LocalDateTime.now().plusHours(24));
        userRepository.save(user);

        emailService.sendPasswordResetEmail(user.getEmail(), user.getFullName(), token);
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        User user = userRepository.findByPasswordResetToken(request.getToken())
                .orElseThrow(() -> new RuntimeException("Invalid or expired reset token"));

        if (user.getPasswordResetExpires() == null || user.getPasswordResetExpires().isBefore(LocalDateTime.now())) {
            throw new RuntimeException("Reset token has expired");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setPasswordResetToken(null);
        user.setPasswordResetExpires(null);
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        // Invalidate all sessions
        sessionRepository.revokeAllSessions(user.getId(), LocalDateTime.now());
    }

    @Transactional
    public void verifyEmail(String token) {
        User user = userRepository.findByEmailVerificationToken(token)
                .orElseThrow(() -> new RuntimeException("Invalid verification token"));

        user.setEmailVerified(true);
        user.setEmailVerificationToken(null);
        userRepository.save(user);
    }

    // Two-Factor Authentication
    public TwoFactorSetupResponse setupTwoFactor(String username) {
        User user = getUserByUsername(username);

        if (user.getTwoFactorEnabled()) {
            throw new RuntimeException("Two-factor authentication is already enabled");
        }

        SecretGenerator secretGenerator = new DefaultSecretGenerator();
        String secret = secretGenerator.generate();

        QrData qrData = new QrData.Builder()
                .label(user.getEmail())
                .secret(secret)
                .issuer(twoFactorIssuer)
                .algorithm(HashingAlgorithm.SHA1)
                .digits(6)
                .period(30)
                .build();

        QrGenerator qrGenerator = new ZxingPngQrGenerator();
        String qrCodeImage;
        try {
            byte[] imageData = qrGenerator.generate(qrData);
            qrCodeImage = getDataUriForImage(imageData, qrGenerator.getImageMimeType());
        } catch (QrGenerationException e) {
            throw new RuntimeException("Failed to generate QR code", e);
        }

        // Generate backup codes
        List<String> backupCodes = generateBackupCodes();

        // Temporarily store secret (user must verify before enabling)
        user.setTwoFactorSecret(secret);
        userRepository.save(user);

        return TwoFactorSetupResponse.builder()
                .secret(secret)
                .qrCodeUrl(qrData.getUri())
                .qrCodeImage(qrCodeImage)
                .backupCodes(backupCodes)
                .build();
    }

    @Transactional
    public void enableTwoFactor(String username, String code) {
        User user = getUserByUsername(username);

        if (user.getTwoFactorSecret() == null) {
            throw new RuntimeException("Please setup two-factor authentication first");
        }

        if (!verifyTwoFactorCode(user.getTwoFactorSecret(), code)) {
            throw new RuntimeException("Invalid verification code");
        }

        user.setTwoFactorEnabled(true);
        userRepository.save(user);
    }

    @Transactional
    public void disableTwoFactor(String username, String code) {
        User user = getUserByUsername(username);

        if (!user.getTwoFactorEnabled()) {
            throw new RuntimeException("Two-factor authentication is not enabled");
        }

        if (!verifyTwoFactorCode(user.getTwoFactorSecret(), code)) {
            throw new RuntimeException("Invalid verification code");
        }

        user.setTwoFactorEnabled(false);
        user.setTwoFactorSecret(null);
        userRepository.save(user);
    }

    private boolean verifyTwoFactorCode(String secret, String code) {
        TimeProvider timeProvider = new SystemTimeProvider();
        CodeGenerator codeGenerator = new DefaultCodeGenerator();
        CodeVerifier verifier = new DefaultCodeVerifier(codeGenerator, timeProvider);
        return verifier.isValidCode(secret, code);
    }

    private List<String> generateBackupCodes() {
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            codes.add(UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        }
        return codes;
    }

    // Session Management
    public List<SessionDTO> getSessions(String username) {
        User user = getUserByUsername(username);
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

        return sessionRepository.findByUserIdAndIsActiveTrueOrderByLastActivityAtDesc(user.getId())
                .stream()
                .map(session -> SessionDTO.builder()
                        .id(session.getId())
                        .deviceName(session.getDeviceName())
                        .deviceType(session.getDeviceType())
                        .browser(session.getBrowser())
                        .os(session.getOs())
                        .ipAddress(session.getIpAddress())
                        .location(session.getCity() != null ? session.getCity() + ", " + session.getCountry() : null)
                        .isCurrent(session.getIsCurrent())
                        .lastActivityAt(session.getLastActivityAt().format(formatter))
                        .createdAt(session.getCreatedAt().format(formatter))
                        .build())
                .collect(Collectors.toList());
    }

    @Transactional
    public void revokeSession(String username, Long sessionId) {
        User user = getUserByUsername(username);
        UserSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new RuntimeException("Session not found"));

        if (!session.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        sessionRepository.revokeSession(sessionId, LocalDateTime.now());
    }

    @Transactional
    public void revokeAllOtherSessions(String username) {
        User user = getUserByUsername(username);
        Long currentSessionId = getCurrentSessionId(username);
        sessionRepository.revokeOtherSessions(user.getId(), currentSessionId, LocalDateTime.now());
    }

    private void createSession(User user, String token, String refreshToken, String ipAddress, String userAgent) {
        // Clear current flag from other sessions
        sessionRepository.clearCurrentFlag(user.getId());

        UserAgentInfo info = parseUserAgent(userAgent);

        UserSession session = UserSession.builder()
                .user(user)
                .sessionToken(token)
                .refreshToken(refreshToken)
                .deviceName(info.deviceName)
                .deviceType(info.deviceType)
                .browser(info.browser)
                .browserVersion(info.browserVersion)
                .os(info.os)
                .osVersion(info.osVersion)
                .ipAddress(ipAddress)
                .isCurrent(true)
                .isActive(true)
                .expiresAt(LocalDateTime.now().plusDays(7))
                .build();

        sessionRepository.save(session);
    }

    private Long getCurrentSessionId(String username) {
        User user = getUserByUsername(username);
        return sessionRepository.findCurrentSession(user.getId())
                .map(UserSession::getId)
                .orElse(0L);
    }

    public User getUserByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    public User getUserById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    private void logActivity(User user, String type, String description, String ipAddress, String userAgent) {
        UserActivityLog log = UserActivityLog.builder()
                .user(user)
                .activityType(type)
                .description(description)
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .build();
        activityLogRepository.save(log);
    }

    private UserDTO mapToUserDTO(User user) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        Long storageUsed = user.getStorageUsed() != null ? user.getStorageUsed() : 0L;

        return UserDTO.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .avatarUrl(user.getAvatarUrl())
                .phoneNumber(user.getPhoneNumber())
                .timezone(user.getTimezone())
                .locale(user.getLocale())
                .theme(user.getTheme())
                .role(user.getRole().name())
                .twoFactorEnabled(user.getTwoFactorEnabled())
                .emailVerified(user.getEmailVerified())
                .storageUsed(storageUsed)
                .storageLimit(user.getStorageLimit())
                .formattedStorageUsed(formatFileSize(storageUsed))
                .formattedStorageLimit(formatFileSize(user.getStorageLimit()))
                .createdAt(user.getCreatedAt().format(formatter))
                .lastLogin(user.getLastLogin() != null ? user.getLastLogin().format(formatter) : null)
                .build();
    }

    private String formatFileSize(Long bytes) {
        if (bytes == null || bytes == 0) return "0 Bytes";
        String[] sizes = {"Bytes", "KB", "MB", "GB", "TB"};
        int i = (int) Math.floor(Math.log(bytes) / Math.log(1024));
        return String.format("%.2f %s", bytes / Math.pow(1024, i), sizes[i]);
    }

    private UserAgentInfo parseUserAgent(String userAgent) {
        UserAgentInfo info = new UserAgentInfo();
        if (userAgent == null) {
            info.deviceName = "Unknown Device";
            info.deviceType = "unknown";
            info.browser = "Unknown";
            info.os = "Unknown";
            return info;
        }

        // Simple parsing - in production, use a library like user-agent-utils
        if (userAgent.contains("Mobile")) {
            info.deviceType = "mobile";
            info.deviceName = "Mobile Device";
        } else if (userAgent.contains("Tablet")) {
            info.deviceType = "tablet";
            info.deviceName = "Tablet";
        } else {
            info.deviceType = "desktop";
            info.deviceName = "Desktop";
        }

        if (userAgent.contains("Chrome")) {
            info.browser = "Chrome";
        } else if (userAgent.contains("Firefox")) {
            info.browser = "Firefox";
        } else if (userAgent.contains("Safari")) {
            info.browser = "Safari";
        } else if (userAgent.contains("Edge")) {
            info.browser = "Edge";
        } else {
            info.browser = "Unknown";
        }

        if (userAgent.contains("Windows")) {
            info.os = "Windows";
        } else if (userAgent.contains("Mac")) {
            info.os = "macOS";
        } else if (userAgent.contains("Linux")) {
            info.os = "Linux";
        } else if (userAgent.contains("Android")) {
            info.os = "Android";
        } else if (userAgent.contains("iOS")) {
            info.os = "iOS";
        } else {
            info.os = "Unknown";
        }

        return info;
    }

    private static class UserAgentInfo {
        String deviceName;
        String deviceType;
        String browser;
        String browserVersion;
        String os;
        String osVersion;
    }
}