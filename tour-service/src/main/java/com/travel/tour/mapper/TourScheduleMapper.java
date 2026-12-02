package com.travel.tour.mapper;

import com.travel.tour.dto.CreateScheduleRequest;
import com.travel.tour.entity.TourScheduleEntity;
import com.travel.tour.viewmodel.TourScheduleVm;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface TourScheduleMapper {

    @Mapping(target = "tourId", source = "tour.id")
    @Mapping(target = "tourCode", source = "tour.code")
    @Mapping(target = "tourTitle", source = "tour.title")
    @Mapping(target = "departureLocation", expression = "java(TourMapper.resolveDepartureLocationStatic(entity.getTour()))")
    @Mapping(target = "transportation", expression = "java(TourMapper.resolveTransportationStatic(entity.getTour()))")
    @Mapping(target = "hotelName", expression = "java(TourMapper.resolveHotelNameStatic(entity.getTour()))")
    @Mapping(target = "hotelStarRating", expression = "java(TourMapper.resolveHotelStarRatingStatic(entity.getTour()))")
    @Mapping(target = "pickupLocation", expression = "java(TourMapper.resolvePickupLocationStatic(entity.getTour()))")
    @Mapping(target = "dropoffLocation", expression = "java(TourMapper.resolveDropoffLocationStatic(entity.getTour()))")
    TourScheduleVm toVm(TourScheduleEntity entity);

    List<TourScheduleVm> toVmList(List<TourScheduleEntity> entities);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "tour", ignore = true)
    @Mapping(target = "availableSeats", source = "totalSeats")
    @Mapping(target = "version", ignore = true)
    TourScheduleEntity toEntity(CreateScheduleRequest request);
}
