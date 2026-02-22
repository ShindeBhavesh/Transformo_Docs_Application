package com.docconvert.repository;

import com.docconvert.entity.TeamMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TeamMemberRepository extends JpaRepository<TeamMember, Long> {

    List<TeamMember> findByTeamIdAndIsActiveTrueOrderByCreatedAtDesc(Long teamId);

    Optional<TeamMember> findByTeamIdAndUserId(Long teamId, Long userId);

    boolean existsByTeamIdAndUserId(Long teamId, Long userId);

    @Query("SELECT tm FROM TeamMember tm WHERE tm.team.id = :teamId AND tm.role = :role")
    List<TeamMember> findByTeamIdAndRole(@Param("teamId") Long teamId, @Param("role") TeamMember.TeamRole role);

    @Modifying
    @Query("UPDATE TeamMember tm SET tm.role = :role WHERE tm.id = :id")
    void updateRole(@Param("id") Long id, @Param("role") TeamMember.TeamRole role);

    @Modifying
    @Query("UPDATE TeamMember tm SET tm.isActive = false WHERE tm.id = :id")
    void deactivate(@Param("id") Long id);

    @Modifying
    @Query("DELETE FROM TeamMember tm WHERE tm.team.id = :teamId AND tm.user.id = :userId")
    void removeFromTeam(@Param("teamId") Long teamId, @Param("userId") Long userId);
}