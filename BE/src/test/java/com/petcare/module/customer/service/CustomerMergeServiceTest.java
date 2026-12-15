package com.petcare.module.customer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.petcare.module.customer.api.CustomerMergedEvent;
import com.petcare.module.customer.api.Species;
import com.petcare.module.customer.entity.PetSex;
import com.petcare.module.customer.dto.CustomerMergeRequest;
import com.petcare.module.customer.dto.CustomerMergeResultResponse;
import com.petcare.module.customer.dto.MergePreviewResponse;
import com.petcare.module.customer.entity.Address;
import com.petcare.module.customer.entity.Customer;
import com.petcare.module.customer.entity.CustomerMerge;
import com.petcare.module.customer.entity.Pet;
import com.petcare.module.customer.repository.AddressRepository;
import com.petcare.module.customer.repository.CustomerMergeQueryRepository;
import com.petcare.module.customer.repository.CustomerMergeRepository;
import com.petcare.module.customer.repository.CustomerRepository;
import com.petcare.module.customer.repository.PetRepository;
import com.petcare.platform.audit.AuditRecorder;
import com.petcare.platform.exception.BusinessRuleViolationException;
import com.petcare.platform.security.BranchScope;
import com.petcare.platform.security.SecurityPrincipal;

@ExtendWith(MockitoExtension.class)
class CustomerMergeServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T03:00:00Z");

    @Mock CustomerRepository customers;
    @Mock PetRepository pets;
    @Mock AddressRepository addresses;
    @Mock CustomerMergeRepository merges;
    @Mock CustomerMergeQueryRepository counts;
    @Mock ApplicationEventPublisher events;
    @Mock AuditRecorder audit;
    @Mock BranchScope scope;
    @Mock SecurityPrincipal principal;

    CustomerMergeService service;

    @BeforeEach
    void setUp() {
        lenient().when(scope.current()).thenReturn(principal);
        lenient().when(principal.accountId()).thenReturn(3L);
        service = new CustomerMergeService(customers, pets, addresses, merges, counts, events, audit, scope,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static Customer onlineCustomer(Long id, Long accountId, String name, String phone) {
        Customer c = Customer.createOnline(accountId, name, phone, "a@test.vn");
        ReflectionTestUtils.setField(c, "id", id);
        return c;
    }

    private static Customer counterCustomer(Long id, String name, String phone) {
        Customer c = Customer.createAtCounter(name, phone, null, 4L);
        ReflectionTestUtils.setField(c, "id", id);
        return c;
    }

    @Test
    void previewReturnsCountsDuplicateAddressesWarningsAndBlockers() {
        Customer target = onlineCustomer(10L, 100L, "Nguyễn Minh Quân", "0901234567");
        Customer source = counterCustomer(5L, "Trần Quốc Bảo", "0909999999");
        Pet targetPet = Pet.create(10L, "Mochi", Species.CAT, PetSex.FEMALE, null, null, false, null, null, null);
        Pet sourcePet = Pet.create(5L, "mochi", Species.CAT, PetSex.FEMALE, null, null, false, null, null, null);
        Address targetAddr = Address.create(10L, "Nguyễn Minh Quân", "0901", "12 Nguyễn Huệ", "Bến Nghé", "TP.HCM", true);
        ReflectionTestUtils.setField(targetAddr, "id", 1L);
        Address dupAddr = Address.create(5L, "Trần Quốc Bảo", "0902", " 12 Nguyễn Huệ ", "Bến Nghé", "tp.hcm", true);
        ReflectionTestUtils.setField(dupAddr, "id", 2L);
        Address newAddr = Address.create(5L, "Trần Quốc Bảo", "0902", "99 Lê Lợi", "Bến Thành", "TP.HCM", false);
        ReflectionTestUtils.setField(newAddr, "id", 3L);

        when(customers.findById(10L)).thenReturn(Optional.of(target));
        when(customers.findById(5L)).thenReturn(Optional.of(source));
        when(pets.findByCustomer(5L)).thenReturn(List.of(sourcePet));
        when(pets.findByCustomer(10L)).thenReturn(List.of(targetPet));
        when(addresses.findOwnedBy(5L)).thenReturn(List.of(dupAddr, newAddr));
        when(addresses.findOwnedBy(10L)).thenReturn(List.of(targetAddr));
        when(counts.countAppointments(5L)).thenReturn(2);
        when(counts.countOpenVisits(5L)).thenReturn(1);

        MergePreviewResponse preview = service.preview(10L, 5L);

        assertThat(preview.petCount()).isEqualTo(1);
        assertThat(preview.addressCount()).isEqualTo(2);
        assertThat(preview.duplicateAddressCount()).isEqualTo(1);
        assertThat(preview.appointmentCount()).isEqualTo(2);
        assertThat(preview.warnings()).hasSize(3);
        assertThat(preview.blockers()).hasSize(1);
    }

    @Test
    void mergeHappyPathLocksAscendingMovesDedupedAddressesPublishesEventAndAudits() {
        Customer target = onlineCustomer(10L, 100L, "Nguyễn Minh Quân", "0901234567");
        Customer source = counterCustomer(5L, "Nguyễn Minh Quân", "0901234567");
        Address targetAddr = Address.create(10L, "Nguyễn Minh Quân", "0901", "12 Nguyễn Huệ", "Bến Nghé", "TP.HCM", true);
        ReflectionTestUtils.setField(targetAddr, "id", 1L);
        Address dupAddr = Address.create(5L, "Nguyễn Minh Quân", "0901", "12 Nguyễn Huệ", "Bến Nghé", "TP.HCM", true);
        ReflectionTestUtils.setField(dupAddr, "id", 2L);

        when(customers.findByIdForUpdate(5L)).thenReturn(Optional.of(source));
        when(customers.findByIdForUpdate(10L)).thenReturn(Optional.of(target));
        when(pets.reassignCustomer(5L, 10L, NOW)).thenReturn(2);
        when(addresses.findOwnedBy(5L)).thenReturn(List.of(dupAddr));
        when(addresses.findOwnedBy(10L)).thenReturn(List.of(targetAddr));
        when(addresses.reassignCustomerAsNonDefault(5L, 10L, NOW)).thenReturn(0);
        when(counts.countAppointments(5L)).thenReturn(3);
        when(merges.save(any(CustomerMerge.class))).thenAnswer(inv -> {
            CustomerMerge m = inv.getArgument(0);
            ReflectionTestUtils.setField(m, "id", 77L);
            return m;
        });

        CustomerMergeResultResponse result = service.merge(new CustomerMergeRequest(5L, 10L, true));

        InOrder order = inOrder(customers, addresses, events);
        order.verify(customers).findByIdForUpdate(5L);
        order.verify(customers).findByIdForUpdate(10L);
        order.verify(addresses).clearDefault(5L, NOW);
        order.verify(addresses).deleteByIdIn(List.of(2L));
        order.verify(addresses).reassignCustomerAsNonDefault(5L, 10L, NOW);
        order.verify(customers).flush();
        order.verify(events).publishEvent(new CustomerMergedEvent(5L, 10L));

        assertThat(source.getMergedIntoId()).isEqualTo(10L);
        assertThat(result.mergeId()).isEqualTo(77L);
        assertThat(result.moved()).containsEntry("pets", 2).containsEntry("addresses", 0)
                .containsEntry("appointments", 3).containsEntry("careTasks", 0);
        verify(audit).record(any());
    }

    @Test
    void mergeRejectsSameIdBlockersAndUnconfirmed() {
        assertThatThrownBy(() -> service.merge(new CustomerMergeRequest(5L, 5L, true)))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> assertThat(e.getRuleId()).isEqualTo("BR-KH-11"));

        Customer bothWithAccount1 = onlineCustomer(5L, 50L, "Lê Thảo Vy", null);
        Customer bothWithAccount2 = onlineCustomer(10L, 100L, "Phạm Gia Huy", null);
        when(customers.findByIdForUpdate(5L)).thenReturn(Optional.of(bothWithAccount1));
        when(customers.findByIdForUpdate(10L)).thenReturn(Optional.of(bothWithAccount2));

        assertThatThrownBy(() -> service.merge(new CustomerMergeRequest(5L, 10L, true)))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> assertThat(e.getRuleId()).isEqualTo("BR-KH-11"));

        Customer validSource = counterCustomer(5L, "Đỗ Khánh Linh", "0901");
        when(customers.findByIdForUpdate(5L)).thenReturn(Optional.of(validSource));
        assertThatThrownBy(() -> service.merge(new CustomerMergeRequest(5L, 10L, false)))
                .isInstanceOfSatisfying(BusinessRuleViolationException.class, e -> assertThat(e.getRuleId()).isEqualTo("BR-KH-14"));
    }
}

