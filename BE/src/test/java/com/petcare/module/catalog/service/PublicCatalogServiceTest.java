package com.petcare.module.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import com.petcare.module.branch.api.BranchQueryApi;
import com.petcare.module.branch.api.BranchQueryApi.BranchSummary;
import com.petcare.module.branch.api.BranchQueryApi.BranchStatus;
import com.petcare.module.catalog.api.ProductType;
import com.petcare.module.catalog.api.ServiceGroup;
import com.petcare.module.catalog.dto.KennelTypeSpec;
import com.petcare.module.catalog.dto.PublicProductResponse;
import com.petcare.module.catalog.dto.PublicServiceResponse;
import com.petcare.module.catalog.entity.KennelType;
import com.petcare.module.catalog.entity.Product;
import com.petcare.module.catalog.entity.ProductCategory;
import com.petcare.module.catalog.entity.Service;
import com.petcare.module.catalog.mapper.CatalogMapper;
import com.petcare.module.catalog.repository.KennelTypeRepository;
import com.petcare.module.catalog.repository.ProductCategoryRepository;
import com.petcare.module.catalog.repository.ProductRepository;
import com.petcare.module.catalog.repository.ServiceRepository;
import com.petcare.module.customer.api.Species;
import com.petcare.module.inventory.api.StockQueryApi;
import com.petcare.platform.exception.ResourceNotFoundException;
import com.petcare.platform.model.PageResponse;

/**
 * Trang công khai dịch vụ / sản phẩm (UC15, UC16; BR-CK-01, BR-CK-02, BR-CK-03, BR-SP-01). Điều kiện trong
 * {@code Specification} (đang kinh doanh, không kê đơn, không INPATIENT) chạy trên DB nên do IT kiểm; ở đây kiểm phần
 * ghép trong service: chi nhánh bật dịch vụ, hiển thị giá, chi nhánh còn hàng không có số lượng.
 */
@SuppressWarnings("unchecked")
class PublicCatalogServiceTest {

    private static final long BRANCH_A = 1L;
    private static final long BRANCH_B = 2L;
    private static final long BRANCH_CLOSED = 3L;

    private final ServiceRepository services = mock(ServiceRepository.class);
    private final KennelTypeRepository kennelTypes = mock(KennelTypeRepository.class);
    private final ProductRepository products = mock(ProductRepository.class);
    private final ProductCategoryRepository categories = mock(ProductCategoryRepository.class);
    private final CatalogMapper mapper = mock(CatalogMapper.class);
    private final BranchQueryApi branches = mock(BranchQueryApi.class);
    private final StockQueryApi stock = mock(StockQueryApi.class);

    private final PublicCatalogService service = new PublicCatalogService(services, kennelTypes, products, categories,
            mapper, branches, stock);

    @BeforeEach
    void setUp() {
        when(branches.listActiveBranches()).thenReturn(List.of(branch(BRANCH_A, BranchStatus.ACTIVE),
                branch(BRANCH_B, BranchStatus.ACTIVE)));
        when(categories.findAll(any(Specification.class))).thenReturn(List.of(category(5L, "Thức ăn", true)));
    }

    // ------------------------------------------------------------------ dịch vụ (BR-CK-01, BR-CK-02)

    @Test
    @DisplayName("BR-CK-02: dịch vụ khám hiển thị giá \"Từ X đ\" (priceIsFrom) kèm danh sách chi nhánh đang bật")
    void medicalServiceShowsTheFromPriceAndItsBranches() {
        Service exam = service(100L, "Khám tổng quát", ServiceGroup.MEDICAL, 150_000L, true);
        when(services.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of(exam));
        when(branches.findActiveBranchIdsEnablingServices(List.of(100L))).thenReturn(Map.of(100L, List.of(BRANCH_A, BRANCH_B)));

        List<PublicServiceResponse> result = service.listServices(null, null);

        assertThat(result).singleElement().satisfies(r -> {
            assertThat(r.price()).isEqualTo(150_000L);
            assertThat(r.priceIsFrom()).isTrue();
            assertThat(r.kennelType()).isNull();
            assertThat(r.branchIds()).containsExactly(BRANCH_A, BRANCH_B);
        });
    }

