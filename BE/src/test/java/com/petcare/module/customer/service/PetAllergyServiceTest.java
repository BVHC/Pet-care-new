package com.petcare.module.customer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import com.petcare.module.customer.api.Allergen;
import com.petcare.module.customer.api.Species;
import com.petcare.module.customer.dto.PetAllergyInput;
import com.petcare.module.customer.dto.UpdatePetAllergiesRequest;
import com.petcare.module.customer.entity.Pet;
import com.petcare.module.customer.entity.PetAllergy;
import com.petcare.module.customer.entity.PetSex;
import com.petcare.module.customer.mapper.PetMapper;
import com.petcare.module.customer.repository.PetAllergyRepository;
import com.petcare.module.customer.repository.PetRepository;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.security.SecurityPrincipal;
import com.petcare.support.MutableClock;

/**
 * Khai dị ứng (customer-v1 #22, #23; BR-KH-15, BR-KH-05): khóa thú trước đọc sau, xóa mềm flush trước khi chèn (unique
 * một phần), mọi lần từ chối không ghi gì.
 */
class PetAllergyServiceTest {

    private static final long PET = 1L;
    private static final long OWNER = 7L;
    private static final long ACTOR = 42L;
    private static final Instant NOW = Instant.parse("2026-10-16T03:00:00Z");

    private final PetRepository pets = mock(PetRepository.class);
    private final PetAllergyRepository allergies = mock(PetAllergyRepository.class);
    private final PetAccess access = mock(PetAccess.class);
    private final PetMapper mapper = mock(PetMapper.class);
    private final MutableClock clock = new MutableClock(NOW);
    private final PetAllergyService service = new PetAllergyService(pets, allergies, access, mapper, clock);

    private Pet pet;

    @BeforeEach
    void setUp() {
        pet = Pet.create(OWNER, "Mực", Species.DOG, PetSex.MALE, null, null, false, null, null, null);
        ReflectionTestUtils.setField(pet, "id", PET);
        when(access.viewer()).thenReturn(new PetAccess.Viewer(OWNER));
        SecurityPrincipal principal = mock(SecurityPrincipal.class);
        when(principal.accountId()).thenReturn(ACTOR);
        when(access.current()).thenReturn(principal);
        when(pets.findByIdForUpdate(PET)).thenReturn(Optional.of(pet));
        when(pets.findById(PET)).thenReturn(Optional.of(pet));
    }

    private static PetAllergy row(Allergen allergen, String note) {
        return PetAllergy.declare(PET, allergen, note, OWNER);
    }

    private static PetAllergyInput input(Allergen allergen, String note) {
        return new PetAllergyInput(allergen, note);
    }

    private static UpdatePetAllergiesRequest put(PetAllergyInput... inputs) {
        return new UpdatePetAllergiesRequest(List.of(inputs));
    }

