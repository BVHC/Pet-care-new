package com.petcare.module.ai.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.petcare.module.ai.dto.CareReminder;
import com.petcare.module.ai.dto.CareReminderType;
import com.petcare.module.ai.dto.CareReminderUrgency;
import com.petcare.module.ai.dto.VaccinationItem;
import com.petcare.module.ai.dto.VaccinationStatus;
import com.petcare.module.appointment.api.AppointmentQueryApi;
import com.petcare.module.customer.api.PetQueryApi.PetProfile;
import com.petcare.module.visit.api.VisitQueryApi;

/**
 * Thẻ nhắc chăm sóc đúng thời điểm (UC92, BR-AI-39, docs/adr/0168): tiêm quá hạn, tái khám đến hạn, tiêm sắp đến
 * và sinh nhật trong 14 ngày tới. Không chấm điểm, không cache và không nêu tên thuốc hay liều.
 */
@Service
public class CareReminderService {

    static final int BIRTHDAY_WINDOW_DAYS = 14;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Comparator<VaccinationItem> BY_DUE_DATE = Comparator
            .comparing(VaccinationItem::nextDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(VaccinationItem::vaccineTypeId);

    private final VaccinationSummaryService vaccinations;
    private final VisitQueryApi visits;
    private final AppointmentQueryApi appointments;

    public CareReminderService(VaccinationSummaryService vaccinations, VisitQueryApi visits,
            AppointmentQueryApi appointments) {
        this.vaccinations = vaccinations;
        this.visits = visits;
        this.appointments = appointments;
    }

    /** Trả danh sách nhắc theo thứ tự khẩn: tiêm quá hạn → tái khám → tiêm sắp đến → sinh nhật. */
    public List<CareReminder> remindersFor(Long petId, PetProfile profile, LocalDate today) {
        List<VaccinationItem> vaxItems = vaccinations.summarizeItems(petId, profile.species(), profile.birthDate(),
                today);
        List<CareReminder> out = new ArrayList<>();

        vaxItems.stream()
                .filter(v -> v.status() == VaccinationStatus.OVERDUE && v.nextDueDate() != null)
                .sorted(BY_DUE_DATE)
                .forEach(v -> out.add(new CareReminder(
                        CareReminderType.VACCINE_OVERDUE,
                        CareReminderUrgency.HIGH,
                        "Lịch tiêm %s đã quá hạn từ %s".formatted(v.vaccineName(), DAY.format(v.nextDueDate())),
                        v.nextDueDate(),
                        "/booking",
                        "Đặt lịch tiêm",
                        Map.of("vaccineName", v.vaccineName(), "dueDate", v.nextDueDate().toString()))));

        if (!appointments.hasBookedMedical(petId)) {
            visits.findPendingFollowUpDate(petId, today).ifPresent(due -> out.add(new CareReminder(
                    CareReminderType.FOLLOW_UP_DUE,
                    CareReminderUrgency.MEDIUM,
                    "Có lịch hẹn tái khám dự kiến ngày %s".formatted(DAY.format(due)),
                    due,
                    "/booking",
                    "Đặt lịch khám",
                    Map.of("dueDate", due.toString()))));
        }

        vaxItems.stream()
                .filter(v -> v.status() == VaccinationStatus.DUE_SOON && v.nextDueDate() != null)
                .sorted(BY_DUE_DATE)
                .forEach(v -> out.add(new CareReminder(
                        CareReminderType.VACCINE_DUE_SOON,
                        CareReminderUrgency.MEDIUM,
                        "Lịch tiêm %s sắp đến hạn ngày %s".formatted(v.vaccineName(), DAY.format(v.nextDueDate())),
                        v.nextDueDate(),
                        "/booking",
                        "Đặt lịch tiêm",
                        Map.of("vaccineName", v.vaccineName(), "dueDate", v.nextDueDate().toString()))));

        birthdayReminder(profile.birthDate(), today).ifPresent(out::add);
        return List.copyOf(out);
    }

    private static java.util.Optional<CareReminder> birthdayReminder(LocalDate birthDate, LocalDate today) {
        if (birthDate == null) {
            return java.util.Optional.empty();
        }
        LocalDate nextBirthday = birthDate.withYear(today.getYear());
        if (nextBirthday.isBefore(today)) {
            nextBirthday = birthDate.withYear(today.getYear() + 1);
        }
        long ageYears = ChronoUnit.YEARS.between(birthDate, nextBirthday);
        if (ageYears < 1 || nextBirthday.isAfter(today.plusDays(BIRTHDAY_WINDOW_DAYS))) {
            return java.util.Optional.empty();
        }
        String title = nextBirthday.equals(today)
                ? "Hôm nay là sinh nhật lần thứ %d của bé (%s)".formatted(ageYears, DAY.format(nextBirthday))
                : "Sắp đến sinh nhật lần thứ %d vào ngày %s".formatted(ageYears, DAY.format(nextBirthday));
        return java.util.Optional.of(new CareReminder(
                CareReminderType.BIRTHDAY_SOON,
                CareReminderUrgency.LOW,
                title,
                nextBirthday,
                "/booking",
                "Đặt lịch chăm sóc",
                Map.of("dueDate", nextBirthday.toString(), "ageYears", String.valueOf(ageYears))));
    }
}

