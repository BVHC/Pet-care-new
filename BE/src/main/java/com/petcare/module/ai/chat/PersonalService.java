package com.petcare.module.ai.chat;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.petcare.module.ai.dto.ChatActionLink;
import com.petcare.module.ai.dto.ChatProductCard;
import com.petcare.module.ai.dto.PetChoice;
import com.petcare.module.ai.dto.RecoGroup;
import com.petcare.module.ai.dto.RecommendationResponse;
import com.petcare.module.ai.dto.RecommendedItem;
import com.petcare.module.ai.dto.SafetyNote;
import com.petcare.module.ai.dto.SafetyNoteCode;
import com.petcare.module.ai.entity.ChatResult;
import com.petcare.module.ai.service.RecommendationService;
import com.petcare.module.ai.service.VaccinationSummaryService;
import com.petcare.module.appointment.api.AppointmentQueryApi;
import com.petcare.module.appointment.api.AppointmentQueryApi.UpcomingBooked;
import com.petcare.module.boarding.api.BoardingQueryApi;
import com.petcare.module.boarding.api.BoardingQueryApi.ActiveStayDetail;
import com.petcare.module.boarding.api.BoardingQueryApi.StayStatus;
import com.petcare.module.branch.api.BranchQueryApi;
import com.petcare.module.branch.api.BranchQueryApi.BranchSummary;
import com.petcare.module.catalog.api.CatalogQueryApi;
import com.petcare.module.catalog.api.CatalogQueryApi.ServiceInfo;
import com.petcare.module.customer.api.PetQueryApi.LivingPet;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.module.shop.api.OnlineOrderQueryApi;
import com.petcare.module.shop.api.OnlineOrderQueryApi.RecentOnlineOrder;
import com.petcare.module.shop.api.OnlineOrderStatus;

/**
 * Trả lời ý định cá nhân bằng dữ liệu thật từ CSDL, không qua LLM (BR-AI-27, docs/adr/0142).
 * Bao gồm: lịch hẹn sắp tới, lịch tiêm của thú, gợi ý sản phẩm theo thú, đặt chỗ lưu trú, đơn hàng online gần đây.
 */
@Service
public class PersonalService {

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter DATE_ONLY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final List<String> FOOD_QUERY_PHRASES = List.of("thức ăn", "hạt", "pate", "đồ ăn");
    private static final List<String> FOOD_TOKENS = List.of(
            "hat", "pate", "thuc an", "sup", "banh", "snack", "sua", "royal canin", "whiskas", "nutrience",
            "me-o", "pedigree", "ganador", "smartheart", "zenith", "hills", "purina", "ciao", "inaba",
            "dinh duong", "canin", "food");

    /** Kết quả cá nhân: {@code PERSONAL} hoặc {@code NEED_PET_CHOICE} (kèm {@code pets}). */
    public record Reply(ChatResult result, String answer, boolean bookingHint, List<PetChoice> pets,
                        List<ChatProductCard> recommendedProducts, ChatActionLink actionLink,
                        Long resolvedPetId, String petChoiceIntent) {

        public Reply(ChatResult result, String answer, boolean bookingHint, List<PetChoice> pets) {
            this(result, answer, bookingHint, pets, List.of(), null, null, null);
        }

        static Reply personal(String answer, boolean bookingHint) {
            return new Reply(ChatResult.PERSONAL, answer, bookingHint, List.of(), List.of(), null, null, null);
        }

        static Reply personal(String answer, boolean bookingHint, List<ChatProductCard> products,
                ChatActionLink actionLink, Long resolvedPetId) {
            return new Reply(ChatResult.PERSONAL, answer, bookingHint, List.of(),
                    products == null ? List.of() : List.copyOf(products), actionLink, resolvedPetId, null);
        }

        static Reply needPetChoice(List<LivingPet> choices) {
            return new Reply(ChatResult.NEED_PET_CHOICE, ChatTexts.NEED_PET_CHOICE, false,
                    choices.stream().map(pet -> new PetChoice(pet.petId(), pet.name())).toList(),
                    List.of(), null, null, PersonalIntent.VACCINATION_SCHEDULE.name());
        }

        static Reply needPetChoice(String question, List<LivingPet> choices, PersonalIntent intent) {
            return new Reply(ChatResult.NEED_PET_CHOICE, question, false,
                    choices.stream().map(pet -> new PetChoice(pet.petId(), pet.name())).toList(),
                    List.of(), null, null, intent.name());
        }
    }

