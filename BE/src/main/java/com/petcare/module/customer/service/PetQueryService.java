package com.petcare.module.customer.service;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.customer.api.Allergen;
import com.petcare.module.customer.api.PetQueryApi;
import com.petcare.module.customer.api.Sex;
import com.petcare.module.customer.entity.Pet;
import com.petcare.module.customer.entity.PetAllergy;
import com.petcare.module.customer.repository.PetAllergyRepository;
import com.petcare.module.customer.repository.PetRepository;
import com.petcare.module.customer.repository.WeightRecordRepository;
import com.petcare.module.customer.repository.WeightRecordRepository.CurrentWeightRow;

/**
 * {@link PetQueryApi} thật (thay {@code PetQueryApiPlaceholder}, docs/adr/0041). {@code findPet} đọc không khóa;
 * {@code findPetForShare} khóa chia sẻ dòng thú để bên chèn dòng trỏ tới thú xếp hàng sau đánh dấu đã mất / chuyển chủ.
 */
@Service
public class PetQueryService implements PetQueryApi {

    private final PetRepository pets;
    private final WeightRecordRepository weights;
    private final PetAllergyRepository allergies;

    public PetQueryService(PetRepository pets, WeightRecordRepository weights, PetAllergyRepository allergies) {
        this.pets = pets;
        this.weights = weights;
        this.allergies = allergies;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PetSummary> findPet(Long petId) {
        return pets.findById(petId).map(this::summarize);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<PetSummary> findPetForShare(Long petId) {
        return pets.findByIdForShare(petId).map(this::summarize);
    }

    /** Hai câu cho cả lô (thú + cân nặng mới nhất), không N+1; id không có thì bỏ qua (06 §6). */
    @Override
    @Transactional(readOnly = true)
    public List<PetSummary> findPets(Collection<Long> petIds) {
        if (petIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = petIds.stream().distinct().toList();
        Map<Long, BigDecimal> current = weights.findCurrentWeights(ids).stream()
                .collect(Collectors.toMap(CurrentWeightRow::getPetId, CurrentWeightRow::getWeightKg));
        return pets.findAllById(ids).stream()
                .map(pet -> summarize(pet, current.get(pet.getId())))
                .toList();
    }

    /** I-1 (07 §11): kể cả thú đã mất; bên gọi tự xét {@code deceasedOn} (BR-AI-11). */
    @Override
    @Transactional(readOnly = true)
    public Optional<PetProfile> findPetProfile(Long petId) {
        return pets.findById(petId).map(pet -> new PetProfile(pet.getId(), pet.getCustomerId(), pet.getSpecies(),
                pet.getBreed(), pet.getBirthDate(), weights.findCurrentWeight(pet.getId()).orElse(null),
                pet.getDeceasedOn(), Sex.valueOf(pet.getSex().name()), pet.getNeutered()));
    }

    /** I-1 (07 §11): thú đã chuyển chủ không còn {@code customer_id} này nên tự vắng mặt. */
    @Override
    @Transactional(readOnly = true)
    public List<LivingPet> findLivingPetsOfCustomer(Long customerId) {
        return pets.findLivingByCustomer(customerId).stream().map(pet -> new LivingPet(pet.getId(), pet.getName()))
                .toList();
    }

    /**
     * I-13 (07 §11): chỉ dòng chưa xóa mềm; {@code EnumSet.noneOf} nên thú không có dị ứng trả tập rỗng thay vì lỗi.
     */
    @Override
    @Transactional(readOnly = true)
    public Set<Allergen> findAllergens(Long petId) {
        return allergies.findByPetIdAndRemovedAtIsNull(petId).stream().map(PetAllergy::getAllergen)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Allergen.class)));
    }

    private PetSummary summarize(Pet pet) {
        return summarize(pet, weights.findCurrentWeight(pet.getId()).orElse(null));
    }

    private static PetSummary summarize(Pet pet, BigDecimal currentWeightKg) {
        return new PetSummary(pet.getId(), pet.getCustomerId(), pet.getName(), pet.getSpecies(), pet.getBirthDate(),
                pet.getDeceasedOn(), currentWeightKg);
    }
}
