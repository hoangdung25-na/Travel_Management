package com.travel.auth.service.impl;

import com.travel.auth.dto.SavedPassengerRequest;
import com.travel.auth.entity.SavedPassengerEntity;
import com.travel.auth.repository.SavedPassengerRepository;
import com.travel.auth.service.SavedPassengerService;
import com.travel.auth.viewmodel.SavedPassengerVm;
import com.travel.common.core.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SavedPassengerServiceImpl implements SavedPassengerService {

    public static final int MAX_SAVED_PASSENGERS_PER_USER = 30;

    private final SavedPassengerRepository savedPassengerRepository;

    @Override
    public List<SavedPassengerVm> listByUser(UUID userId) {
        return savedPassengerRepository.findByUserIdOrderByCreatedAtAsc(userId)
                .stream()
                .map(this::toVm)
                .toList();
    }

    @Override
    @Transactional
    public SavedPassengerVm createOrUpsert(UUID userId, SavedPassengerRequest request) {
        String normalizedName = normalizeRequired(request.fullName());
        String normalizedIdCard = normalizeOptional(request.idCardNumber());
        String normalizedType = normalizeType(request.passengerType());
        String normalizedGender = normalizeOptional(request.gender());
        String normalizedRelationship = normalizeOptional(request.relationship());
        String normalizedNationality = normalizeNationality(request.nationality());

        List<SavedPassengerEntity> existingList = savedPassengerRepository.findByUserIdOrderByCreatedAtAsc(userId);

        Optional<SavedPassengerEntity> duplicate = existingList.stream()
                .filter(item -> {
                    if (normalizedIdCard != null && item.getIdCardNumber() != null
                            && item.getIdCardNumber().equalsIgnoreCase(normalizedIdCard)) {
                        return true;
                    }
                    return item.getFullName().equalsIgnoreCase(normalizedName)
                            && Objects.equals(item.getDateOfBirth(), request.dateOfBirth());
                })
                .findFirst();

        if (duplicate.isPresent()) {
            SavedPassengerEntity entity = duplicate.get();
            entity.setFullName(normalizedName);
            entity.setPassengerType(normalizedType);
            if (normalizedRelationship != null) entity.setRelationship(normalizedRelationship);
            if (normalizedGender != null) entity.setGender(normalizedGender);
            if (request.dateOfBirth() != null) entity.setDateOfBirth(request.dateOfBirth());
            if (normalizedIdCard != null) entity.setIdCardNumber(normalizedIdCard);
            entity.setNationality(normalizedNationality);

            SavedPassengerEntity saved = savedPassengerRepository.save(entity);
            log.info("Đã cập nhật hành khách trùng trong sổ tay cho userId: {}, passengerId: {}", userId, saved.getId());
            return toVm(saved);
        }

        if (existingList.size() >= MAX_SAVED_PASSENGERS_PER_USER) {
            throw BusinessException.badRequest("Sổ tay hành khách chỉ lưu tối đa " + MAX_SAVED_PASSENGERS_PER_USER + " người cho mỗi tài khoản");
        }

        SavedPassengerEntity entity = SavedPassengerEntity.builder()
                .userId(userId)
                .fullName(normalizedName)
                .relationship(normalizedRelationship)
                .passengerType(normalizedType)
                .gender(normalizedGender)
                .dateOfBirth(request.dateOfBirth())
                .idCardNumber(normalizedIdCard)
                .nationality(normalizedNationality)
                .build();

        SavedPassengerEntity saved = savedPassengerRepository.save(entity);
        log.info("Đã thêm mới hành khách vào sổ tay cho userId: {}, passengerId: {}", userId, saved.getId());
        return toVm(saved);
    }

    @Override
    @Transactional
    public SavedPassengerVm update(UUID userId, UUID passengerId, SavedPassengerRequest request) {
        SavedPassengerEntity entity = savedPassengerRepository.findByIdAndUserId(passengerId, userId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy hành khách trong sổ tay của bạn"));

        entity.setFullName(normalizeRequired(request.fullName()));
        entity.setRelationship(normalizeOptional(request.relationship()));
        entity.setPassengerType(normalizeType(request.passengerType()));
        entity.setGender(normalizeOptional(request.gender()));
        entity.setDateOfBirth(request.dateOfBirth());
        entity.setIdCardNumber(normalizeOptional(request.idCardNumber()));
        entity.setNationality(normalizeNationality(request.nationality()));

        SavedPassengerEntity saved = savedPassengerRepository.save(entity);
        log.info("Đã cập nhật hành khách sổ tay ID: {} cho userId: {}", passengerId, userId);
        return toVm(saved);
    }

    @Override
    @Transactional
    public void delete(UUID userId, UUID passengerId) {
        SavedPassengerEntity entity = savedPassengerRepository.findByIdAndUserId(passengerId, userId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy hành khách trong sổ tay của bạn"));
        savedPassengerRepository.delete(entity);
        log.info("Đã xóa hành khách sổ tay ID: {} của userId: {}", passengerId, userId);
    }

    private SavedPassengerVm toVm(SavedPassengerEntity entity) {
        return SavedPassengerVm.builder()
                .id(entity.getId())
                .fullName(entity.getFullName())
                .relationship(entity.getRelationship())
                .passengerType(entity.getPassengerType())
                .gender(entity.getGender())
                .dateOfBirth(entity.getDateOfBirth())
                .idCardNumber(entity.getIdCardNumber())
                .nationality(entity.getNationality())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }

    private String normalizeRequired(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ");
    }

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim();
    }

    private String normalizeType(String value) {
        if (value == null || value.isBlank()) return "ADULT";
        return value.trim().toUpperCase();
    }

    private String normalizeNationality(String value) {
        if (value == null || value.isBlank()) return "Việt Nam";
        return value.trim();
    }
}
