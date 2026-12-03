package com.travel.auth.repository;

import com.travel.auth.constant.AccountStatus;
import com.travel.auth.constant.RoleCode;
import com.travel.auth.entity.UserEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByEmail(String email);

    boolean existsByEmail(String email);

    Page<UserEntity> findByStatus(AccountStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"profile"})
    @Query("SELECT u FROM UserEntity u LEFT JOIN u.profile p " +
            "WHERE (:status IS NULL OR u.status = :status) " +
            "AND (:role IS NULL OR EXISTS (SELECT r FROM u.roles r WHERE r.code = :role)) " +
            "AND (:keywordPattern IS NULL " +
            "OR LOWER(u.email) LIKE :keywordPattern " +
            "OR LOWER(COALESCE(p.fullName, '')) LIKE :keywordPattern " +
            "OR LOWER(COALESCE(p.phoneNumber, '')) LIKE :keywordPattern)")
    Page<UserEntity> searchAdminUsers(
            @Param("keywordPattern") String keywordPattern,
            @Param("role") RoleCode role,
            @Param("status") AccountStatus status,
            Pageable pageable);
}
