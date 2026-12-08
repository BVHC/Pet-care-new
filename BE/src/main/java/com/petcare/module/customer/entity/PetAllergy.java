package com.petcare.module.customer.entity;

import java.time.Instant;

import com.petcare.module.customer.api.Allergen;
import com.petcare.platform.model.TimestampedEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Bảng {@code pet_allergies} (V69, PART của Pet, BR-KH-15): một dị nguyên đã khai cho thú. Xóa mềm: dòng còn hiệu
 * lực có {@code removed_at IS NULL}, mỗi (thú, dị nguyên) tối đa một dòng như vậy (unique một phần). Đổi ghi chú =
 * xóa mềm dòng cũ rồi thêm dòng mới, nên {@code note} không sửa tại chỗ. {@code recordedBy} / {@code removedBy} để
 * dạng id tài khoản.
 */
@Getter
@Entity
@Table(name = "pet_allergies")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PetAllergy extends TimestampedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pet_id", nullable = false, updatable = false)
    private Long petId;

    @Enumerated(EnumType.STRING)
    @Column(name = "allergen", nullable = false, updatable = false)
    private Allergen allergen;

    @Column(name = "note", updatable = false)
    private String note;

    @Column(name = "recorded_by", nullable = false, updatable = false)
    private Long recordedBy;

    @Column(name = "removed_at")
    private Instant removedAt;

    @Column(name = "removed_by")
    private Long removedBy;

    public static PetAllergy declare(Long petId, Allergen allergen, String note, Long actor) {
        PetAllergy allergy = new PetAllergy();
        allergy.petId = petId;
        allergy.allergen = allergen;
        allergy.note = note;
        allergy.recordedBy = actor;
        return allergy;
    }

    /** Xóa mềm: ghi cả thời điểm lẫn người xóa (CHECK ck_pet_allergies_removed). */
    public void remove(Long actor, Instant at) {
        this.removedAt = at;
        this.removedBy = actor;
    }
}
