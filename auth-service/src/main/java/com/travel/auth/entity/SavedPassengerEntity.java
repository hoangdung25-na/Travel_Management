package com.travel.auth.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "saved_passengers",
        indexes = {
                @Index(name = "idx_saved_passengers_user_id", columnList = "user_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SavedPassengerEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(name = "relationship", length = 50)
    private String relationship;

    @Column(name = "passenger_type", nullable = false, length = 20)
    @Builder.Default
    private String passengerType = "ADULT";

    @Column(name = "gender", length = 10)
    private String gender;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "id_card_number", length = 30)
    private String idCardNumber;

    @Column(name = "nationality", length = 80)
    @Builder.Default
    private String nationality = "Việt Nam";

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.passengerType == null || this.passengerType.isBlank()) {
            this.passengerType = "ADULT";
        }
        if (this.nationality == null || this.nationality.isBlank()) {
            this.nationality = "Việt Nam";
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = OffsetDateTime.now();
    }
}
