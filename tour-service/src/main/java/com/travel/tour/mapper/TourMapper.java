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
import java.util.List;
import java.util.Objects;

@Mapper(
        componentModel = "spring",
        imports = {TourStatus.class},
        uses = {DestinationMapper.class, ItineraryMapper.class, TourScheduleMapper.class, TourImageMapper.class}
)
public interface TourMapper {

    @Mapping(target = "tourId", source = "id")
    @Mapping(target = "minPrice", source = "schedules", qualifiedByName = "calculateMinPrice")
    @Mapping(target = "availableSeats", source = "schedules", qualifiedByName = "calculateTotalAvailableSeats")
    @Mapping(target = "imageUrl", source = "tour", qualifiedByName = "resolveImageUrl")
    @Mapping(target = "destinationCity", source = "tour", qualifiedByName = "resolveDestinationCity")
    @Mapping(target = "duration", source = "duration")
    @Mapping(target = "hotelName", source = "tour", qualifiedByName = "resolveHotelName")
    @Mapping(target = "hotelStarRating", source = "tour", qualifiedByName = "resolveHotelStarRating")
    @Mapping(target = "pickupLocation", source = "tour", qualifiedByName = "resolvePickupLocation")
    @Mapping(target = "dropoffLocation", source = "tour", qualifiedByName = "resolveDropoffLocation")
    TourVm toTourVm(TourEntity tour);