    private final AppointmentQueryApi appointments;
    private final CatalogQueryApi catalog;
    private final BranchQueryApi branches;
    private final VaccinationSummaryService vaccinations;
    private final SystemConfigApi config;
    private final Clock clock;
    private final RecommendationService recommendations;
    private final BoardingQueryApi boardings;
    private final OnlineOrderQueryApi onlineOrders;

    public PersonalService(AppointmentQueryApi appointments, CatalogQueryApi catalog, BranchQueryApi branches,
            VaccinationSummaryService vaccinations, SystemConfigApi config, Clock clock) {
        this(appointments, catalog, branches, vaccinations, config, clock, null, null, null);
    }

    @Autowired
    public PersonalService(AppointmentQueryApi appointments, CatalogQueryApi catalog, BranchQueryApi branches,
            VaccinationSummaryService vaccinations, SystemConfigApi config, Clock clock,
            RecommendationService recommendations, BoardingQueryApi boardings, OnlineOrderQueryApi onlineOrders) {
        this.appointments = appointments;
        this.catalog = catalog;
        this.branches = branches;
        this.vaccinations = vaccinations;
        this.config = config;
        this.clock = clock;
        this.recommendations = recommendations;
        this.boardings = boardings;
        this.onlineOrders = onlineOrders;
    }

    /** Giữ tương thích cho các unit test cũ. */
    public Reply answer(PersonalIntent intent, Long customerId, List<LivingPet> livingPets, List<String> mentionedNames) {
        return answer(intent, null, customerId, livingPets, mentionedNames, null, "");
    }

    /**
     * @param accountId      id tài khoản đăng nhập (cần cho {@link RecommendationService})
     * @param customerId     null khi tài khoản chưa có hồ sơ khách (BR-TK-19): coi như không có thú và không có lịch
     * @param livingPets     thú còn sống của khách này
     * @param mentionedNames tên các thú được nhắc trong câu (đã khớp theo BR-AI-26)
     * @param activePetId    id thú đang nhớ trong phiên chat (khi người dùng không nhắc tên thú ở câu nối tiếp)
     * @param question       câu hỏi gốc đã che PII
     */
    public Reply answer(PersonalIntent intent, Long accountId, Long customerId, List<LivingPet> livingPets,
            List<String> mentionedNames, Long activePetId, String question) {
        return switch (intent) {
            case APPOINTMENT_UPCOMING -> upcomingAppointments(customerId, livingPets);
            case VACCINATION_SCHEDULE -> vaccinationSchedule(customerId, livingPets, mentionedNames, activePetId);
            case PRODUCT_RECOMMENDATION -> productRecommendations(accountId, customerId, livingPets, mentionedNames,
                    activePetId, question);
            case BOARDING_UPCOMING -> upcomingBoardings(customerId, livingPets);
            case ORDER_RECENT -> recentOrders(customerId);
        };
    }

