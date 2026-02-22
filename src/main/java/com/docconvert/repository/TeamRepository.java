package com.docconvert.repository;

import com.docconvert.entity.Team;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TeamRepository extends JpaRepository<Team, Long> {

    Optional<Team> findBySlug(String slug);

    List<Team> findByOwnerIdOrderByCreatedAtDesc(Long ownerId);

    @Query("SELECT t FROM Team t JOIN t.members m WHERE m.id = :userId")
    List<Team> findTeamsByMemberId(@Param("userId") Long userId);

    @Query("SELECT t FROM Team t JOIN t.teamMemberships tm WHERE tm.user.id = :userId AND tm.isActive = true")
    List<Team> findActiveTeamsByUserId(@Param("userId") Long userId);

    boolean existsBySlug(String slug);

    @Query("SELECT COUNT(tm) FROM TeamMember tm WHERE tm.team.id = :teamId AND tm.isActive = true")
    long countActiveMembers(@Param("teamId") Long teamId);
}