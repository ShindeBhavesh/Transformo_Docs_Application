package com.docconvert.service;

import com.docconvert.dto.ApiKeyDTOs.*;
import com.docconvert.entity.ApiKey;
import com.docconvert.entity.User;
import com.docconvert.repository.ApiKeyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ApiKeyService {

    private final ApiKeyRepository apiKeyRepository;
    private static final SecureRandom secureRandom = new SecureRandom();
    private static final String KEY_PREFIX = "dc_";

    @Transactional
    public CreateApiKeyResponse createApiKey(User user, CreateApiKeyRequest request) {
        if (apiKeyRepository.existsByUserIdAndName(user.getId(), request.getName())) {
            throw new RuntimeException("API key with this name already exists");
        }

        // Generate API key
        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);
        String rawKey = KEY_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        String keyPrefix = rawKey.substring(0, 12);
        String keyHash = DigestUtils.sha256Hex(rawKey);

        LocalDateTime expiresAt = null;
        if (request.getExpirationDays() != null && request.getExpirationDays() > 0) {
            expiresAt = LocalDateTime.now().plusDays(request.getExpirationDays());
        }

        ApiKey apiKey = ApiKey.builder()
                .user(user)
                .name(request.getName())
                .description(request.getDescription())
                .keyPrefix(keyPrefix)
                .keyHash(keyHash)
                .scopes(request.getScopes())
                .rateLimit(request.getRateLimit() != null ? request.getRateLimit() : 100)
                .expiresAt(expiresAt)
                .allowedIps(request.getAllowedIps())
                .allowedDomains(request.getAllowedDomains())
                .isActive(true)
                .build();

        apiKey = apiKeyRepository.save(apiKey);

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return CreateApiKeyResponse.builder()
                .id(apiKey.getId())
                .name(apiKey.getName())
                .apiKey(rawKey) // Only returned once!
                .keyPrefix(keyPrefix)
                .scopes(apiKey.getScopes())
                .expiresAt(expiresAt != null ? expiresAt.format(formatter) : null)
                .createdAt(apiKey.getCreatedAt().format(formatter))
                .build();
    }

    public List<ApiKeyDTO> getApiKeys(User user) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return apiKeyRepository.findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(key -> mapToDTO(key, formatter))
                .collect(Collectors.toList());
    }

    @Transactional
    public ApiKeyDTO updateApiKey(Long keyId, User user, UpdateApiKeyRequest request) {
        ApiKey apiKey = apiKeyRepository.findById(keyId)
                .orElseThrow(() -> new RuntimeException("API key not found"));

        if (!apiKey.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        if (request.getName() != null) {
            apiKey.setName(request.getName());
        }
        if (request.getDescription() != null) {
            apiKey.setDescription(request.getDescription());
        }
        if (request.getScopes() != null) {
            apiKey.setScopes(request.getScopes());
        }
        if (request.getRateLimit() != null) {
            apiKey.setRateLimit(request.getRateLimit());
        }
        if (request.getIsActive() != null) {
            apiKey.setIsActive(request.getIsActive());
        }
        if (request.getAllowedIps() != null) {
            apiKey.setAllowedIps(request.getAllowedIps());
        }
        if (request.getAllowedDomains() != null) {
            apiKey.setAllowedDomains(request.getAllowedDomains());
        }

        apiKey = apiKeyRepository.save(apiKey);
        return mapToDTO(apiKey, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    @Transactional
    public void deleteApiKey(Long keyId, User user) {
        ApiKey apiKey = apiKeyRepository.findById(keyId)
                .orElseThrow(() -> new RuntimeException("API key not found"));

        if (!apiKey.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        apiKeyRepository.delete(apiKey);
    }

    public Optional<User> validateApiKey(String rawKey) {
        if (rawKey == null || !rawKey.startsWith(KEY_PREFIX)) {
            return Optional.empty();
        }

        String keyHash = DigestUtils.sha256Hex(rawKey);
        Optional<ApiKey> apiKeyOpt = apiKeyRepository.findByKeyHash(keyHash);

        if (apiKeyOpt.isEmpty()) {
            return Optional.empty();
        }

        ApiKey apiKey = apiKeyOpt.get();

        if (!apiKey.getIsActive()) {
            log.warn("Inactive API key used: {}", apiKey.getKeyPrefix());
            return Optional.empty();
        }

        if (apiKey.isExpired()) {
            log.warn("Expired API key used: {}", apiKey.getKeyPrefix());
            return Optional.empty();
        }

        return Optional.of(apiKey.getUser());
    }

    @Transactional
    public void recordUsage(String rawKey, String ipAddress) {
        String keyHash = DigestUtils.sha256Hex(rawKey);
        apiKeyRepository.findByKeyHash(keyHash).ifPresent(apiKey -> {
            apiKeyRepository.updateLastUsed(apiKey.getId(), LocalDateTime.now(), ipAddress);
        });
    }

    public boolean hasScope(String rawKey, String scope) {
        String keyHash = DigestUtils.sha256Hex(rawKey);
        return apiKeyRepository.findByKeyHash(keyHash)
                .map(apiKey -> apiKey.getScopes().contains(scope) || apiKey.getScopes().contains(ApiScopes.ADMIN))
                .orElse(false);
    }

    public boolean checkRateLimit(String rawKey) {
        // Simple rate limiting - in production, use Redis or similar
        String keyHash = DigestUtils.sha256Hex(rawKey);
        return apiKeyRepository.findByKeyHash(keyHash)
                .map(apiKey -> {
                    // For now, always allow - implement proper rate limiting with Redis
                    return true;
                })
                .orElse(false);
    }

    private ApiKeyDTO mapToDTO(ApiKey apiKey, DateTimeFormatter formatter) {
        return ApiKeyDTO.builder()
                .id(apiKey.getId())
                .name(apiKey.getName())
                .keyPrefix(apiKey.getKeyPrefix())
                .description(apiKey.getDescription())
                .scopes(apiKey.getScopes())
                .rateLimit(apiKey.getRateLimit())
                .rateLimitWindow(apiKey.getRateLimitWindow())
                .isActive(apiKey.getIsActive())
                .expiresAt(apiKey.getExpiresAt() != null ? apiKey.getExpiresAt().format(formatter) : null)
                .lastUsedAt(apiKey.getLastUsedAt() != null ? apiKey.getLastUsedAt().format(formatter) : null)
                .lastUsedIp(apiKey.getLastUsedIp())
                .usageCount(apiKey.getUsageCount())
                .createdAt(apiKey.getCreatedAt().format(formatter))
                .build();
    }
}