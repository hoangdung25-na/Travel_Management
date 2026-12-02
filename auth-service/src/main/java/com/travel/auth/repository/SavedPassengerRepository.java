package com.travel.auth.repository;

import com.travel.auth.entity.SavedPassengerEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SavedPassengerRepository extends JpaRepository<SavedPassengerEntity, UUID> {

    List<SavedPassengerEntity> findByUserIdOrderByCreatedAtAsc(UUID userId);

    Optional<SavedPassengerEntity> findByIdAndUserId(UUID id, UUID userId);

    long countByUserId(UUID userId);
}
