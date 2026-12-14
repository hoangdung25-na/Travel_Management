package com.travel.tour.mapper;

import com.travel.tour.constant.TourStatus;
import com.travel.tour.dto.CreateTourRequest;
import com.travel.tour.entity.TourEntity;
import com.travel.tour.entity.TourScheduleEntity;
import com.travel.tour.viewmodel.TourDetailVm;
import com.travel.tour.viewmodel.TourVm;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

@Mapper(componentModel = "spring", imports = { TourStatus.class }, uses = { DestinationMapper.class,
        ItineraryMapper.class, TourScheduleMapper.class, TourImageMapper.class })
public interface TourMapper {

    @Mapping(target = "tourId", source = "id")
    @Mapping(target = "minPrice", source = "schedules", qualifiedByName = "calculateMinPrice")
    @Mapping(target = "availableSeats", source = "schedules", qualifiedByName = "calculateTotalAvailableSeats")
    @Mapping(target = "imageUrl", source = "tour", qualifiedByName = "resolveImageUrl")
    @Mapping(target = "destinationCity", source = "tour", qualifiedByName = "resolveDestinationCity")
    @Mapping(target = "destinationCountry", source = "tour", qualifiedByName = "resolveDestinationCountry")
    @Mapping(target = "duration", source = "duration")
    @Mapping(target = "departureLocation", source = "tour", qualifiedByName = "resolveDepartureLocation")
    @Mapping(target = "transportation", source = "tour", qualifiedByName = "resolveTransportation")
    @Mapping(target = "hotelName", source = "tour", qualifiedByName = "resolveHotelName")
    @Mapping(target = "hotelStarRating", source = "tour", qualifiedByName = "resolveHotelStarRating")
    @Mapping(target = "pickupLocation", source = "tour", qualifiedByName = "resolvePickupLocation")
    @Mapping(target = "dropoffLocation", source = "tour", qualifiedByName = "resolveDropoffLocation")
    @Mapping(target = "upcomingDepartureDates", source = "schedules", qualifiedByName = "resolveUpcomingDepartureDates")
    TourVm toTourVm(TourEntity tour);