    @Mapping(target = "tourId", source = "id")
    @Mapping(target = "imageUrl", source = "tour", qualifiedByName = "resolveImageUrl")
    @Mapping(target = "duration", source = "duration")
    @Mapping(target = "hotelName", source = "tour", qualifiedByName = "resolveHotelName")
    @Mapping(target = "hotelStarRating", source = "tour", qualifiedByName = "resolveHotelStarRating")
    @Mapping(target = "pickupLocation", source = "tour", qualifiedByName = "resolvePickupLocation")
    @Mapping(target = "dropoffLocation", source = "tour", qualifiedByName = "resolveDropoffLocation")
    @Mapping(target = "mapLocation", source = "tour", qualifiedByName = "resolveMapLocation")
    TourDetailVm toTourDetailVm(TourEntity tour);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "schedules", ignore = true)
    @Mapping(target = "destinations", ignore = true)
    @Mapping(target = "images", ignore = true)
    @Mapping(target = "status", source = "status", defaultExpression = "java(TourStatus.PUBLISHED)")
    TourEntity toEntity(CreateTourRequest request);

    @Named("resolveImageUrl")
    default String resolveImageUrl(TourEntity tour) {
        if (tour == null) {
            return null;
        }
        if (tour.getImageUrl() != null && !tour.getImageUrl().trim().isEmpty()) {
            return tour.getImageUrl();
        }
        if (tour.getImages() != null && !tour.getImages().isEmpty()) {
            // First check if an image is explicitly marked primary
            for (var img : tour.getImages()) {
                if (img != null && Boolean.TRUE.equals(img.getIsPrimary()) && img.getImageUrl() != null && !img.getImageUrl().trim().isEmpty()) {
                    return img.getImageUrl();
                }
            }
            // Otherwise use the first available image
            for (var img : tour.getImages()) {
                if (img != null && img.getImageUrl() != null && !img.getImageUrl().trim().isEmpty()) {
                    return img.getImageUrl();
                }
            }
        }
        if (tour.getDestinations() != null && !tour.getDestinations().isEmpty()) {
            for (var dest : tour.getDestinations()) {
                if (dest != null && dest.getImageUrl() != null && !dest.getImageUrl().trim().isEmpty()) {
                    return dest.getImageUrl();
                }
            }
        }
        return null;
    }

    @Named("resolveDestinationCity")
    default String resolveDestinationCity(TourEntity tour) {
        if (tour == null || tour.getDestinations() == null || tour.getDestinations().isEmpty()) {
            return "Việt Nam";
        }
        for (var dest : tour.getDestinations()) {
            if (dest != null && dest.getCity() != null && !dest.getCity().trim().isEmpty()) {
                return dest.getCity();
            }
        }
        return "Việt Nam";
    }

    @Named("calculateMinPrice")
    default BigDecimal calculateMinPrice(List<TourScheduleEntity> schedules) {
        if (schedules == null || schedules.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return schedules.stream()
                .map(TourScheduleEntity::getPriceAdult)
                .filter(Objects::nonNull)
                .min(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);
    }

    @Named("calculateTotalAvailableSeats")
    default Integer calculateTotalAvailableSeats(List<TourScheduleEntity> schedules) {
        if (schedules == null || schedules.isEmpty()) {
            return 0;
        }
        return schedules.stream()
                .mapToInt(s -> s.getAvailableSeats() != null ? s.getAvailableSeats() : 0)
                .sum();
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

    static String resolveCityOrTitleContext(TourEntity tour) {
        if (tour == null) return "";
        StringBuilder sb = new StringBuilder();
        if (tour.getTitle() != null) sb.append(tour.getTitle()).append(" ");
        if (tour.getDestinations() != null) {
            for (var d : tour.getDestinations()) {
                if (d != null) {
                    if (d.getCity() != null) sb.append(d.getCity()).append(" ");
                    if (d.getName() != null) sb.append(d.getName()).append(" ");
                }
            }
        }
        return sb.toString().toLowerCase();
    }

    static String resolveHotelNameStatic(TourEntity tour) {
        if (tour == null) return "Khách sạn 4 Sao Trung Tâm";
        if (tour.getHotelName() != null && !tour.getHotelName().isBlank()) {
            return tour.getHotelName().trim();
        }
        String ctx = resolveCityOrTitleContext(tour);
        if (ctx.contains("đà nẵng") || ctx.contains("hội an") || ctx.contains("bà nà")) {
            return "Khách sạn Mường Thanh Luxury Đà Nẵng 4 Sao (Ven biển Mỹ Khê)";
        }
        if (ctx.contains("phú quốc") || ctx.contains("hòn thơm")) {
            return "VinOasis & Seashells Phú Quốc Resort 5 Sao (Sát biển)";
        }
        if (ctx.contains("hà giang") || ctx.contains("mã pí lèng") || ctx.contains("đồng văn")) {
            return "Phoenix Hotel Hà Giang 4 Sao & Homestay Phố Cổ Đồng Văn";
        }
        if (ctx.contains("nha trang")) {
            return "Khách sạn Novotel Nha Trang 4 Sao (Đường Trần Phú)";
        }
        if (ctx.contains("hạ long") || ctx.contains("quảng ninh")) {
            return "Du Thuyền 5 Sao Ambassador / Khách sạn Wyndham Legend Hạ Long";
        }
        if (ctx.contains("sa pa") || ctx.contains("sapa") || ctx.contains("fansipan") || ctx.contains("lào cai")) {
            return "Khách sạn Pistachio Sapa Hotel 4 Sao (View Thung lũng Mường Hoa)";
        }
        if (ctx.contains("nghệ an") || ctx.contains("cửa lò") || ctx.contains("vinh")) {
            return "Khách sạn Mường Thanh Grand Cửa Lò 4 Sao (Mặt biển Bình Minh)";
        }
        if (ctx.contains("đà lạt") || ctx.contains("lâm đồng")) {
            return "Khách sạn Golf Valley Đà Lạt 4 Sao (Trung tâm chợ Đà Lạt)";
        }
        if (ctx.contains("huế")) {
            return "Khách sạn Imperial Huế 5 Sao (Ven sông Hương)";
        }
        return "Khách sạn & Resort Tiêu Chuẩn 4 Sao Trung Tâm";
    }

    static Integer resolveHotelStarRatingStatic(TourEntity tour) {
        if (tour == null) return 4;
        if (tour.getHotelStarRating() != null && tour.getHotelStarRating() > 0) {
            return tour.getHotelStarRating();
        }
        String ctx = resolveCityOrTitleContext(tour);
        if (ctx.contains("5 sao") || ctx.contains("du thuyền") || ctx.contains("phú quốc")) {
            return 5;
        }
        return 4;
    }

    static String resolvePickupLocationStatic(TourEntity tour) {
        if (tour == null) return "Đón tại Sân bay / Trung tâm Thành phố (07:30)";
        if (tour.getPickupLocation() != null && !tour.getPickupLocation().isBlank()) {
            return tour.getPickupLocation().trim();
        }
        String ctx = resolveCityOrTitleContext(tour);
        if (ctx.contains("đà nẵng") || ctx.contains("hội an") || ctx.contains("bà nà")) {
            return "Sân bay Quốc tế Đà Nẵng / Ga Đà Nẵng hoặc Khách sạn trung tâm TP. Đà Nẵng (07:30)";
        }
        if (ctx.contains("phú quốc") || ctx.contains("hòn thơm")) {
            return "Sân bay Quốc tế Phú Quốc / Bến tàu Phú Quốc hoặc Resort thị trấn Dương Đông (08:00)";
        }
        if (ctx.contains("hà giang") || ctx.contains("mã pí lèng")) {
            return "Nhà Hát Lớn Hà Nội (Số 1 Tràng Tiền) / Sân bay Nội Bài hoặc Bến xe TP. Hà Giang (06:30)";
        }
        if (ctx.contains("nha trang")) {
            return "Sân bay Quốc tế Cam Ranh hoặc Trung tâm Quảng trường 2/4 TP. Nha Trang (07:30)";
        }
        if (ctx.contains("hạ long") || ctx.contains("quảng ninh")) {
            return "Nhà Hát Lớn Hà Nội (07:30) hoặc Cảng Tàu Khách Quốc Tế Tuần Châu - Hạ Long (11:30)";
        }
        if (ctx.contains("sa pa") || ctx.contains("sapa") || ctx.contains("fansipan")) {
            return "Nhà Hát Lớn Hà Nội / Sân bay Nội Bài (06:30) hoặc Nhà Thờ Đá Trung tâm Thị xã Sa Pa";
        }
        if (ctx.contains("nghệ an") || ctx.contains("cửa lò") || ctx.contains("vinh")) {
            return "Sân bay Vinh / Ga Vinh hoặc Quảng trường Hồ Chí Minh - TP. Vinh, Nghệ An (07:30)";
        }
        if (ctx.contains("đà lạt")) {
            return "Sân bay Liên Khương hoặc Quảng trường Lâm Viên - Trung tâm TP. Đà Lạt (07:30)";
        }
        return "Sân bay / Nhà ga trung tâm hoặc Điểm hẹn Văn phòng Lữ hành (07:30)";
    }

    static String resolveDropoffLocationStatic(TourEntity tour) {
        if (tour == null) return "Trả khách tại Sân bay / Điểm đón ban đầu";
        if (tour.getDropoffLocation() != null && !tour.getDropoffLocation().isBlank()) {
            return tour.getDropoffLocation().trim();
        }
        String ctx = resolveCityOrTitleContext(tour);
        if (ctx.contains("đà nẵng") || ctx.contains("hội an")) {
            return "Sân bay Quốc tế Đà Nẵng / Ga Đà Nẵng hoặc điểm hẹn ban đầu tại TP. Đà Nẵng";
        }
        if (ctx.contains("phú quốc")) {
            return "Sân bay Quốc tế Phú Quốc / Bến tàu Phú Quốc";
        }
        if (ctx.contains("hà giang") || ctx.contains("sa pa") || ctx.contains("sapa")) {
            return "Nhà Hát Lớn Hà Nội / Sân bay Quốc tế Nội Bài";
        }
        if (ctx.contains("nha trang")) {
            return "Sân bay Quốc tế Cam Ranh hoặc Khách sạn trung tâm TP. Nha Trang";
        }
        if (ctx.contains("hạ long")) {
            return "Cảng Tàu Khách Quốc Tế Tuần Châu - Hạ Long hoặc Nhà Hát Lớn Hà Nội";
        }
        if (ctx.contains("nghệ an") || ctx.contains("cửa lò")) {
            return "Sân bay Vinh / Ga Vinh hoặc Khách sạn trung tâm TP. Vinh, Nghệ An";
        }
        return "Sân bay / Nhà ga trung tâm hoặc Điểm đón ban đầu theo yêu cầu";
    }

    static String resolveMapLocationStatic(TourEntity tour) {
        if (tour == null) return "Việt Nam";
        if (tour.getMapLocation() != null && !tour.getMapLocation().isBlank()) {
            return tour.getMapLocation().trim();
        }
        if (tour.getDestinations() != null) {
            for (var dest : tour.getDestinations()) {
                if (dest != null && dest.getName() != null && !dest.getName().isBlank()) {
                    String city = (dest.getCity() != null && !dest.getCity().isBlank()) ? ", " + dest.getCity() : "";
                    return dest.getName().trim() + city + ", Việt Nam";
                }
            }
        }
        String ctx = resolveCityOrTitleContext(tour);
        if (ctx.contains("đà nẵng")) return "Cầu Rồng, Đà Nẵng, Việt Nam";
        if (ctx.contains("phú quốc")) return "Dương Đông, Phú Quốc, Kiên Giang, Việt Nam";
        if (ctx.contains("hà giang")) return "Đèo Mã Pí Lèng, Hà Giang, Việt Nam";
        if (ctx.contains("nha trang")) return "Tháp Trầm Hương, Trần Phú, Nha Trang, Việt Nam";
        if (ctx.contains("hạ long")) return "Vịnh Hạ Long, Quảng Ninh, Việt Nam";
        if (ctx.contains("sa pa") || ctx.contains("sapa")) return "Nhà Thờ Đá Sapa, Lào Cai, Việt Nam";
        if (ctx.contains("cửa lò") || ctx.contains("nghệ an")) return "Biển Cửa Lò, Nghệ An, Việt Nam";
        return tour.getTitle() != null ? tour.getTitle() : "Việt Nam";
    }
}


