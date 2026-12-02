package com.travel.auth.service.impl;

import com.travel.auth.dto.SavedPassengerRequest;
import com.travel.auth.entity.SavedPassengerEntity;
import com.travel.auth.repository.SavedPassengerRepository;
import com.travel.auth.viewmodel.SavedPassengerVm;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SavedPassengerServiceImplTest {

    @Mock
    private SavedPassengerRepository savedPassengerRepository;

    @InjectMocks
    private SavedPassengerServiceImpl savedPassengerService;

    private UUID userA;
    private UUID userB;

    @BeforeEach
    void setUp() {
        userA = UUID.randomUUID();
        userB = UUID.randomUUID();
    }

    @Test
    @DisplayName("Tạo mới hành khách sổ tay thành công và gán mặc định Quốc tịch Việt Nam")
    void createOrUpsert_NewPassenger_Success() {
        SavedPassengerRequest req = SavedPassengerRequest.builder()
                .fullName("  Nguyễn   Thị Minh  ")
                .relationship("Vợ/Chồng")
                .passengerType("ADULT")
                .gender("FEMALE")
                .dateOfBirth(LocalDate.of(1994, 6, 15))
                .idCardNumber("079194001234")
                .build();

        when(savedPassengerRepository.findByUserIdOrderByCreatedAtAsc(userA)).thenReturn(List.of());
        when(savedPassengerRepository.save(any(SavedPassengerEntity.class))).thenAnswer(inv -> {
            SavedPassengerEntity e = inv.getArgument(0);
            e.setId(UUID.randomUUID());
            return e;
        });

        SavedPassengerVm vm = savedPassengerService.createOrUpsert(userA, req);

        assertNotNull(vm.id());
        assertEquals("Nguyễn Thị Minh", vm.fullName());
        assertEquals("Việt Nam", vm.nationality());
        assertEquals("ADULT", vm.passengerType());
        verify(savedPassengerRepository, times(1)).save(any(SavedPassengerEntity.class));
    }

    @Test
    @DisplayName("Chống trùng thông minh: tự động cập nhật bản ghi cũ nếu trùng số CCCD thay vì tạo bản ghi rác")
    void createOrUpsert_DuplicateIdCard_UpdatesExistingInsteadOfCreatingNew() {
        UUID existingId = UUID.randomUUID();
        SavedPassengerEntity existing = SavedPassengerEntity.builder()
                .id(existingId)
                .userId(userA)
                .fullName("Nguyễn Thị Minh")
                .passengerType("ADULT")
                .idCardNumber("079194001234")
                .nationality("Việt Nam")
                .build();

        SavedPassengerRequest req = SavedPassengerRequest.builder()
                .fullName("Nguyễn Thị Minh")
                .relationship("Bản thân")
                .passengerType("ADULT")
                .gender("FEMALE")
                .idCardNumber("079194001234")
                .nationality("Việt Nam")
                .build();

        when(savedPassengerRepository.findByUserIdOrderByCreatedAtAsc(userA)).thenReturn(List.of(existing));
        when(savedPassengerRepository.save(existing)).thenReturn(existing);

        SavedPassengerVm result = savedPassengerService.createOrUpsert(userA, req);

        assertEquals(existingId, result.id());
        assertEquals("Bản thân", result.relationship());
        assertEquals("FEMALE", result.gender());
        verify(savedPassengerRepository, times(1)).save(existing);
    }

    @Test
    @DisplayName("Chặn vượt quá giới hạn 30 hành khách trên mỗi tài khoản")
    void createOrUpsert_ExceedsQuota_ThrowsBadRequest() {
        List<SavedPassengerEntity> fullList = new ArrayList<>();
        for (int i = 0; i < SavedPassengerServiceImpl.MAX_SAVED_PASSENGERS_PER_USER; i++) {
            fullList.add(SavedPassengerEntity.builder()
                    .id(UUID.randomUUID())
                    .userId(userA)
                    .fullName("Khách " + i)
                    .idCardNumber("CCCD-" + i)
                    .build());
        }

        when(savedPassengerRepository.findByUserIdOrderByCreatedAtAsc(userA)).thenReturn(fullList);

        SavedPassengerRequest req = SavedPassengerRequest.builder()
                .fullName("Khách thứ 31")
                .passengerType("ADULT")
                .build();

        BusinessException ex = assertThrows(BusinessException.class,
                () -> savedPassengerService.createOrUpsert(userA, req));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
    }

    @Test
    @DisplayName("Bảo mật chống IDOR: User B không thể sửa hoặc xóa hành khách sổ tay thuộc về User A")
    void updateAndDelete_CrossUserAccess_ThrowsNotFound() {
        UUID passengerOfUserA = UUID.randomUUID();
        when(savedPassengerRepository.findByIdAndUserId(passengerOfUserA, userB)).thenReturn(Optional.empty());

        SavedPassengerRequest attackReq = SavedPassengerRequest.builder()
                .fullName("Hacker Override")
                .passengerType("ADULT")
                .build();

        BusinessException updateEx = assertThrows(BusinessException.class,
                () -> savedPassengerService.update(userB, passengerOfUserA, attackReq));
        assertEquals(ErrorCode.NOT_FOUND, updateEx.getErrorCode());

        BusinessException deleteEx = assertThrows(BusinessException.class,
                () -> savedPassengerService.delete(userB, passengerOfUserA));
        assertEquals(ErrorCode.NOT_FOUND, deleteEx.getErrorCode());

        verify(savedPassengerRepository, never()).delete(any());
    }
}