    private Reply upcomingAppointments(Long customerId, List<LivingPet> livingPets) {
        if (customerId == null) {
            return noAppointment();
        }
        LocalDateTime now = LocalDateTime.now(clock);
        int limit = config.getInt(ConfigKey.AI_PERSONAL_APPOINTMENTS_LIMIT);
        Map<Long, String> petNames = livingPets.stream()
                .collect(Collectors.toMap(LivingPet::petId, LivingPet::name, (first, second) -> first));
        List<UpcomingBooked> upcoming = appointments.findUpcomingBookedOfCustomer(customerId, now, limit).stream()
                .filter(booked -> !booked.slotDate().atTime(booked.slotStart()).isBefore(now))
                .filter(booked -> petNames.containsKey(booked.petId()))
                .sorted(Comparator.comparing(UpcomingBooked::slotDate).thenComparing(UpcomingBooked::slotStart))
                .limit(limit).toList();
        if (upcoming.isEmpty()) {
            return noAppointment();
        }
        Map<Long, String> services = catalog
                .findServices(upcoming.stream().map(UpcomingBooked::serviceId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(ServiceInfo::serviceId, ServiceInfo::name, (first, second) -> first));
        Map<Long, String> branchNames = upcoming.stream().map(UpcomingBooked::branchId).distinct()
                .collect(Collectors.toMap(Function.identity(),
                        id -> branches.findBranch(id).map(BranchSummary::name).orElse("Chi nhánh #" + id)));

        StringBuilder text = new StringBuilder("Bạn có ").append(upcoming.size()).append(" lịch hẹn sắp tới:");
        for (int i = 0; i < upcoming.size(); i++) {
            UpcomingBooked booked = upcoming.get(i);
            text.append('\n').append(i + 1).append(") ").append(petNames.get(booked.petId())).append(" — ")
                    .append(services.getOrDefault(booked.serviceId(), "Dịch vụ #" + booked.serviceId())).append(" — ")
                    .append(WHEN.format(booked.slotDate().atTime(booked.slotStart()))).append(" — ")
                    .append(branchNames.get(booked.branchId())).append(" (").append(booked.code()).append(')');
        }
        return Reply.personal(text.toString(), false);
    }

    private static Reply noAppointment() {
        return Reply.personal(ChatTexts.NO_APPOINTMENT, true);
    }

    /** Thú nêu tên thì dùng thú đó; không nêu tên mà có 1 thú hoặc có activePetId thì dùng thú đó; còn lại hỏi lại. */
    private Reply vaccinationSchedule(Long customerId, List<LivingPet> livingPets, List<String> mentionedNames,
            Long activePetId) {
        if (livingPets.isEmpty()) {
            return Reply.personal(ChatTexts.NO_PET, false);
        }
        PetResolution resolution = resolvePet(livingPets, mentionedNames, activePetId);
        if (resolution.resolved() == null) {
            return Reply.needPetChoice(ChatTexts.NEED_PET_CHOICE, resolution.candidates(),
                    PersonalIntent.VACCINATION_SCHEDULE);
        }
        LivingPet chosen = resolution.resolved();
        return Reply.personal(vaccinations.summarize(customerId, chosen.petId()).message(), false, List.of(), null,
                chosen.petId());
    }

    private Reply productRecommendations(Long accountId, Long customerId, List<LivingPet> livingPets,
            List<String> mentionedNames, Long activePetId, String question) {
        if (customerId == null || livingPets.isEmpty()) {
            return Reply.personal(ChatTexts.NO_PET_PRODUCT, false, List.of(),
                    new ChatActionLink("Thêm thú cưng", "/pets"), null);
        }
        PetResolution resolution = resolvePet(livingPets, mentionedNames, activePetId);
        if (resolution.resolved() == null) {
            return Reply.needPetChoice(ChatTexts.NEED_PET_CHOICE_PRODUCT, resolution.candidates(),
                    PersonalIntent.PRODUCT_RECOMMENDATION);
        }
        LivingPet chosen = resolution.resolved();
        if (recommendations == null) {
            return Reply.personal(
                    "Hiện chưa có sản phẩm phù hợp còn hàng cho " + chosen.name()
                            + ". Bạn có thể xem thêm tại cửa hàng PetCare.",
                    false, List.of(), new ChatActionLink("Xem cửa hàng", "/shop"), chosen.petId());
        }
        RecommendationResponse reco = recommendations.recommend(accountId, chosen.petId(), RecoGroup.PRODUCT, 8);
        List<RecommendedItem> pool = reco.items() == null ? List.of() : reco.items();
        boolean asksFood = question != null && PhraseMatcher.anyPhrase(question, FOOD_QUERY_PHRASES);
        List<RecommendedItem> selected;
        if (asksFood) {
            List<RecommendedItem> food = pool.stream().filter(PersonalService::isFoodItem).toList();
            List<RecommendedItem> nonFood = pool.stream().filter(item -> !isFoodItem(item)).toList();
            selected = Stream.concat(food.stream(), nonFood.stream()).limit(4).toList();
        } else {
            selected = pool.stream().limit(4).toList();
        }
        if (selected.isEmpty()) {
            return Reply.personal(
                    "Hiện chưa có sản phẩm phù hợp còn hàng cho " + chosen.name()
                            + ". Bạn có thể xem thêm tại cửa hàng PetCare.",
                    false, List.of(), new ChatActionLink("Xem cửa hàng", "/shop"), chosen.petId());
        }
        StringBuilder text = new StringBuilder("Gợi ý sản phẩm phù hợp cho ").append(chosen.name()).append(':');
        List<ChatProductCard> cards = new ArrayList<>();
        for (int i = 0; i < selected.size(); i++) {
            RecommendedItem item = selected.get(i);
            String reason = item.reasons() != null && !item.reasons().isEmpty() ? item.reasons().get(0) : null;
            text.append('\n').append(i + 1).append(") ").append(item.name()).append(" — ")
                    .append(BusinessAnswerService.vnd(item.price()));
            if (reason != null && !reason.isBlank()) {
                text.append(" (").append(reason).append(')');
            }
            cards.add(new ChatProductCard(item.itemId(), item.name(), item.price(), item.imageUrl(), reason));
        }
        if (reco.safetyNotes() != null) {
            reco.safetyNotes().stream()
                    .filter(note -> note.code() == SafetyNoteCode.ALLERGEN_MATCH)
                    .map(SafetyNote::text)
                    .findFirst()
                    .ifPresent(note -> text.append("\n\nLưu ý an toàn: ").append(note));
        }
        return Reply.personal(text.toString(), false, cards,
                new ChatActionLink("Xem tất cả gợi ý", "/recommend"), chosen.petId());
    }

    private Reply upcomingBoardings(Long customerId, List<LivingPet> livingPets) {
        ChatActionLink emptyLink = new ChatActionLink("Đặt chỗ lưu trú", "/boarding-bookings/new");
        if (customerId == null || boardings == null) {
            return Reply.personal(ChatTexts.NO_BOARDING, false, List.of(), emptyLink, null);
        }
        Map<Long, String> petNames = livingPets.stream()
                .collect(Collectors.toMap(LivingPet::petId, LivingPet::name, (a, b) -> a));
        List<ActiveStayDetail> stays = boardings.findActiveStayDetailsByCustomer(customerId).stream()
                .filter(stay -> petNames.containsKey(stay.petId()))
                .limit(5).toList();
        if (stays.isEmpty()) {
            return Reply.personal(ChatTexts.NO_BOARDING, false, List.of(), emptyLink, null);
        }
        Map<Long, String> kennels = catalog
                .findServices(stays.stream().map(ActiveStayDetail::kennelTypeId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(ServiceInfo::serviceId, ServiceInfo::name, (a, b) -> a));
        Map<Long, String> branchNames = stays.stream().map(ActiveStayDetail::branchId).distinct()
                .collect(Collectors.toMap(Function.identity(),
                        id -> branches.findBranch(id).map(BranchSummary::name).orElse("Chi nhánh #" + id)));

        StringBuilder text = new StringBuilder("Bạn có ").append(stays.size()).append(" đặt chỗ lưu trú:");
        for (int i = 0; i < stays.size(); i++) {
            ActiveStayDetail s = stays.get(i);
            text.append('\n').append(i + 1).append(") ").append(s.code()).append(" — ")
                    .append(petNames.get(s.petId())).append(" — ")
                    .append(kennels.getOrDefault(s.kennelTypeId(), "Chuồng #" + s.kennelTypeId())).append(" — ")
                    .append(stayStatusLabel(s.status())).append(" (")
                    .append(DATE_ONLY.format(s.checkInDate())).append(" → ")
                    .append(DATE_ONLY.format(s.checkOutDate())).append(") — ")
                    .append(branchNames.get(s.branchId()));
        }
        return Reply.personal(text.toString(), false, List.of(),
                new ChatActionLink("Xem lưu trú của tôi", "/boarding-bookings"), null);
    }

    private Reply recentOrders(Long customerId) {
        ChatActionLink shopLink = new ChatActionLink("Khám phá cửa hàng", "/shop");
        if (customerId == null || onlineOrders == null) {
            return Reply.personal(ChatTexts.NO_ORDER, false, List.of(), shopLink, null);
        }
        List<RecentOnlineOrder> list = onlineOrders.findRecentByCustomer(customerId, 5);
        if (list.isEmpty()) {
            return Reply.personal(ChatTexts.NO_ORDER, false, List.of(), shopLink, null);
        }
        StringBuilder text = new StringBuilder("Đơn hàng online gần đây của bạn:");
        for (int i = 0; i < list.size(); i++) {
            RecentOnlineOrder o = list.get(i);
            text.append('\n').append(i + 1).append(") ").append(o.code()).append(" — ")
                    .append(orderStatusLabel(o.status())).append(" — ")
                    .append(BusinessAnswerService.vnd(o.totalAmount()));
            if (o.createdAt() != null) {
                text.append(" — ngày ").append(DATE_ONLY.format(o.createdAt().atZone(clock.getZone()).toLocalDate()));
            }
        }
        return Reply.personal(text.toString(), false, List.of(),
                new ChatActionLink("Xem đơn hàng của tôi", "/orders"), null);
    }

    private record PetResolution(LivingPet resolved, List<LivingPet> candidates) {}

    private static PetResolution resolvePet(List<LivingPet> livingPets, List<String> mentionedNames,
            Long activePetId) {
        if (!mentionedNames.isEmpty()) {
            Set<String> named = mentionedNames.stream().map(PhraseMatcher::norm)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            List<LivingPet> matching = livingPets.stream()
                    .filter(pet -> named.contains(PhraseMatcher.norm(pet.name()))).toList();
            if (matching.size() == 1) {
                return new PetResolution(matching.get(0), matching);
            }
            if (matching.size() > 1) {
                return new PetResolution(null, matching);
            }
        }
        if (livingPets.size() == 1) {
            return new PetResolution(livingPets.get(0), livingPets);
        }
        if (activePetId != null) {
            Optional<LivingPet> remembered = livingPets.stream()
                    .filter(pet -> pet.petId().equals(activePetId)).findFirst();
            if (remembered.isPresent()) {
                return new PetResolution(remembered.get(), List.of(remembered.get()));
            }
        }
        return new PetResolution(null, livingPets);
    }

    private static boolean isFoodItem(RecommendedItem item) {
        String normalized = PhraseMatcher.strip(PhraseMatcher.norm(item.name()));
        return FOOD_TOKENS.stream().anyMatch(normalized::contains);
    }

    private static String stayStatusLabel(StayStatus status) {
        return switch (status) {
            case BOOKED -> "Đã đặt";
            case CHECKED_IN -> "Đang lưu trú";
            case OVERDUE -> "Quá hạn đón";
            case CHECKED_OUT -> "Đã trả thú";
            case CANCELLED -> "Đã hủy";
            case NO_SHOW -> "Không đến";
        };
    }

    private static String orderStatusLabel(OnlineOrderStatus status) {
        return switch (status) {
            case PENDING_PAYMENT -> "Chờ thanh toán";
            case PAID -> "Đã thanh toán";
            case PROCESSING -> "Đang chuẩn bị hàng";
            case SHIPPED -> "Đã bàn giao vận chuyển";
            case DELIVERY_FAILED -> "Giao thất bại";
            case DELIVERED -> "Đã giao";
            case COMPLETED -> "Hoàn tất";
            case CANCELLED -> "Đã hủy";
        };
    }
}