    @Test
    @DisplayName("BR-CK-02: loại chuồng (BOARDING) hiển thị giá theo đêm kèm thông số chuồng, giá không phải \"Từ\"")
    void boardingServiceShowsTheNightlyPriceWithKennelSpec() {
        Service kennel = service(200L, "Chuồng mèo nhỏ", ServiceGroup.BOARDING, 120_000L, false);
        KennelType type = new KennelType(200L, Species.CAT, new BigDecimal("6.00"));
        KennelTypeSpec spec = new KennelTypeSpec(Species.CAT, new BigDecimal("6.00"));
        when(services.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of(kennel));
        when(branches.findActiveBranchIdsEnablingServices(any())).thenReturn(Map.of(200L, List.of(BRANCH_A)));
        when(kennelTypes.findAllById(List.of(200L))).thenReturn(List.of(type));
        when(mapper.toSpec(type)).thenReturn(spec);

        PublicServiceResponse r = service.listServices(ServiceGroup.BOARDING, null).get(0);

        assertThat(r.price()).isEqualTo(120_000L);
        assertThat(r.priceIsFrom()).isFalse();
        assertThat(r.kennelType()).isEqualTo(spec);
    }

    @Test
    @DisplayName("BR-CK-01: dịch vụ không bật ở chi nhánh ACTIVE nào bị ẩn; lọc chi nhánh chỉ giữ dịch vụ bật tại đó")
    void servicesWithoutAnActiveBranchAreHiddenAndBranchFilterApplies() {
        Service a = service(100L, "Khám", ServiceGroup.MEDICAL, 150_000L, true);
        Service b = service(101L, "Tắm", ServiceGroup.GROOMING, 80_000L, true);
        Service c = service(102L, "Cạo lông", ServiceGroup.GROOMING, 90_000L, true);
        when(services.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of(a, b, c));
        when(branches.findActiveBranchIdsEnablingServices(any()))
                .thenReturn(Map.of(100L, List.of(BRANCH_A), 101L, List.of(BRANCH_B), 102L, List.of()));

        assertThat(service.listServices(null, null)).extracting(PublicServiceResponse::serviceId)
                .containsExactly(100L, 101L);
        assertThat(service.listServices(null, BRANCH_B)).extracting(PublicServiceResponse::serviceId)
                .containsExactly(101L);
    }

    @Test
    @DisplayName("BR-CK-01: không có dịch vụ đang kinh doanh → danh sách rỗng, không hỏi chi nhánh")
    void noActiveServiceSkipsTheBranchLookup() {
        when(services.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of());

        assertThat(service.listServices(null, null)).isEmpty();
        verifyNoInteractions(branches, kennelTypes);
    }

    // ------------------------------------------------------------------ sản phẩm (BR-CK-01, BR-CK-03)

    @Test
    @DisplayName("BR-CK-03: chi nhánh còn hàng chỉ gồm chi nhánh ACTIVE và không trả số lượng; hàng GOODS mua online được")
    void productListsOnlyActiveBranchesInStockWithoutQuantities() {
        Product food = product(30L, ProductType.GOODS, false, true);
        when(products.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(food), (Pageable) inv.getArgument(1), 1));
        when(stock.branchIdsWithAvailableStock(List.of(30L))).thenReturn(Map.of(30L, List.of(BRANCH_A, BRANCH_CLOSED)));

        PageResponse<PublicProductResponse> page = service.listProducts(null, null, null, 0, 20);

