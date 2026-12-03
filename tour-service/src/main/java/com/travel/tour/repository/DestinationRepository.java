package com.travel.tour.repository;

import com.travel.tour.entity.DestinationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface DestinationRepository extends JpaRepository<DestinationEntity, UUID> {

    List<DestinationEntity> findByIdIn(Collection<UUID> ids);

    @Query("SELECT d.id, COUNT(DISTINCT t.id) FROM TourEntity t JOIN t.destinations d " +
            "WHERE t.status = com.travel.tour.constant.TourStatus.PUBLISHED GROUP BY d.id")
    List<Object[]> countPublishedToursByDestination();
}
