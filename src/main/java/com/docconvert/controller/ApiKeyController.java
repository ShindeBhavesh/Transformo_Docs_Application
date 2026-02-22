package com.docconvert.controller;

import com.docconvert.dto.ApiKeyDTOs.*;
import com.docconvert.dto.FileDTOs.ApiResponse;
import com.docconvert.entity.User;
import com.docconvert.service.ApiKeyService;
import com.docconvert.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/keys")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "API Keys", description = "API key management endpoints")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;
    private final UserService userService;

    @PostMapping
    @Operation(summary = "Create API key", description = "Creates a new API key")
    public ResponseEntity<ApiResponse<CreateApiKeyResponse>> createApiKey(
            @RequestBody CreateApiKeyRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            CreateApiKeyResponse response = apiKeyService.createApiKey(user, request);
            return ResponseEntity.ok(ApiResponse.success("API key created. Store it securely - it won't be shown again!", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @GetMapping
    @Operation(summary = "Get API keys", description = "Returns list of user's API keys")
    public ResponseEntity<ApiResponse<List<ApiKeyDTO>>> getApiKeys(Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            List<ApiKeyDTO> keys = apiKeyService.getApiKeys(user);
            return ResponseEntity.ok(ApiResponse.success(keys));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @PutMapping("/{keyId}")
    @Operation(summary = "Update API key", description = "Updates API key settings")
    public ResponseEntity<ApiResponse<ApiKeyDTO>> updateApiKey(
            @PathVariable Long keyId,
            @RequestBody UpdateApiKeyRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            ApiKeyDTO key = apiKeyService.updateApiKey(keyId, user, request);
            return ResponseEntity.ok(ApiResponse.success("API key updated", key));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @DeleteMapping("/{keyId}")
    @Operation(summary = "Delete API key", description = "Revokes and deletes an API key")
    public ResponseEntity<ApiResponse<Void>> deleteApiKey(
            @PathVariable Long keyId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            apiKeyService.deleteApiKey(keyId, user);
            return ResponseEntity.ok(ApiResponse.success("API key deleted", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }
}