package com.travel.tour.controller;

import com.travel.common.core.dto.ApiResponse;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import com.travel.tour.dto.CreateDestinationRequest;
import com.travel.tour.dto.UpdateDestinationRequest;
import com.travel.tour.entity.DestinationEntity;
import com.travel.tour.mapper.DestinationMapper;
import com.travel.tour.repository.DestinationRepository;
import com.travel.tour.viewmodel.DestinationVm;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/destinations")
@RequiredArgsConstructor
@Slf4j
public class DestinationController {

    private final DestinationRepository destinationRepository;
    private final DestinationMapper destinationMapper;

    @GetMapping
    public ApiResponse<List<DestinationVm>> getAllDestinations() {
        log.info("Lấy danh sách điểm đến du lịch");
        List<DestinationEntity> destinations = destinationRepository.findAll();
        java.util.Map<UUID, Long> countByDestId = new java.util.HashMap<>();
        for (Object[] row : destinationRepository.countPublishedToursByDestination()) {
            countByDestId.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        List<DestinationVm> destinationVms = destinations.stream()
                .map(d -> DestinationVm.builder()
                        .id(d.getId())
                        .name(d.getName())
                        .city(d.getCity())
                        .country(d.getCountry())
                        .imageUrl(d.getImageUrl())
                        .tourCount(countByDestId.getOrDefault(d.getId(), 0L))
                        .build())
                .toList();
        return ApiResponse.ok(destinationVms, "Lấy danh sách điểm đến thành công");
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<DestinationVm> createDestination(@Valid @RequestBody CreateDestinationRequest request) {
        log.info("Tạo mới điểm đến: {}, {}", request.name(), request.city());
        DestinationEntity destination = DestinationEntity.builder()
                .name(request.name())
                .city(request.city())
                .country(request.country())
                .imageUrl(request.imageUrl())
                .build();
        DestinationEntity saved = destinationRepository.save(destination);
        return ApiResponse.ok(destinationMapper.toVm(saved), "Tạo mới điểm đến thành công");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<DestinationVm> updateDestination(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateDestinationRequest request
    ) {
        log.info("Cập nhật điểm đến ID: {}", id);
        DestinationEntity destination = destinationRepository.findById(id)
                .orElseThrow(() -> BusinessException.of(ErrorCode.NOT_FOUND, "Không tìm thấy điểm đến có ID: " + id));

        destination.setName(request.name());
        destination.setCity(request.city());
        destination.setCountry(request.country());
        if (request.imageUrl() != null) {
            destination.setImageUrl(request.imageUrl());
        }

        DestinationEntity saved = destinationRepository.save(destination);
        return ApiResponse.ok(destinationMapper.toVm(saved), "Cập nhật điểm đến thành công");
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> deleteDestination(@PathVariable UUID id) {
        log.info("Xóa điểm đến ID: {}", id);
        DestinationEntity destination = destinationRepository.findById(id)
                .orElseThrow(() -> BusinessException.of(ErrorCode.NOT_FOUND, "Không tìm thấy điểm đến có ID: " + id));

        destinationRepository.delete(destination);
        return ApiResponse.ok(null, "Xóa điểm đến thành công");
    }
}
