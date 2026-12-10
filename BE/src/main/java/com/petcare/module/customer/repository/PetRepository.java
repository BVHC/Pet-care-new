package com.petcare.module.customer.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.petcare.module.customer.entity.Pet;

import jakarta.persistence.LockModeType;

/**
 * Thú cưng (docs/adr/0041). {@code PESSIMISTIC_WRITE} trên PostgreSQL sinh {@code FOR NO KEY UPDATE},
 * {@code PESSIMISTIC_READ} sinh {@code FOR SHARE}. Câu native giữ điều kiện cố định (không {@code :x IS NULL OR …})
 * để dùng index.
 */
public interface PetRepository extends JpaRepository<Pet, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pet p WHERE p.id = :id")
    Optional<Pet> findByIdForUpdate(@Param("id") Long id);

    /** Khóa chia sẻ cho appointment / visit / boarding trước khi chèn dòng trỏ tới thú ({@code PetQueryApi.findPetForShare}). */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("SELECT p FROM Pet p WHERE p.id = :id")
    Optional<Pet> findByIdForShare(@Param("id") Long id);

    /** Chủ hiện tại, không nạp entity vào persistence context (bước đọc trước khóa, docs/adr/0029 mục 4). */
    @Query("SELECT p.customerId FROM Pet p WHERE p.id = :id")
    Optional<Long> findCustomerIdById(@Param("id") Long id);

    @Query(value = "SELECT * FROM pets WHERE customer_id = :customerId ORDER BY id", nativeQuery = true)
    List<Pet> findByCustomer(@Param("customerId") Long customerId);

    /** Thú chưa mất của khách, theo tên rồi id (I-1, 07 §11). */
    @Query("SELECT p FROM Pet p WHERE p.customerId = :customerId AND p.deceasedOn IS NULL ORDER BY p.name, p.id")
    List<Pet> findLivingByCustomer(@Param("customerId") Long customerId);

    @Query(value = "SELECT * FROM pets WHERE customer_id IN (:customerIds) ORDER BY customer_id, id",
            nativeQuery = true)
    List<Pet> findByCustomers(@Param("customerIds") List<Long> customerIds);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM pets WHERE customer_id = :customerId)", nativeQuery = true)
    boolean existsByCustomer(@Param("customerId") Long customerId);

    /** Nghi trùng (BR-KH-02): thú khác của cùng chủ, cùng loài, tên trùng không phân biệt hoa thường. */
    @Query(value = """
            SELECT EXISTS (SELECT 1 FROM pets
                           WHERE customer_id = :customerId AND species = :species AND lower(name) = lower(:name)
                             AND id <> :excludeId)
            """, nativeQuery = true)
    boolean existsDuplicateName(@Param("customerId") Long customerId, @Param("species") String species,
            @Param("name") String name, @Param("excludeId") Long excludeId);

    /** UC27: chuyển toàn bộ thú cưng từ hồ sơ nguồn sang hồ sơ đích. */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE pets SET customer_id = :targetId, updated_at = :now WHERE customer_id = :sourceId",
            nativeQuery = true)
    int reassignCustomer(@Param("sourceId") Long sourceId, @Param("targetId") Long targetId, @Param("now") Instant now);
}
