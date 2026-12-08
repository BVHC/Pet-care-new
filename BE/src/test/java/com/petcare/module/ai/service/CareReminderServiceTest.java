package com.petcare.module.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.petcare.module.ai.dto.CareReminder;
import com.petcare.module.ai.dto.CareReminderType;
import com.petcare.module.ai.dto.CareReminderUrgency;
import com.petcare.module.ai.dto.VaccinationItem;
import com.petcare.module.ai.dto.VaccinationStatus;
import com.petcare.module.appointment.api.AppointmentQueryApi;
import com.petcare.module.customer.api.PetQueryApi.PetProfile;
import com.petcare.module.customer.api.Sex;
import com.petcare.module.customer.api.Species;
import com.petcare.module.visit.api.VisitQueryApi;

class CareReminderServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);
    private static final List<String> FORBIDDEN = List.of("thuốc", "liều", "mg", "ml", "viên", "kê đơn",
            "chẩn đoán", "an toàn");

    private VaccinationSummaryService vaccinations;
    private VisitQueryApi visits;
    private AppointmentQueryApi appointments;
    private CareReminderService service;

    @BeforeEach
    void setUp() {
        vaccinations = mock(VaccinationSummaryService.class);
        visits = mock(VisitQueryApi.class);
        appointments = mock(AppointmentQueryApi.class);
        service = new CareReminderService(vaccinations, visits, appointments);
    }

    @Test
    void ordersByUrgencyAndNeverEmitsForbiddenMedicalOrSafetyWords() {
        LocalDate birth = LocalDate.of(2023, 12, 10); // sinh nhật trong 6 ngày tới
        PetProfile pet = new PetProfile(12L, 7L, Species.DOG, "Poodle", birth, new BigDecimal("4.0"), null,
                Sex.FEMALE, true);
        when(vaccinations.summarizeItems(12L, Species.DOG, birth, TODAY)).thenReturn(List.of(
                new VaccinationItem(2L, "5 bệnh", VaccinationStatus.DUE_SOON, 1, TODAY.minusDays(300), 2,
                        TODAY.plusDays(3), null),
                new VaccinationItem(1L, "Dại", VaccinationStatus.OVERDUE, 1, TODAY.minusDays(400), 2,
                        TODAY.minusDays(5), null)));
        when(appointments.hasBookedMedical(12L)).thenReturn(false);
        when(visits.findPendingFollowUpDate(12L, TODAY)).thenReturn(Optional.of(TODAY.plusDays(2)));

        List<CareReminder> reminders = service.remindersFor(12L, pet, TODAY);

        assertThat(reminders).extracting(CareReminder::type).containsExactly(
                CareReminderType.VACCINE_OVERDUE,
                CareReminderType.FOLLOW_UP_DUE,
                CareReminderType.VACCINE_DUE_SOON,
                CareReminderType.BIRTHDAY_SOON);
        assertThat(reminders).extracting(CareReminder::urgency).containsExactly(
                CareReminderUrgency.HIGH,
                CareReminderUrgency.MEDIUM,
                CareReminderUrgency.MEDIUM,
                CareReminderUrgency.LOW);
        for (CareReminder r : reminders) {
            String lower = (r.title() + " " + r.actionLabel()).toLowerCase();
            for (String word : FORBIDDEN) {
                assertThat(lower).doesNotContain(word);
            }
        }
    }

    @Test
    void suppressesFollowUpWhenBookedMedicalExistsAndHandlesYearWrapAndPuppyAgeZero() {
        LocalDate birthNextYear = LocalDate.of(2022, 1, 2); // +1 năm từ 2026-12-25 (10 ngày)
        LocalDate lateDec = LocalDate.of(2026, 12, 25);
        PetProfile dog = new PetProfile(12L, 7L, Species.DOG, "Poodle", birthNextYear, null, null,
                Sex.MALE, null);
        when(vaccinations.summarizeItems(12L, Species.DOG, birthNextYear, lateDec)).thenReturn(List.of());
        when(appointments.hasBookedMedical(12L)).thenReturn(true);
        when(visits.findPendingFollowUpDate(12L, lateDec)).thenReturn(Optional.of(lateDec.plusDays(1)));

        List<CareReminder> res = service.remindersFor(12L, dog, lateDec);
        assertThat(res).hasSize(1);
        assertThat(res.get(0).type()).isEqualTo(CareReminderType.BIRTHDAY_SOON);
        assertThat(res.get(0).title()).contains("lần thứ 5");

        // Chó sinh chính ngày hôm nay (0 tuổi): không hiện nhắc sinh nhật lần thứ 0
        PetProfile newborn = new PetProfile(13L, 7L, Species.DOG, null, TODAY, null, null, Sex.FEMALE, null);
        when(vaccinations.summarizeItems(13L, Species.DOG, TODAY, TODAY)).thenReturn(List.of());
        assertThat(service.remindersFor(13L, newborn, TODAY)).isEmpty();
    }
}

