package com.docconvert.dto;

import com.docconvert.entity.TeamMember;
import lombok.*;
import java.util.List;

public class TeamDTOs {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TeamDTO {
        private Long id;
        private String name;
        private String slug;
        private String description;
        private String logoUrl;
        private Long ownerId;
        private String ownerName;
        private Long storageUsed;
        private Long storageLimit;
        private String formattedStorageUsed;
        private Integer memberCount;
        private Integer memberLimit;
        private Boolean isActive;
        private String createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateTeamRequest {
        private String name;
        private String description;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateTeamRequest {
        private String name;
        private String description;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TeamMemberDTO {
        private Long id;
        private Long userId;
        private String username;
        private String email;
        private String fullName;
        private String avatarUrl;
        private TeamMember.TeamRole role;
        private String joinedAt;
        private Boolean isActive;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InviteMemberRequest {
        private String email;
        private TeamMember.TeamRole role;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateMemberRoleRequest {
        private TeamMember.TeamRole role;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TeamInviteDTO {
        private Long teamId;
        private String teamName;
        private String inviterName;
        private String role;
        private String invitedAt;
        private String expiresAt;
    }
}