        assertThat(page.content()).singleElement().satisfies(p -> {
            assertThat(p.inStockBranchIds()).containsExactly(BRANCH_A);
            assertThat(p.categoryName()).isEqualTo("Thức ăn");
            assertThat(p.price()).isEqualTo(30_000L);
            assertThat(p.purchasableOnline()).isTrue();
        });
        assertThat(PublicProductResponse.class.getRecordComponents()).extracting(c -> c.getName())
                .doesNotContain("quantity", "availableQuantity", "stock");
    }

    @Test
    @DisplayName("BR-CK-03: lọc theo chi nhánh không ACTIVE (hoặc không có) → rỗng, không truy vấn tồn hay sản phẩm")
    void branchFilterOnAnInactiveBranchReturnsNothing() {
        when(branches.findBranch(BRANCH_CLOSED)).thenReturn(Optional.of(branch(BRANCH_CLOSED, BranchStatus.SUSPENDED)));
        when(branches.findBranch(99L)).thenReturn(Optional.empty());

        assertThat(service.listProducts(null, null, BRANCH_CLOSED, 0, 20).content()).isEmpty();
        assertThat(service.listProducts(null, null, 99L, 0, 20).content()).isEmpty();
        verify(stock, never()).productIdsWithAvailableStock(anyLong());
        verifyNoInteractions(products);
    }

    @Test
    @DisplayName("BR-CK-03: chi nhánh ACTIVE nhưng không còn hàng gì (tồn khả dụng = 0) → rỗng, không truy vấn sản phẩm")
    void activeBranchWithoutAvailableStockReturnsNothing() {
        when(branches.findBranch(BRANCH_A)).thenReturn(Optional.of(branch(BRANCH_A, BranchStatus.ACTIVE)));
        when(stock.productIdsWithAvailableStock(BRANCH_A)).thenReturn(Set.of());

        assertThat(service.listProducts(null, null, BRANCH_A, 0, 20).content()).isEmpty();
        verifyNoInteractions(products);
    }

    @Test
    @DisplayName("BR-CK-01: không còn danh mục đang dùng → rỗng; page âm = 0, size kẹp 100")
    void noActiveCategoryReturnsNothingAndPagingIsClamped() {
        when(categories.findAll(any(Specification.class))).thenReturn(List.of());
        assertThat(service.listProducts(null, null, null, 0, 20).content()).isEmpty();
        verifyNoInteractions(products);

        when(categories.findAll(any(Specification.class))).thenReturn(List.of(category(5L, "Thức ăn", true)));
        when(products.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<Product>(List.of(), (Pageable) inv.getArgument(1), 0));
        service.listProducts("  pate  ", null, null, -2, 1000);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(products).findAll(any(Specification.class), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
        verify(stock, never()).branchIdsWithAvailableStock(any(java.util.Collection.class));
    }

    @Test
    @DisplayName("BR-SP-01 + BR-CK-01: chi tiết thuốc kê đơn, sản phẩm ngừng bán, danh mục ẩn → cùng một 404")
    void productDetailHidesPrescriptionInactiveAndHiddenCategory() {
        when(products.findById(31L)).thenReturn(Optional.of(product(31L, ProductType.DRUG, true, true)));
        when(products.findById(32L)).thenReturn(Optional.of(product(32L, ProductType.GOODS, false, false)));
        when(products.findById(33L)).thenReturn(Optional.of(product(33L, ProductType.GOODS, false, true)));
        when(categories.findById(5L)).thenReturn(Optional.of(category(5L, "Thức ăn", false)));

        for (long id : new long[] {31L, 32L, 33L, 34L}) {
            assertThatThrownBy(() -> service.getProduct(id)).isInstanceOf(ResourceNotFoundException.class);
        }
        verifyNoInteractions(stock);
    }

    @Test
    @DisplayName("BR-CK-03: chi tiết sản phẩm hết hàng ở mọi chi nhánh vẫn hiển thị, danh sách chi nhánh rỗng; thuốc không mua online")
    void productDetailWithoutStockHasNoBranches() {
        when(products.findById(35L)).thenReturn(Optional.of(product(35L, ProductType.DRUG, false, true)));
        when(categories.findById(5L)).thenReturn(Optional.of(category(5L, "Thức ăn", true)));
        when(stock.branchIdsWithAvailableStock(List.of(35L))).thenReturn(Map.of());

        PublicProductResponse p = service.getProduct(35L);

        assertThat(p.inStockBranchIds()).isEmpty();
        assertThat(p.purchasableOnline()).isFalse();
    }

    // ------------------------------------------------------------------ dựng dữ liệu

    private static BranchSummary branch(long id, BranchStatus status) {
        return new BranchSummary(id, "CN" + id, "addr", "0900000000", status, false);
    }

    private static Service service(long id, String name, ServiceGroup group, long price, boolean priceIsFrom) {
        Service s = new Service(name, group, null, price, priceIsFrom, null);
        ReflectionTestUtils.setField(s, "id", id);
        return s;
    }

    private static ProductCategory category(long id, String name, boolean active) {
        ProductCategory c = new ProductCategory(name);
        ReflectionTestUtils.setField(c, "id", id);
        ReflectionTestUtils.setField(c, "active", active);
        return c;
    }

    private static Product product(long id, ProductType type, boolean prescription, boolean active) {
        Product p = new Product(5L, "SKU" + id, "SP" + id, type, prescription, false, null, "gói", 30_000L, null, null);
        ReflectionTestUtils.setField(p, "id", id);
        ReflectionTestUtils.setField(p, "active", active);
        return p;
    }
}
