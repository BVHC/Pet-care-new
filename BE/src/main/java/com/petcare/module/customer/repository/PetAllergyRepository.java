package com.petcare.module.customer.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.petcare.module.customer.entity.PetAllergy;

/** Dị ứng của thú (BR-KH-15); chỉ dòng {@code removed_at IS NULL} có hiệu lực. */
public interface PetAllergyRepository extends JpaRepository<PetAllergy, Long> {

    List<PetAllergy> findByPetIdAndRemovedAtIsNull(Long petId);

    /**
     * Chỉ dùng khi xóa thú chưa giao dịch (BR-KH-06): xóa cứng mọi dòng của thú, kể cả dòng đã xóa mềm (FK RESTRICT).
     */
    @Modifying(flushAutomatically = true)
    @Query(value = "DELETE FROM pet_allergies WHERE pet_id = :petId", nativeQuery = true)
    int deleteByPet(@Param("petId") Long petId);
}