    private void existing(PetAllergy... rows) {
        when(allergies.findByPetIdAndRemovedAtIsNull(PET)).thenReturn(List.of(rows));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ArgumentCaptor<List<PetAllergy>> listCaptor() {
        return ArgumentCaptor.forClass((Class) List.class);
    }

    // ---------------------------------------------------------------- PUT

    @Test
    void replaceSoftDeletesRemovedRowsFlushesThemThenInsertsAddedOnes() {
        PetAllergy chicken = row(Allergen.CHICKEN, null);
        PetAllergy fish = row(Allergen.FISH, null);
        existing(chicken, fish);

        service.replace(PET, put(input(Allergen.FISH, null), input(Allergen.BEEF, null)));

        InOrder order = inOrder(access, pets, allergies);
        order.verify(access).viewer();
        order.verify(pets).findByIdForUpdate(PET);
        order.verify(access).requireVisible(any(), eq(pet));
        order.verify(allergies).findByPetIdAndRemovedAtIsNull(PET);
        ArgumentCaptor<List<PetAllergy>> writes = listCaptor();
        order.verify(allergies, times(2)).saveAllAndFlush(writes.capture());
        List<PetAllergy> removed = writes.getAllValues().get(0);
        List<PetAllergy> added = writes.getAllValues().get(1);
        assertThat(removed).containsExactly(chicken);
        assertThat(chicken.getRemovedAt()).isEqualTo(clock.instant());
        assertThat(chicken.getRemovedBy()).isEqualTo(ACTOR);
        assertThat(fish.getRemovedAt()).isNull();
        assertThat(fish.getRemovedBy()).isNull();
        assertThat(added).singleElement().satisfies(beef -> {
            assertThat(beef.getAllergen()).isEqualTo(Allergen.BEEF);
            assertThat(beef.getPetId()).isEqualTo(PET);
            assertThat(beef.getRecordedBy()).isEqualTo(ACTOR);
            assertThat(beef.getRemovedAt()).isNull();
        });
    }

    @Test
    void changingOnlyTheNoteIsARemoveThenAnInsert() {
        PetAllergy old = row(Allergen.FISH, "cũ");
        existing(old);

        service.replace(PET, put(input(Allergen.FISH, "mới")));

        ArgumentCaptor<List<PetAllergy>> writes = listCaptor();
        verify(allergies, times(2)).saveAllAndFlush(writes.capture());
        assertThat(writes.getAllValues().get(0)).containsExactly(old);
        assertThat(old.getRemovedAt()).isEqualTo(clock.instant());
        assertThat(writes.getAllValues().get(1)).singleElement().satisfies(fresh -> {
            assertThat(fresh.getAllergen()).isEqualTo(Allergen.FISH);
            assertThat(fresh.getNote()).isEqualTo("mới");
        });
    }

    @Test
    void anIdenticalSetWritesNothing() {
        PetAllergy fish = row(Allergen.FISH, null);
        PetAllergy chicken = row(Allergen.CHICKEN, "hạt");
        existing(fish, chicken);

        service.replace(PET, put(input(Allergen.CHICKEN, "  hạt "), input(Allergen.FISH, "  ")));

        verify(allergies, never()).saveAllAndFlush(any());
        assertThat(fish.getRemovedAt()).isNull();
        assertThat(chicken.getRemovedAt()).isNull();
    }

    @Test
    void blankNoteIsStoredAsNull() {
        existing();

        service.replace(PET, put(input(Allergen.CHICKEN, "  "), input(Allergen.BEEF, " bò Úc ")));

        ArgumentCaptor<List<PetAllergy>> added = listCaptor();
        verify(allergies).saveAllAndFlush(added.capture());
        assertThat(added.getValue()).extracting(PetAllergy::getAllergen, PetAllergy::getNote)
                .containsExactly(tuple(Allergen.CHICKEN, null), tuple(Allergen.BEEF, "bò Úc"));
    }

    @Test
    void anEmptySetSoftDeletesEverythingAndInsertsNothing() {
        PetAllergy chicken = row(Allergen.CHICKEN, null);
        existing(chicken);

        service.replace(PET, new UpdatePetAllergiesRequest(List.of()));

        ArgumentCaptor<List<PetAllergy>> removed = listCaptor();
        verify(allergies).saveAllAndFlush(removed.capture());
        assertThat(removed.getValue()).containsExactly(chicken);
        assertThat(chicken.getRemovedBy()).isEqualTo(ACTOR);
    }

    @Test
    void deceasedPetIsRejectedWithBrKh05AndNothingIsWritten() {
        pet.markDeceased(LocalDate.of(2026, 9, 1));
        existing(row(Allergen.CHICKEN, null));

        assertThatThrownBy(() -> service.replace(PET, put(input(Allergen.BEEF, null))))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("BR-KH-05");

        verify(allergies, never()).saveAllAndFlush(any());
    }

    @Test
    void aForeignPetIsNotFoundForACustomerAndNothingIsWritten() {
        doThrow(new ResourceNotFoundException("thú cưng", PET)).when(access).requireVisible(any(), eq(pet));
        existing(row(Allergen.CHICKEN, null));

        assertThatThrownBy(() -> service.replace(PET, put(input(Allergen.BEEF, null))))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(allergies, never()).saveAllAndFlush(any());
    }

    @Test
    void aMissingPetIsNotFoundAndNothingIsWritten() {
        when(pets.findByIdForUpdate(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.replace(2L, put(input(Allergen.BEEF, null))))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(allergies, never()).saveAllAndFlush(any());
    }

    // ---------------------------------------------------------------- thứ tự kết quả

    @Test
    void replaceReturnsKeptPlusAddedRowsInEnumOrder() {
        existing(row(Allergen.WHEAT, null), row(Allergen.CHICKEN, null));

        service.replace(PET, put(input(Allergen.WHEAT, null), input(Allergen.SOY, null), input(Allergen.BEEF, null)));

        ArgumentCaptor<List<PetAllergy>> mapped = listCaptor();
        verify(mapper).toAllergyResponses(mapped.capture());
        assertThat(mapped.getValue()).extracting(PetAllergy::getAllergen)
                .containsExactly(Allergen.BEEF, Allergen.WHEAT, Allergen.SOY);
    }

    @Test
    void listChecksVisibilityThenReturnsActiveRowsInEnumOrder() {
        existing(row(Allergen.SOY, null), row(Allergen.CHICKEN, null));

        service.list(PET);

        InOrder order = inOrder(access, pets, allergies, mapper);
        order.verify(access).viewer();
        order.verify(pets).findById(PET);
        order.verify(access).requireVisible(any(), eq(pet));
        order.verify(allergies).findByPetIdAndRemovedAtIsNull(PET);
        ArgumentCaptor<List<PetAllergy>> mapped = listCaptor();
        order.verify(mapper).toAllergyResponses(mapped.capture());
        assertThat(mapped.getValue()).extracting(PetAllergy::getAllergen).containsExactly(Allergen.CHICKEN,
                Allergen.SOY);
    }

    @Test
    void listOfAForeignPetReadsNoAllergies() {
        doThrow(new ResourceNotFoundException("thú cưng", PET)).when(access).requireVisible(any(), eq(pet));

        assertThatThrownBy(() -> service.list(PET)).isInstanceOf(ResourceNotFoundException.class);

        verify(allergies, never()).findByPetIdAndRemovedAtIsNull(any());
    }
}
