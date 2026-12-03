package com.travel.tour.service;

import com.travel.tour.dto.CreateScheduleRequest;
import com.travel.tour.dto.CreateTourRequest;
import com.travel.tour.dto.TourSearchCriteria;
import com.travel.tour.dto.UpdateScheduleRequest;
import com.travel.tour.dto.UpdateTourRequest;
import com.travel.tour.viewmodel.TourDetailVm;
import com.travel.tour.viewmodel.TourScheduleVm;
import com.travel.tour.viewmodel.TourVm;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface TourService {

    TourDetailVm createTour(CreateTourRequest request);

    TourDetailVm getTourById(UUID id);

    TourDetailVm getTourById(String idOrCode);

    TourDetailVm updateTour(UUID id, UpdateTourRequest request);

    void deleteTour(UUID id);

    TourScheduleVm addSchedule(UUID tourId, CreateScheduleRequest request);

    TourScheduleVm updateSchedule(UUID tourId, UUID scheduleId, UpdateScheduleRequest request);

    void deleteSchedule(UUID tourId, UUID scheduleId);

    TourScheduleVm getScheduleById(UUID scheduleId);

    TourScheduleVm assignGuide(UUID tourId, UUID scheduleId, UUID guideId);

    java.util.List<TourScheduleVm> getAssignedSchedulesForGuide(UUID guideId, boolean isAdmin);

    Page<TourVm> searchTours(TourSearchCriteria criteria);
}
