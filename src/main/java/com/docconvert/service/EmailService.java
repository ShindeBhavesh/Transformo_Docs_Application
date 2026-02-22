package com.docconvert.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;

    @Value("${app.email.from:noreply@docconvert.com}")
    private String fromEmail;

    @Value("${app.email.name:DocConvert}")
    private String fromName;

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl;

    @Async("emailExecutor")
    public void sendVerificationEmail(String to, String name, String token) {
        String verificationUrl = baseUrl + "/verify-email?token=" + token;

        Context context = new Context();
        context.setVariable("name", name);
        context.setVariable("verificationUrl", verificationUrl);

        sendTemplatedEmail(to, "Verify Your Email - DocConvert", "email/verify-email", context);
    }

    @Async("emailExecutor")
    public void sendPasswordResetEmail(String to, String name, String token) {
        String resetUrl = baseUrl + "/reset-password?token=" + token;

        Context context = new Context();
        context.setVariable("name", name);
        context.setVariable("resetUrl", resetUrl);
        context.setVariable("expirationHours", 24);

        sendTemplatedEmail(to, "Reset Your Password - DocConvert", "email/reset-password", context);
    }

    @Async("emailExecutor")
    public void sendPasswordChangedEmail(String to, String name) {
        Context context = new Context();
        context.setVariable("name", name);

        sendTemplatedEmail(to, "Password Changed - DocConvert", "email/password-changed", context);
    }

    @Async("emailExecutor")
    public void sendConversionCompleteEmail(String to, String name, String fileName, String downloadUrl) {
        Context context = new Context();
        context.setVariable("name", name);
        context.setVariable("fileName", fileName);
        context.setVariable("downloadUrl", downloadUrl);

        sendTemplatedEmail(to, "Conversion Complete - DocConvert", "email/conversion-complete", context);
    }

    @Async("emailExecutor")
    public void sendShareNotificationEmail(String to, String sharedBy, String fileName, String shareUrl) {
        Context context = new Context();
        context.setVariable("sharedBy", sharedBy);
        context.setVariable("fileName", fileName);
        context.setVariable("shareUrl", shareUrl);

        sendTemplatedEmail(to, "File Shared With You - DocConvert", "email/file-shared", context);
    }

    @Async("emailExecutor")
    public void sendStorageWarningEmail(String to, String name, int usagePercent) {
        Context context = new Context();
        context.setVariable("name", name);
        context.setVariable("usagePercent", usagePercent);

        sendTemplatedEmail(to, "Storage Warning - DocConvert", "email/storage-warning", context);
    }

    @Async("emailExecutor")
    public void sendNewLoginAlertEmail(String to, String name, String device, String location, String ipAddress) {
        Context context = new Context();
        context.setVariable("name", name);
        context.setVariable("device", device);
        context.setVariable("location", location);
        context.setVariable("ipAddress", ipAddress);
        context.setVariable("time", java.time.LocalDateTime.now().toString());

        sendTemplatedEmail(to, "New Login Detected - DocConvert", "email/new-login", context);
    }

    @Async("emailExecutor")
    public void sendTeamInviteEmail(String to, String inviterName, String teamName, String inviteUrl) {
        Context context = new Context();
        context.setVariable("inviterName", inviterName);
        context.setVariable("teamName", teamName);
        context.setVariable("inviteUrl", inviteUrl);

        sendTemplatedEmail(to, "Team Invitation - DocConvert", "email/team-invite", context);
    }

    @Async("emailExecutor")
    public void sendBatchCompleteEmail(String to, String name, String batchId, int totalFiles, int successCount) {
        Context context = new Context();
        context.setVariable("name", name);
        context.setVariable("batchId", batchId);
        context.setVariable("totalFiles", totalFiles);
        context.setVariable("successCount", successCount);
        context.setVariable("failedCount", totalFiles - successCount);

        sendTemplatedEmail(to, "Batch Processing Complete - DocConvert", "email/batch-complete", context);
    }

    private void sendTemplatedEmail(String to, String subject, String template, Context context) {
        try {
            String htmlContent = templateEngine.process(template, context);
            sendHtmlEmail(to, subject, htmlContent);
        } catch (Exception e) {
            log.error("Failed to send templated email to {}: {}", to, e.getMessage());
            // Fallback to simple text email
            sendSimpleEmail(to, subject, "Please view this email in an HTML-capable email client.");
        }
    }

    public void sendHtmlEmail(String to, String subject, String htmlContent) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromEmail, fromName);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlContent, true);

            mailSender.send(message);
            log.info("Email sent successfully to: {}", to);
        } catch (MessagingException | java.io.UnsupportedEncodingException e) {
            log.error("Failed to send email to {}: {}", to, e.getMessage());
            throw new RuntimeException("Failed to send email", e);
        }
    }

    public void sendSimpleEmail(String to, String subject, String text) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");

            helper.setFrom(fromEmail, fromName);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text, false);

            mailSender.send(message);
            log.info("Simple email sent successfully to: {}", to);
        } catch (MessagingException | java.io.UnsupportedEncodingException e) {
            log.error("Failed to send simple email to {}: {}", to, e.getMessage());
        }
    }
}