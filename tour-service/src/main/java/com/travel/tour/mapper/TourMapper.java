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
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Mapper(componentModel = "spring", imports = { TourStatus.class }, uses = { DestinationMapper.class,
        ItineraryMapper.class, TourScheduleMapper.class, TourImageMapper.class })
public interface TourMapper {

    Pattern TITLE_ORIGIN_PATTERN = Pattern.compile(
            "(?:^|:\\s*)(?:Tour\\s+)?(Hà Nội|TP\\.?\\s*Hồ Chí Minh|TP\\.?\\s*HCM|Hồ Chí Minh|Sài Gòn|Đà Nẵng|Hải Phòng|Cần Thơ)\\s*[-–→]",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    @Mapping(target = "tourId", source = "id")
    @Mapping(target = "minPrice", source = "schedules", qualifiedByName = "calculateMinPrice")
    @Mapping(target = "availableSeats", source = "schedules", qualifiedByName = "calculateTotalAvailableSeats")
    @Mapping(target = "imageUrl", source = "tour", qualifiedByName = "resolveImageUrl")
    @Mapping(target = "destinationCity", source = "tour", qualifiedByName = "resolveDestinationCity")
    @Mapping(target = "duration", source = "duration")
    @Mapping(target = "departureLocation", source = "tour", qualifiedByName = "resolveDepartureLocation")
    @Mapping(target = "transportation", source = "tour", qualifiedByName = "resolveTransportation")
    @Mapping(target = "hotelName", source = "tour", qualifiedByName = "resolveHotelName")
    @Mapping(target = "hotelStarRating", source = "tour", qualifiedByName = "resolveHotelStarRating")
    @Mapping(target = "pickupLocation", source = "tour", qualifiedByName = "resolvePickupLocation")
    @Mapping(target = "dropoffLocation", source = "tour", qualifiedByName = "resolveDropoffLocation")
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
        if (tour == null)
            return null;
        if (tour.getImageUrl() != null && !tour.getImageUrl().trim().isEmpty()) {
            return tour.getImageUrl();
        }
        if (tour.getImages() != null && !tour.getImages().isEmpty()) {
            for (var img : tour.getImages()) {
                if (img != null && Boolean.TRUE.equals(img.getIsPrimary())
                        && img.getImageUrl() != null && !img.getImageUrl().trim().isEmpty()) {
                    return img.getImageUrl();
                }
            }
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

    static String resolveCityOrTitleContext(TourEntity tour) {
        if (tour == null)
            return "";
        StringBuilder sb = new StringBuilder();
        if (tour.getTitle() != null)
            sb.append(tour.getTitle()).append(" ");
        if (tour.getDescription() != null)
            sb.append(tour.getDescription()).append(" ");
        if (tour.getDestinations() != null) {
            for (var d : tour.getDestinations()) {
                if (d != null) {
                    if (d.getCity() != null)
                        sb.append(d.getCity()).append(" ");
                    if (d.getName() != null)
                        sb.append(d.getName()).append(" ");
                }
            }
        }
        return sb.toString().toLowerCase();
    }

    static String resolveDepartureLocationStatic(TourEntity tour) {
        if (tour == null)
            return "TP. Hồ Chí Minh";
        if (tour.getDepartureLocation() != null && !tour.getDepartureLocation().isBlank()) {
            return tour.getDepartureLocation().trim();
        }
        if (tour.getTitle() != null) {
            Matcher matcher = TITLE_ORIGIN_PATTERN.matcher(tour.getTitle());
            if (matcher.find()) {
                String raw = matcher.group(1).trim().toLowerCase();
                if (raw.contains("hà nội"))
                    return "Hà Nội";
                if (raw.contains("hồ chí minh") || raw.contains("hcm") || raw.contains("sài gòn"))
                    return "TP. Hồ Chí Minh";
                if (raw.contains("đà nẵng"))
                    return "Đà Nẵng";
                if (raw.contains("hải phòng"))
                    return "Hải Phòng";
                if (raw.contains("cần thơ"))
                    return "Cần Thơ";
            }
        }
        String ctx = resolveCityOrTitleContext(tour);
        if (ctx.contains("hà giang") || ctx.contains("sa pa") || ctx.contains("sapa") || ctx.contains("hạ long")) {
            return "Hà Nội";
        }
        if (ctx.contains("đà nẵng") || ctx.contains("hội an") || ctx.contains("bà nà")) {
            return "Đà Nẵng";
        }
        if (ctx.contains("phú quốc") || ctx.contains("côn đảo") || ctx.contains("miền tây")) {
            return "TP. Hồ Chí Minh";
        }
        if (ctx.contains("nha trang")) {
            return "Nha Trang";
        }
        if (ctx.contains("đà lạt")) {
            return "TP. Hồ Chí Minh";
        }
        return "Hà Nội";
    }

    static String resolveTransportationStatic(TourEntity tour) {
        if (tour == null)
            return "Xe du lịch đời mới";
        if (tour.getTransportation() != null && !tour.getTransportation().isBlank()) {
            return tour.getTransportation().trim();
        }
        String ctx = resolveCityOrTitleContext(tour);
        if (ctx.contains("singapore airlines") && ctx.contains("malaysia airlines")) {
            return "Singapore Airlines & Malaysia Airlines";
        }
        if (ctx.contains("vietnam airlines")) {
            return "Vietnam Airlines";
        }
        if (ctx.contains("hàng không thẩm quyến")) {
            return "Hàng Không Thẩm Quyến";
        }
        if (ctx.contains("west air")) {
            return "West Air";
        }
        if (ctx.contains("vietjet")) {
            return "Vietjet Air";
        }
        if (ctx.contains("bamboo airways")) {
            return "Bamboo Airways";
        }
        if (ctx.contains("singapore airlines")) {
            return "Singapore Airlines";
        }
        if (ctx.contains("máy bay") || ctx.contains("chặng bay")) {
            return "Máy bay & Xe du lịch đời mới";
        }
        if (ctx.contains("du thuyền")) {
            return "Du thuyền & Xe du lịch đời mới";
        }
        return "Xe du lịch đời mới";
    }

    static boolean isAirTransportation(String transportation) {
        if (transportation == null)
            return false;
        String lower = transportation.toLowerCase();
        return lower.contains("airlines") || lower.contains("air") || lower.contains("hàng không")
                || lower.contains("máy bay");
    }

    static String resolveHotelNameStatic(TourEntity tour) {
        if (tour == null)
            return "Khách sạn 4 Sao Trung Tâm";
        if (tour.getHotelName() != null && !tour.getHotelName().isBlank()) {
            return tour.getHotelName().trim();
        }
        String ctx = resolveCityOrTitleContext(tour);
        if (ctx.contains("tokyo") || ctx.contains("nhật bản")) {
            return "Hệ thống Khách sạn 4 Sao Trung Tâm Tokyo - Phú Sĩ - Osaka";
        }
        if (ctx.contains("thượng hải") || ctx.contains("bắc kinh")) {
            return "Hệ thống Khách sạn 4 Sao Địa Phương Thượng Hải - Bắc Kinh";
        }
        if (ctx.contains("singapore") && ctx.contains("malaysia")) {
            return "Hệ thống Khách sạn 4 Sao Trung Tâm Singapore & Kuala Lumpur";
        }
        if (ctx.contains("trùng khánh") || ctx.contains("thẩm quyến") || ctx.contains("quảng châu")) {
            return "Khách sạn Tiêu Chuẩn 4 Sao Trung Tâm Địa Phương";
        }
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
        if (ctx.contains("quy nhơn") || ctx.contains("phú yên")) {
            return "Khách sạn Fleur De Lys Quy Nhơn 4 Sao (Mặt biển Nguyễn Huệ)";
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
        if (tour == null)
            return 4;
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
        if (tour == null)
            return "Đón tại Sân bay / Trung tâm Thành phố (07:30)";
        if (tour.getPickupLocation() != null && !tour.getPickupLocation().isBlank()) {
            return tour.getPickupLocation().trim();
        }

        String departure = resolveDepartureLocationStatic(tour);
        String transport = resolveTransportationStatic(tour);
        boolean byAir = isAirTransportation(transport);

        if ("Hà Nội".equalsIgnoreCase(departure)) {
            if (byAir) {
                return "Rạp Xiếc Trung Ương (67 Trần Nhân Tông, Hà Nội) hoặc Ga đi Sân bay Quốc tế Nội Bài (05:30)";
            }
            return "Nhà Hát Lớn Hà Nội (Số 1 Tràng Tiền) / Sân bay Nội Bài (06:30)";
        }
        if ("TP. Hồ Chí Minh".equalsIgnoreCase(departure)) {
            if (byAir) {
                return "Ga đi Sân bay Quốc tế Tân Sơn Nhất - TP. Hồ Chí Minh (Trước giờ bay 2 tiếng)";
            }
            return "Văn phòng Lữ hành Trung tâm Quận 1 / Quận 3 - TP. Hồ Chí Minh (06:00)";
        }
        if ("Đà Nẵng".equalsIgnoreCase(departure)) {
            return "Sân bay Quốc tế Đà Nẵng / Ga Đà Nẵng hoặc Khách sạn trung tâm TP. Đà Nẵng (07:30)";
        }
        if ("Nha Trang".equalsIgnoreCase(departure)) {
            return "Sân bay Quốc tế Cam Ranh hoặc Quảng trường 2/4 TP. Nha Trang (07:30)";
        }

        return "Điểm hẹn trung tâm " + departure + " hoặc Sân bay khởi hành (07:00)";
    }

    static String resolveDropoffLocationStatic(TourEntity tour) {
        if (tour == null)
            return "Trả khách tại Sân bay / Điểm đón ban đầu";
        if (tour.getDropoffLocation() != null && !tour.getDropoffLocation().isBlank()) {
            return tour.getDropoffLocation().trim();
        }

        String departure = resolveDepartureLocationStatic(tour);
        String transport = resolveTransportationStatic(tour);
        boolean byAir = isAirTransportation(transport);

        if ("Hà Nội".equalsIgnoreCase(departure)) {
            return byAir
                    ? "Sân bay Quốc tế Nội Bài & Điểm hẹn trung tâm TP. Hà Nội"
                    : "Nhà Hát Lớn Hà Nội / Điểm đón ban đầu tại Hà Nội";
        }
        if ("TP. Hồ Chí Minh".equalsIgnoreCase(departure)) {
            return byAir
                    ? "Sân bay Quốc tế Tân Sơn Nhất - TP. Hồ Chí Minh"
                    : "Điểm hẹn ban đầu trung tâm TP. Hồ Chí Minh";
        }
        if ("Đà Nẵng".equalsIgnoreCase(departure)) {
            return "Sân bay Quốc tế Đà Nẵng / Ga Đà Nẵng hoặc điểm hẹn ban đầu tại TP. Đà Nẵng";
        }
        return "Sân bay / Điểm hẹn ban đầu tại " + departure;
    }

    static String resolveMapLocationStatic(TourEntity tour) {
        if (tour == null)
            return "Việt Nam";
        if (tour.getMapLocation() != null && !tour.getMapLocation().isBlank()) {
            return tour.getMapLocation().trim();
        }
        if (tour.getDestinations() != null) {
            for (var dest : tour.getDestinations()) {
                if (dest != null && dest.getName() != null && !dest.getName().isBlank()) {
                    String country = (dest.getCountry() != null && !dest.getCountry().isBlank())
                            ? ", " + dest.getCountry()
                            : ", Việt Nam";
                    String city = (dest.getCity() != null && !dest.getCity().isBlank()) ? ", " + dest.getCity() : "";
                    return dest.getName().trim() + city + country;
                }
            }
        }
        String ctx = resolveCityOrTitleContext(tour);
        if (ctx.contains("đà nẵng"))
            return "Cầu Rồng, Đà Nẵng, Việt Nam";
        if (ctx.contains("phú quốc"))
            return "Dương Đông, Phú Quốc, Kiên Giang, Việt Nam";
        if (ctx.contains("hà giang"))
            return "Đèo Mã Pí Lèng, Hà Giang, Việt Nam";
        if (ctx.contains("nha trang"))
            return "Tháp Trầm Hương, Trần Phú, Nha Trang, Việt Nam";
        if (ctx.contains("hạ long"))
            return "Vịnh Hạ Long, Quảng Ninh, Việt Nam";
        if (ctx.contains("sa pa") || ctx.contains("sapa"))
            return "Nhà Thờ Đá Sapa, Lào Cai, Việt Nam";
        return tour.getTitle() != null ? tour.getTitle() : "Việt Nam";
    }

    static List<String> resolveIncludedServicesStatic(TourEntity tour) {
        if (tour != null && tour.getIncludedServices() != null && !tour.getIncludedServices().isBlank()) {
            return splitLines(tour.getIncludedServices());
        }
        String transport = resolveTransportationStatic(tour);
        if (isAirTransportation(transport)) {
            return List.of(
                    "Vé máy bay khứ hồi " + transport + " (bao gồm hành lý xách tay & ký gửi theo tiêu chuẩn đoàn)",
                    "Xe du lịch đời mới máy lạnh đưa đón tham quan suốt hành trình",
                    "Khách sạn tiêu chuẩn " + resolveHotelStarRatingStatic(tour)
                            + " sao (2 khách/phòng, bao gồm buffet sáng)",
                    "Các bữa ăn chính theo chương trình & vé tham quan vào cửa lần 1",
                    "Hướng dẫn viên kinh nghiệm suốt tuyến & Bảo hiểm du lịch trọn gói");
        }
        return List.of(
                "Phương tiện vận chuyển: " + transport + " đưa đón suốt hành trình",
                "Lưu trú khách sạn tiêu chuẩn " + resolveHotelStarRatingStatic(tour)
                        + " sao tiện nghi (bao gồm ăn sáng)",
                "Các bữa ăn chính đặc sản địa phương theo lịch trình",
                "Vé tham quan các điểm có trong chương trình",
                "Hướng dẫn viên chuyên nghiệp & Bảo hiểm du lịch");
    }

    static List<String> resolveExcludedServicesStatic(TourEntity tour) {
        if (tour != null && tour.getExcludedServices() != null && !tour.getExcludedServices().isBlank()) {
            return splitLines(tour.getExcludedServices());
        }
        String transport = resolveTransportationStatic(tour);
        if (isAirTransportation(transport)) {
            return List.of(
                    "Phụ thu phòng đơn (nếu Quý khách có nhu cầu ngủ riêng 1 người/phòng)",
                    "Chi phí cá nhân, giặt ủi, đồ uống tự gọi trong các bữa ăn và tham quan ngoài chương trình",
                    "Tiền bồi dưỡng (tip) cho Hướng dẫn viên và lái xe địa phương (theo thông lệ đoàn)",
                    "Thuế GTGT (VAT) xuất hóa đơn theo quy định hiện hành");
        }
        return List.of(
                "Chi phí di chuyển cá nhân tự túc đến điểm hẹn khởi hành (" + resolveDepartureLocationStatic(tour)
                        + ")",
                "Phụ thu phòng đơn & chi phí vui chơi, ăn uống cá nhân ngoài chương trình",
                "Thuế GTGT (VAT) theo quy định hiện hành");
    }

    static List<String> splitLines(String raw) {
        if (raw == null || raw.isBlank())
            return List.of();
        return Arrays.stream(raw.split("\\r?\\n"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    static String joinLines(List<String> items) {
        if (items == null || items.isEmpty())
            return null;
        List<String> cleaned = items.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        return cleaned.isEmpty() ? null : String.join("\n", cleaned);
    }
}
