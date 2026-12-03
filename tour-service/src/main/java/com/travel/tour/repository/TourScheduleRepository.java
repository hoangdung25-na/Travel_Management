package com.travel.tour.repository;

import com.travel.tour.entity.TourScheduleEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TourScheduleRepository extends JpaRepository<TourScheduleEntity, UUID> {

    List<TourScheduleEntity> findByTourId(UUID tourId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)// khóa bi quan khi sửa
    @Query("SELECT s FROM TourScheduleEntity s WHERE s.id = :id")
    Optional<TourScheduleEntity> findByIdWithLock(@Param("id") UUID id);

    @Query("SELECT s FROM TourScheduleEntity s JOIN FETCH s.tour WHERE s.assignedGuideId = :guideId ORDER BY s.departureTime ASC")
    List<TourScheduleEntity> findByAssignedGuideIdWithTour(@Param("guideId") UUID guideId);

    @Query("SELECT s FROM TourScheduleEntity s JOIN FETCH s.tour WHERE s.assignedGuideId IS NOT NULL ORDER BY s.departureTime ASC")
    List<TourScheduleEntity> findAllAssignedWithTour();
}
//  khóa lạc quan optimistic khóa khi người dùng úpte và kiểm tra cột version khi ứng dụng cần hiệu năng cao