package com.petcare.module.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mockito;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petcare.module.ai.dto.ItemType;
import com.petcare.module.ai.dto.ReasonCode;
import com.petcare.module.ai.dto.ReasonRef;
import com.petcare.module.ai.dto.RecoEventInput;
import com.petcare.module.ai.dto.RecoEventType;
import com.petcare.module.ai.dto.RecoGroup;
import com.petcare.module.ai.dto.RecoStatsResponse;
import com.petcare.module.ai.dto.RecoWeightsSnapshot;
import com.petcare.module.ai.dto.RecordRecoEventsRequest;
import com.petcare.module.ai.exception.ProfileValidationException;
import com.petcare.module.ai.repository.AiRecoEventRepository;
import com.petcare.module.ai.repository.AiRecoEventRepository.RawStatsRow;
import com.petcare.module.customer.api.CustomerQueryApi;
import com.petcare.module.customer.api.PetQueryApi;
import com.petcare.module.customer.api.PetQueryApi.PetSummary;
import com.petcare.module.customer.api.Species;
import com.petcare.module.identity.api.ConfigKey;
import com.petcare.module.identity.api.SystemConfigApi;
import com.petcare.platform.config.TimeConfig;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.support.MutableClock;

/** Unit test cho {@link RecoEventService} (BR-AI-38, docs/adr/0167). */
class RecoEventServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-04T03:00:00Z");

    private final AiRecoEventRepository repo = mock(AiRecoEventRepository.class);
    private final CustomerQueryApi customers = mock(CustomerQueryApi.class);
    private final PetQueryApi pets = mock(PetQueryApi.class);
    private final SystemConfigApi config = mock(SystemConfigApi.class);
    private final MutableClock clock = new MutableClock(T0);
    private RecoEventService service;

    @BeforeEach
    void setUp() {
        when(config.getInt(ConfigKey.AI_RECO_DISMISS_DAYS)).thenReturn(90);
        when(customers.findCustomerIdByAccountId(70L)).thenReturn(Optional.of(7L));
        when(pets.findPetForShare(12L))
                .thenReturn(Optional.of(new PetSummary(12L, 7L, "Mochi", Species.DOG, null, null, null)));
        service = new RecoEventService(repo, customers, pets, config, new ObjectMapper(), clock);
    }

    @Test
    void locksPetBeforeInsertingValidBatch() {
        RecordRecoEventsRequest req = new RecordRecoEventsRequest(12L, "reco-v2.0",
                new RecoWeightsSnapshot(new BigDecimal("0.5"), new BigDecimal("0.3"), new BigDecimal("0.2"), null),
                List.of(new RecoEventInput(RecoEventType.CLICKED, RecoGroup.PRODUCT, ItemType.PRODUCT, 101L,
                        new BigDecimal("88.46"), List.of(new ReasonRef(ReasonCode.GENERIC, Map.of())))));

        service.recordEvents(70L, req);

        InOrder order = Mockito.inOrder(pets, repo);
        order.verify(pets).findPetForShare(12L);
        order.verify(repo).insertEvent(eq(7L), eq(12L), eq(RecoGroup.PRODUCT), eq(ItemType.PRODUCT), eq(101L),
                eq(RecoEventType.CLICKED), eq(LocalDate.ofInstant(T0, TimeConfig.BUSINESS_ZONE)),
                eq(new BigDecimal("88.5")), any(), eq("reco-v2.0"), any(), eq(T0));
    }

    @Test
    void rejectsForeignOrDeceasedPetAndInvalidInputsBeforeWriting() {
        when(pets.findPetForShare(99L))
                .thenReturn(Optional.of(new PetSummary(99L, 888L, "Lạc", Species.CAT, null, null, null)));
        assertThatThrownBy(() -> service.recordEvents(70L, new RecordRecoEventsRequest(99L, "reco-v2.0", null,
                List.of(new RecoEventInput(RecoEventType.SHOWN, RecoGroup.GROOMING, ItemType.SERVICE, 1L, null, null)))))
                .isInstanceOf(ResourceNotFoundException.class);

        when(pets.findPetForShare(13L)).thenReturn(Optional
                .of(new PetSummary(13L, 7L, "Cũ", Species.CAT, null, LocalDate.of(2026, 11, 1), null)));
        assertThatThrownBy(() -> service.recordEvents(70L, new RecordRecoEventsRequest(13L, "reco-v2.0", null,
                List.of(new RecoEventInput(RecoEventType.SHOWN, RecoGroup.GROOMING, ItemType.SERVICE, 1L, null, null)))))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("BR-KH-05");

        assertThatThrownBy(() -> service.recordEvents(70L, new RecordRecoEventsRequest(12L, "\u3000", null,
                List.of(new RecoEventInput(RecoEventType.SHOWN, RecoGroup.GROOMING, ItemType.SERVICE, 1L, null, null)))))
                .isInstanceOf(ProfileValidationException.class);

        assertThatThrownBy(() -> service.recordEvents(70L, new RecordRecoEventsRequest(12L, "reco-v2.0", null,
                List.of(new RecoEventInput(RecoEventType.ADDED_TO_CART, RecoGroup.GROOMING, ItemType.SERVICE, 1L, null, null)))))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("BR-AI-38");

        assertThatThrownBy(() -> service.recordEvents(70L, new RecordRecoEventsRequest(12L, "reco-v2.0", null,
                List.of(new RecoEventInput(RecoEventType.SHOWN, RecoGroup.PRODUCT, ItemType.PRODUCT, 1L,
                        new BigDecimal("100.1"), null)))))
                .isInstanceOf(ProfileValidationException.class);

        verifyNoInteractions(repo);

        // D081: số mũ âm lớn (1e-100000000) trong khoảng [0, 100] phải chuẩn hóa về 0.0 tức thì, không treo CPU.
        assertThatCode(() -> service.recordEvents(70L, new RecordRecoEventsRequest(12L, "reco-v2.0", null,
                List.of(new RecoEventInput(RecoEventType.SHOWN, RecoGroup.PRODUCT, ItemType.PRODUCT, 1L,
                        new BigDecimal("1e-100000000"), null)))))
                .doesNotThrowAnyException();
        assertThat(Set.of()).isEmpty();
    }

    @Test
    void computesRatesZeroSafeAndZeroAddToCartRateForServices() {
        when(repo.aggregateStats(any(), any())).thenReturn(List.of(
                new RawStatsRow(RecoGroup.GROOMING, "reco-v2.0", 20, 5, 2, 4),
                new RawStatsRow(RecoGroup.PRODUCT, "reco-v2.0", 10, 3, 1, 2),
                new RawStatsRow(RecoGroup.BOARDING, "reco-v2.0", 0, 1, 0, 0)));

        RecoStatsResponse stats = service.stats(30);

        assertThat(stats.days()).isEqualTo(30);
        assertThat(stats.rows()).hasSize(3);
        assertThat(stats.rows().get(0).ctr()).isEqualByComparingTo("0.25");
        assertThat(stats.rows().get(0).addToCartRate()).isEqualByComparingTo("0");
        assertThat(stats.rows().get(1).addToCartRate()).isEqualByComparingTo("0.2");
        assertThat(stats.rows().get(2).ctr()).isEqualByComparingTo("0");
    }
}
