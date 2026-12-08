package com.petcare.module.customer.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.petcare.module.customer.api.Allergen;
import com.petcare.module.customer.dto.PetAllergyInput;
import com.petcare.module.customer.dto.PetAllergyResponse;
import com.petcare.module.customer.dto.UpdatePetAllergiesRequest;
import com.petcare.module.customer.entity.Pet;
import com.petcare.module.customer.entity.PetAllergy;
import com.petcare.module.customer.mapper.PetMapper;
import com.petcare.module.customer.repository.PetAllergyRepository;
import com.petcare.module.customer.repository.PetRepository;

/**
 * Dị ứng của thú (customer-v1 #22, #23; BR-KH-15, BR-KH-05; docs/adr/0165). Không audit (như cân nặng): dấu vết ở
 * {@code recorded_by}, {@code removed_by}, {@code created_at}, {@code removed_at}.
 * <ul>
 *   <li>Đọc: nhân viên mọi chi nhánh; khách chỉ thú của mình (người khác / chủ cũ → 404); khách còn cờ chờ liên kết →
 *       400 BR-TK-19. Sắp theo thứ tự enum {@link Allergen} (cột là chuỗi nên sắp trong Java).</li>
 *   <li>Ghi (thay cả tập): khóa dòng thú → chủ (404) → thú đã mất (BR-KH-05) → so (dị nguyên, ghi chú đã
 *       {@code strip}) với các dòng đang hiệu lực. Dòng bỏ đi / đổi ghi chú bị xóa mềm và <b>flush trước</b> khi chèn
 *       dòng mới, vì chèn IDENTITY chạy ngay và unique một phần {@code (pet_id, allergen) WHERE removed_at IS NULL}
 *       sẽ nổ.</li>
 * </ul>
 */
@Service
public class PetAllergyService {

    private static final Comparator<PetAllergy> BY_ALLERGEN = Comparator.comparing(PetAllergy::getAllergen);

    private final PetRepository pets;
    private final PetAllergyRepository allergies;
    private final PetAccess access;
    private final PetMapper mapper;
    private final Clock clock;

    public PetAllergyService(PetRepository pets, PetAllergyRepository allergies, PetAccess access, PetMapper mapper,
            Clock clock) {
        this.pets = pets;
        this.allergies = allergies;
        this.access = access;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<PetAllergyResponse> list(Long petId) {
        PetAccess.Viewer viewer = access.viewer();
        Pet pet = pets.findById(petId).orElseThrow(() -> PetAccess.notFound(petId));
        access.requireVisible(viewer, pet);
        return toResponses(allergies.findByPetIdAndRemovedAtIsNull(petId));
    }

    @Transactional
    public List<PetAllergyResponse> replace(Long petId, UpdatePetAllergiesRequest request) {
        PetAccess.Viewer viewer = access.viewer();
        Pet pet = pets.findByIdForUpdate(petId).orElseThrow(() -> PetAccess.notFound(petId));
        access.requireVisible(viewer, pet);
        pet.requireAlive();

        Instant now = Instant.now(clock);
        Long actor = access.current().accountId();
        // Còn lại sau vòng lặp dưới: đúng các dị nguyên cần chèn mới.
        Map<Allergen, String> wanted = new EnumMap<>(Allergen.class);
        for (PetAllergyInput input : request.allergies()) {
            wanted.put(input.allergen(), Values.optional(input.note(), null));
        }
        List<PetAllergy> result = new ArrayList<>();
        List<PetAllergy> removed = new ArrayList<>();
        for (PetAllergy current : allergies.findByPetIdAndRemovedAtIsNull(petId)) {
            if (wanted.containsKey(current.getAllergen())
                    && Objects.equals(wanted.get(current.getAllergen()), current.getNote())) {
                wanted.remove(current.getAllergen());
                result.add(current);
            } else {
                current.remove(actor, now);
                removed.add(current);
            }
        }
        if (!removed.isEmpty()) {
            allergies.saveAllAndFlush(removed);
        }
        List<PetAllergy> added = wanted.entrySet().stream()
                .map(entry -> PetAllergy.declare(petId, entry.getKey(), entry.getValue(), actor)).toList();
        if (!added.isEmpty()) {
            allergies.saveAllAndFlush(added);
        }
        result.addAll(added);
        return toResponses(result);
    }

    private List<PetAllergyResponse> toResponses(List<PetAllergy> rows) {
        return mapper.toAllergyResponses(rows.stream().sorted(BY_ALLERGEN).toList());
    }
}
