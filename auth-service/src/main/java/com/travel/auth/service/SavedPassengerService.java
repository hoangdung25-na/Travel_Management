package com.travel.auth.service;

import com.travel.auth.dto.SavedPassengerRequest;
import com.travel.auth.viewmodel.SavedPassengerVm;

import java.util.List;
import java.util.UUID;

public interface SavedPassengerService {

    List<SavedPassengerVm> listByUser(UUID userId);

    SavedPassengerVm createOrUpsert(UUID userId, SavedPassengerRequest request);

    SavedPassengerVm update(UUID userId, UUID passengerId, SavedPassengerRequest request);

    void delete(UUID userId, UUID passengerId);
}