    @Mapping(target = "tourId", source = "id")
    @Mapping(target = "imageUrl", source = "tour", qualifiedByName = "resolveImageUrl")
    @Mapping(target = "duration", source = "duration")
    @Mapping(target = "departureLocation", source = "tour", qualifiedByName = "resolveDepartureLocation")
    @Mapping(target = "transportation", source = "tour", qualifiedByName = "resolveTransportation")
    @Mapping(target = "hotelName", source = "tour", qualifiedByName = "resolveHotelName")
    @Mapping(target = "hotelStarRating", source = "tour", qualifiedByName = "resolveHotelStarRating")
    @Mapping(target = "pickupLocation", source = "tour", qualifiedByName = "resolvePickupLocation")
    @Mapping(target = "dropoffLocation", source = "tour", qualifiedByName = "resolveDropoffLocation")
    @Mapping(target = "mapLocation", source = "tour", qualifiedByName = "resolveMapLocation")
    @Mapping(target = "includedServices", source = "tour", qualifiedByName = "resolveIncludedServices")
    @Mapping(target = "excludedServices", source = "tour", qualifiedByName = "resolveExcludedServices")
    TourDetailVm toTourDetailVm(TourEntity tour);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "schedules", ignore = true)
    @Mapping(target = "destinations", ignore = true)
    @Mapping(target = "images", ignore = true)
    @Mapping(target = "includedServices", ignore = true)
    @Mapping(target = "excludedServices", ignore = true)
    @Mapping(target = "status", source = "status", defaultExpression = "java(TourStatus.PUBLISHED)")
    TourEntity toEntity(CreateTourRequest request);

    @Named("resolveImageUrl")
    default String resolveImageUrl(TourEntity tour) {
        if (tour == null) {
            return null;
        }
        if (tour.getImageUrl() != null && !tour.getImageUrl().trim().isEmpty()) {
            return tour.getImageUrl().trim();
        }
        if (tour.getImages() != null && !tour.getImages().isEmpty()) {
            for (var img : tour.getImages()) {
                if (img != null && Boolean.TRUE.equals(img.getIsPrimary())
                        && img.getImageUrl() != null && !img.getImageUrl().trim().isEmpty()) {
                    return img.getImageUrl().trim();
                }
            }
            for (var img : tour.getImages()) {
                if (img != null && img.getImageUrl() != null && !img.getImageUrl().trim().isEmpty()) {
                    return img.getImageUrl().trim();
                }
            }
        }
        if (tour.getDestinations() != null && !tour.getDestinations().isEmpty()) {
            for (var dest : tour.getDestinations()) {
                if (dest != null && dest.getImageUrl() != null && !dest.getImageUrl().trim().isEmpty()) {
                    return dest.getImageUrl().trim();
                }
            }
        }
        return null;
    }

    @Named("resolveDestinationCity")
    default String resolveDestinationCity(TourEntity tour) {
        if (tour == null || tour.getDestinations() == null || tour.getDestinations().isEmpty()) {
            return null;
        }
        for (var dest : tour.getDestinations()) {
            if (dest != null && dest.getCity() != null && !dest.getCity().trim().isEmpty()) {
                return dest.getCity().trim();
            }
        }
        return null;
    }

    @Named("resolveDestinationCountry")
    default String resolveDestinationCountry(TourEntity tour) {
        if (tour == null || tour.getDestinations() == null || tour.getDestinations().isEmpty()) {
            return null;
        }
        for (var dest : tour.getDestinations()) {
            if (dest != null && dest.getCountry() != null && !dest.getCountry().trim().isEmpty()) {
                return dest.getCountry().trim();
            }
        }
        return null;
    }

    @Named("resolveUpcomingDepartureDates")
    default List<OffsetDateTime> resolveUpcomingDepartureDates(List<TourScheduleEntity> schedules) {
        if (schedules == null || schedules.isEmpty()) {
            return List.of();
        }
        OffsetDateTime now = OffsetDateTime.now();
        return schedules.stream()
                .filter(Objects::nonNull)
                .map(TourScheduleEntity::getDepartureTime)
                .filter(dt -> dt != null && dt.isAfter(now))
                .sorted()
                .distinct()
                .limit(3)
                .toList();
    }

    /**
     * Chỉ tính giá thấp nhất từ các lịch khởi hành trong tương lai (departureTime > now).
     * Trả về null nếu tour chưa có lịch khởi hành sắp tới.
     */
    @Named("calculateMinPrice")
    default BigDecimal calculateMinPrice(List<TourScheduleEntity> schedules) {
        if (schedules == null || schedules.isEmpty()) {
            return null;
        }
        OffsetDateTime now = OffsetDateTime.now();
        return schedules.stream()
                .filter(Objects::nonNull)
                .filter(s -> s.getDepartureTime() != null && s.getDepartureTime().isAfter(now))
                .map(TourScheduleEntity::getPriceAdult)
                .filter(Objects::nonNull)
                .min(BigDecimal::compareTo)
                .orElse(null);
    }

    /**
     * Chỉ cộng số chỗ còn trống từ các lịch khởi hành trong tương lai (departureTime > now).
     */
    @Named("calculateTotalAvailableSeats")
    default Integer calculateTotalAvailableSeats(List<TourScheduleEntity> schedules) {
        if (schedules == null || schedules.isEmpty()) {
            return 0;
        }
        OffsetDateTime now = OffsetDateTime.now();
        return schedules.stream()
                .filter(Objects::nonNull)
                .filter(s -> s.getDepartureTime() != null && s.getDepartureTime().isAfter(now))
                .mapToInt(s -> s.getAvailableSeats() != null ? s.getAvailableSeats() : 0)
                .sum();
    }

    @Named("resolveDepartureLocation")
    default String resolveDepartureLocation(TourEntity tour) {
        return resolveDepartureLocationStatic(tour);
    }

    @Named("resolveTransportation")
    default String resolveTransportation(TourEntity tour) {
        return resolveTransportationStatic(tour);
    }

    @Named("resolveHotelName")
    default String resolveHotelName(TourEntity tour) {
        return resolveHotelNameStatic(tour);
    }

    @Named("resolveHotelStarRating")
    default Integer resolveHotelStarRating(TourEntity tour) {
        return resolveHotelStarRatingStatic(tour);
    }

    @Named("resolvePickupLocation")
    default String resolvePickupLocation(TourEntity tour) {
        return resolvePickupLocationStatic(tour);
    }

    @Named("resolveDropoffLocation")
    default String resolveDropoffLocation(TourEntity tour) {
        return resolveDropoffLocationStatic(tour);
    }

    @Named("resolveMapLocation")
    default String resolveMapLocation(TourEntity tour) {
        return resolveMapLocationStatic(tour);
    }

    @Named("resolveIncludedServices")
    default List<String> resolveIncludedServices(TourEntity tour) {
        return resolveIncludedServicesStatic(tour);
    }

    @Named("resolveExcludedServices")
    default List<String> resolveExcludedServices(TourEntity tour) {
        return resolveExcludedServicesStatic(tour);
    }

    static String resolveDepartureLocationStatic(TourEntity tour) {
        return tour == null ? null : trimToNull(tour.getDepartureLocation());
    }

    static String resolveTransportationStatic(TourEntity tour) {
        return tour == null ? null : trimToNull(tour.getTransportation());
    }

    static String resolveHotelNameStatic(TourEntity tour) {
        return tour == null ? null : trimToNull(tour.getHotelName());
    }

    static Integer resolveHotelStarRatingStatic(TourEntity tour) {
        if (tour == null || tour.getHotelStarRating() == null || tour.getHotelStarRating() <= 0) {
            return null;
        }
        return tour.getHotelStarRating();
    }

    static String resolvePickupLocationStatic(TourEntity tour) {
        return tour == null ? null : trimToNull(tour.getPickupLocation());
    }

    static String resolveDropoffLocationStatic(TourEntity tour) {
        return tour == null ? null : trimToNull(tour.getDropoffLocation());
    }

    static String resolveMapLocationStatic(TourEntity tour) {
        if (tour == null) {
            return null;
        }
        String explicit = trimToNull(tour.getMapLocation());
        if (explicit != null) {
            return explicit;
        }
        if (tour.getDestinations() != null) {
            for (var dest : tour.getDestinations()) {
                if (dest != null && dest.getName() != null && !dest.getName().isBlank()) {
                    String city = (dest.getCity() != null && !dest.getCity().isBlank())
                            ? ", " + dest.getCity().trim()
                            : "";
                    String country = (dest.getCountry() != null && !dest.getCountry().isBlank())
                            ? ", " + dest.getCountry().trim()
                            : "";
                    return dest.getName().trim() + city + country;
                }
            }
        }
        return null;
    }

    static List<String> resolveIncludedServicesStatic(TourEntity tour) {
        if (tour == null) {
            return List.of();
        }
        return splitLines(tour.getIncludedServices());
    }

    static List<String> resolveExcludedServicesStatic(TourEntity tour) {
        if (tour == null) {
            return List.of();
        }
        return splitLines(tour.getExcludedServices());
    }

    static String trimToNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim();
    }

    static List<String> splitLines(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split("\\r?\\n"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    static String joinLines(List<String> items) {
        if (items == null || items.isEmpty()) {
            return null;
        }
        List<String> cleaned = items.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        return cleaned.isEmpty() ? null : String.join("\n", cleaned);
    }
}
