package com.petcare.module.customer;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import com.petcare.TestcontainersConfiguration;

/**
 * Dị ứng của thú — {@code GET / PUT /api/pets/{petId}/allergies} (UC24; customer-v1 #22, #23; BR-KH-15, BR-KH-05,
 * BR-TK-19; docs/adr/0165) qua HTTP trên Postgres 17 thật: phân quyền, thay cả tập bằng xóa mềm, thứ tự lỗi (400 Bean
 * Validation đứng trước 403), thú đã mất chỉ đọc.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class PetAllergyIT extends CustomerMeItSupport {

    private PetFixtures fx;
    private long account;
    private long customer;
    private String customerToken;

    @BeforeEach
    void setUp() {
        fx = new PetFixtures(jdbc, transactionManager);
        account = customerAccount(newEmail());
        customer = fx.track(onlineProfile(account, "Khách " + UUID.randomUUID(), null, null, null, false));
        customerToken = open(account);
    }

    @AfterEach
    void tearDown() {
        fx.cleanup();
    }

    private static String path(long pet) {
        return "/api/pets/" + pet + "/allergies";
    }

    private static Map<String, Object> allergy(String allergen, String note) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("allergen", allergen);
        if (note != null) {
            item.put("note", note);
        }
        return item;
    }

    private static Map<String, Object> body(String... allergens) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (String allergen : allergens) {
            items.add(allergy(allergen, null));
        }
        return Map.of("allergies", items);
    }

    private ResponseEntity<Map<String, Object>> put(long pet, String token, Object body) {
        return call(HttpMethod.PUT, path(pet), token, body);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> list(long pet, String token) {
        ResponseEntity<Map<String, Object>> response = call(HttpMethod.GET, path(pet), token, null);
        assertThat(response.getStatusCode()).as("%s", response.getBody()).isEqualTo(HttpStatus.OK);
        return (List<Map<String, Object>>) response.getBody().get("data");
    }

    private List<Object> allergens(long pet, String token) {
        return list(pet, token).stream().map(item -> item.get("allergen")).toList();
    }

    private Map<String, Object> counts(long pet) {
        return jdbc.queryForMap("SELECT count(*) AS total, count(removed_at) AS removed FROM pet_allergies "
                + "WHERE pet_id = ?", pet);
    }

    // ---------------------------------------------------------------- phân quyền

    @Test
    void roleMatrix() {
        long pet = fx.pet(customer, "Mực", "DOG");
        for (String role : List.of("ADMIN", "SUPER_MANAGER", "BRANCH_MANAGER")) {
            String token = open(staffOf(role));
            assertError(call(HttpMethod.GET, path(pet), token, null), HttpStatus.FORBIDDEN, "ACCESS_DENIED");
            assertError(put(pet, token, body()), HttpStatus.FORBIDDEN, "ACCESS_DENIED");
        }
        for (String role : List.of("RECEPTIONIST", "CARETAKER")) {
            String token = open(staffOf(role));
            assertThat(call(HttpMethod.GET, path(pet), token, null).getStatusCode()).as(role).isEqualTo(HttpStatus.OK);
            assertError(put(pet, token, body()), HttpStatus.FORBIDDEN, "ACCESS_DENIED");
        }
        String vet = open(staffOf("VET"));
        assertThat(call(HttpMethod.GET, path(pet), vet, null).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(put(pet, vet, body()).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(call(HttpMethod.GET, path(pet), customerToken, null).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(put(pet, customerToken, body()).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertError(call(HttpMethod.GET, path(pet), null, null), HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
        assertError(put(pet, null, body()), HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
    }

    // ---------------------------------------------------------------- thay cả tập

    @Test
    void putReplacesTheSetBySoftDeletingRemovedRowsAndInsertingAddedOnes() {
        long pet = fx.pet(customer, "Mực", "DOG");

        ResponseEntity<Map<String, Object>> first = put(pet, customerToken, body("CHICKEN", "FISH"));
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(first.getBody()).containsEntry("message", "Đã cập nhật dị ứng");
        assertThat(put(pet, customerToken, body("FISH", "BEEF")).getStatusCode()).isEqualTo(HttpStatus.OK);

        List<Map<String, Object>> now = list(pet, customerToken);
        assertThat(now).extracting(item -> item.get("allergen")).containsExactly("BEEF", "FISH");
        assertThat(now.get(0)).containsOnlyKeys("allergen", "note", "recordedAt").containsEntry("note", null);
        assertThat(now.get(0).get("recordedAt")).isInstanceOf(String.class);
        assertThat(counts(pet)).containsEntry("total", 3L).containsEntry("removed", 1L);
        assertThat(jdbc.queryForObject("SELECT removed_by FROM pet_allergies WHERE pet_id = ? AND allergen = 'CHICKEN'",
                Long.class, pet)).isEqualTo(account);
    }

    @Test
    void changingOnlyTheNoteSoftDeletesTheOldRowAndInsertsANewOne() {
        long pet = fx.pet(customer, "Mực", "DOG");

        assertThat(put(pet, customerToken, Map.of("allergies", List.of(allergy("FISH", "ngứa")))).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(put(pet, customerToken, Map.of("allergies", List.of(allergy("FISH", "nôn")))).getStatusCode())
                .isEqualTo(HttpStatus.OK);

        List<Map<String, Object>> now = list(pet, customerToken);
        assertThat(now).hasSize(1);
        assertThat(now.get(0)).containsEntry("allergen", "FISH").containsEntry("note", "nôn");
        assertThat(counts(pet)).containsEntry("total", 2L).containsEntry("removed", 1L);
    }

    @Test
    void anIdenticalPutWritesNothing() {
        long pet = fx.pet(customer, "Mực", "DOG");
        Map<String, Object> same = Map.of("allergies", List.of(allergy("FISH", "ngứa"), allergy("EGG", null)));
        assertThat(put(pet, customerToken, same).getStatusCode()).isEqualTo(HttpStatus.OK);
        Timestamp before = jdbc.queryForObject("SELECT max(updated_at) FROM pet_allergies WHERE pet_id = ?",
                Timestamp.class, pet);
        Map<String, Object> rowsBefore = counts(pet);

        assertThat(put(pet, customerToken, same).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(put(pet, customerToken, same).getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(jdbc.queryForObject("SELECT max(updated_at) FROM pet_allergies WHERE pet_id = ?", Timestamp.class,
                pet)).isEqualTo(before);
        assertThat(counts(pet)).isEqualTo(rowsBefore).containsEntry("total", 2L).containsEntry("removed", 0L);
    }

    @Test
    void vetDeclaresForAnyPetAndIsTheRecorder() {
        long pet = fx.pet(customer, "Mực", "DOG");
        long vet = staffOf("VET");

        assertThat(put(pet, open(vet), body("EGG")).getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(jdbc.queryForObject("SELECT recorded_by FROM pet_allergies WHERE pet_id = ? AND allergen = 'EGG'",
                Long.class, pet)).isEqualTo(vet);
        assertThat(allergens(pet, customerToken)).containsExactly("EGG");
    }

    // ---------------------------------------------------------------- thân sai

    @Test
    void invalidBodiesAre400AndWriteNothing() {
        long pet = fx.pet(customer, "Mực", "DOG");
        String receptionist = open(staffOf("RECEPTIONIST"));

        // Trùng dị nguyên: Bean Validation (@AssertTrue) chạy trước 403 nên lễ tân cũng nhận 400.
        ResponseEntity<Map<String, Object>> duplicate = put(pet, customerToken, body("CHICKEN", "CHICKEN"));
        assertError(duplicate, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertThat((String) duplicate.getBody().get("message")).contains("eachAllergenOnce")
                .contains("Mỗi dị nguyên chỉ khai một lần");
        assertError(put(pet, receptionist, body("CHICKEN", "CHICKEN")), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");

        String[] eleven = {"CHICKEN", "BEEF", "PORK", "FISH", "LAMB", "DAIRY", "EGG", "WHEAT", "CORN", "SOY", "SOY"};
        ResponseEntity<Map<String, Object>> tooMany = put(pet, customerToken, body(eleven));
        assertError(tooMany, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertThat((String) tooMany.getBody().get("message")).contains("allergies: Tối đa 10 dị nguyên");

        ResponseEntity<Map<String, Object>> longNote = put(pet, customerToken,
                Map.of("allergies", List.of(allergy("FISH", "x".repeat(201)))));
        assertError(longNote, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertThat((String) longNote.getBody().get("message")).contains("allergies[0].note: Ghi chú tối đa 200 ký tự");

        ResponseEntity<Map<String, Object>> absent = put(pet, customerToken, Map.of());
        assertError(absent, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertThat((String) absent.getBody().get("message")).contains("allergies: Vui lòng gửi danh sách dị ứng");

        // Phần tử null: @AssertTrue an toàn với null nên chỉ @NotNull báo lỗi, không NPE → 500.
        ResponseEntity<Map<String, Object>> nullElement = callRaw(HttpMethod.PUT, path(pet), customerToken,
                "{\"allergies\": [null]}");
        assertError(nullElement, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertThat((String) nullElement.getBody().get("message"))
                .contains("allergies[0]: Mục dị ứng không được để trống");

        ResponseEntity<Map<String, Object>> noAllergen = callRaw(HttpMethod.PUT, path(pet), customerToken,
                "{\"allergies\": [{\"note\": \"x\"}]}");
        assertError(noAllergen, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertThat((String) noAllergen.getBody().get("message"))
                .contains("allergies[0].allergen: Vui lòng chọn dị nguyên");

        assertError(callRaw(HttpMethod.PUT, path(pet), customerToken, "{\"allergies\": [{\"allergen\": \"FEATHER\"}]}"),
                HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST");

        assertThat(counts(pet)).containsEntry("total", 0L);
    }

    // ---------------------------------------------------------------- thú đã mất, người khác, chờ liên kết

    @Test
    void deceasedPetIsReadOnlyButReadable() {
        long pet = fx.pet(customer, "Mực", "DOG");
        assertThat(put(pet, customerToken, body("FISH")).getStatusCode()).isEqualTo(HttpStatus.OK);
        jdbc.update("UPDATE pets SET deceased_on = current_date WHERE id = ?", pet);

        assertRule(put(pet, customerToken, body("EGG")), "BR-KH-05");
        assertRule(put(pet, open(staffOf("VET")), body("EGG")), "BR-KH-05");
        assertThat(allergens(pet, customerToken)).containsExactly("FISH");
        assertThat(counts(pet)).containsEntry("total", 1L).containsEntry("removed", 0L);
    }

    @Test
    void foreignPetIs404AndLinkPendingIs400BrTk19() {
        long otherAccount = customerAccount(newEmail());
        long other = fx.track(onlineProfile(otherAccount, "Người khác " + UUID.randomUUID(), null, null, null, false));
        long theirPet = fx.pet(other, "Của họ", "DOG");

        assertError(call(HttpMethod.GET, path(theirPet), customerToken, null), HttpStatus.NOT_FOUND,
                "RESOURCE_NOT_FOUND");
        assertError(put(theirPet, customerToken, body("EGG")), HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
        assertError(call(HttpMethod.GET, path(999_999_999L), customerToken, null), HttpStatus.NOT_FOUND,
                "RESOURCE_NOT_FOUND");
        assertThat(counts(theirPet)).containsEntry("total", 0L);

        long pet = fx.pet(customer, "Mực", "DOG");
        jdbc.update("UPDATE customers SET link_decision_pending = true WHERE id = ?", customer);
        assertRule(call(HttpMethod.GET, path(pet), customerToken, null), "BR-TK-19");
        assertRule(put(pet, customerToken, body("EGG")), "BR-TK-19");
        assertThat(counts(pet)).containsEntry("total", 0L);
    }
}
