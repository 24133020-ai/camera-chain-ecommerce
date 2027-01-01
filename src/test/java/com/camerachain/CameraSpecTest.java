package com.camerachain;

import com.camerachain.dto.GearBuildRequest;
import com.camerachain.dto.vendor.VendorForms.ProductEdit;
import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.FileStorageService;
import com.camerachain.service.cart.CartService;
import com.camerachain.service.gear.CompatibilityService;
import com.camerachain.service.vendor.StoreService;
import com.camerachain.service.vendor.VendorProductService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CameraSpecTest {
    private final StoreService stores = mock(StoreService.class);
    private final ProductRepository products = mock(ProductRepository.class);
    private final CategoryRepository categories = mock(CategoryRepository.class);
    private final VendorProductService vendor = new VendorProductService(stores, products, categories,
            mock(StyleValueRepository.class), mock(FileStorageService.class));

    CameraSpecTest() {
        when(stores.requireAccess(1L, 2L)).thenReturn(new Store());
        when(categories.findById(3L)).thenReturn(Optional.of(new Category()));
        when(products.save(any(Product.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void rejectsMissingFieldsForEachComponentType() {
        for (ComponentType type : List.of(ComponentType.BODY, ComponentType.LENS, ComponentType.ADAPTER,
                ComponentType.FILTER, ComponentType.FLASH)) {
            assertThatThrownBy(() -> vendor.save(1L, 2L, null, form(type, null, null, null, null, null)))
                    .as(type.name()).isInstanceOf(BusinessException.class);
        }
        assertThat(vendor.save(1L, 2L, null, form(ComponentType.ACCESSORY, null, null, null, null, null)))
                .isNotNull();
    }

    @Test
    void validatesBothAdapterEndsAndCardSlot() {
        assertThatThrownBy(() -> vendor.save(1L, 2L, null,
                form(ComponentType.ADAPTER, "Sony E", "Sony E", null, null, null)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> vendor.save(1L, 2L, null,
                form(ComponentType.BODY, "Sony E", null, "Full-Frame", "NP-FZ100", "SD UNKNOWN")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void normalizedVendorBatteryMatchesInGearBuilder() {
        Product body = vendor.save(1L, 2L, null,
                form(ComponentType.BODY, "Sony E", null, "Full-Frame", "np fz100", "SD UHS-II"));
        Product accessory = vendor.save(1L, 2L, null,
                form(ComponentType.ACCESSORY, null, null, null, "NP-FZ100", null));
        var specs = mock(ProductCameraSpecRepository.class);
        when(specs.findByProductId(10L)).thenReturn(Optional.of(body.getSpec()));
        when(specs.findByProductId(11L)).thenReturn(Optional.of(accessory.getSpec()));

        var gear = new CompatibilityService(products, specs, mock(GearBuildRepository.class),
                mock(UserRepository.class), mock(CartService.class));
        var request = new GearBuildRequest();
        request.setBodyId(10L);
        request.setAccessoryId(11L);
        assertThat(body.getSpec().getBatteryCode()).isEqualTo("NP-FZ100");
        assertThat(gear.evaluate(request).issues()).anyMatch(issue ->
                issue.category().equals("Pin dự phòng") && issue.level().equals("OK"));
    }

    @Test
    void gearBuilderOnlyOffersAndAcceptsVisibleParts() {
        Product visible = gearPart(20L, ComponentType.BODY, ProductStatus.APPROVED, true, StoreStatus.APPROVED, false);
        Product pending = gearPart(21L, ComponentType.BODY, ProductStatus.PENDING, true, StoreStatus.APPROVED, false);
        Product bannedStore = gearPart(22L, ComponentType.LENS, ProductStatus.APPROVED, true, StoreStatus.BANNED, false);
        Product hiddenCategory = gearPart(23L, ComponentType.LENS, ProductStatus.APPROVED, true, StoreStatus.APPROVED, true);

        var specs = mock(ProductCameraSpecRepository.class);
        when(specs.findByComponentType(ComponentType.BODY)).thenReturn(List.of(visible.getSpec(), pending.getSpec()));
        when(specs.findByComponentType(ComponentType.LENS))
                .thenReturn(List.of(bannedStore.getSpec(), hiddenCategory.getSpec()));
        var repository = mock(ProductRepository.class);
        when(repository.findById(20L)).thenReturn(Optional.of(visible));
        when(repository.findById(21L)).thenReturn(Optional.of(pending));
        when(repository.findById(22L)).thenReturn(Optional.of(bannedStore));
        var users = mock(UserRepository.class);
        when(users.findById(1L)).thenReturn(Optional.of(new User()));
        var builds = mock(GearBuildRepository.class);
        when(builds.save(any(GearBuild.class))).thenAnswer(call -> call.getArgument(0));
        var cart = mock(CartService.class);
        var gear = new CompatibilityService(repository, specs, builds, users, cart);

        assertThat(gear.listByType(ComponentType.BODY)).containsExactly(visible.getSpec());
        assertThat(gear.listByType(ComponentType.LENS)).isEmpty();

        var req = new GearBuildRequest();
        req.setBodyId(20L);
        assertThat(gear.saveBuild(1L, req)).isNotNull();

        req.setBodyId(21L);
        assertThatThrownBy(() -> gear.saveBuild(1L, req)).isInstanceOf(BusinessException.class);
        req.setBodyId(20L);
        req.setLensId(20L);
        assertThatThrownBy(() -> gear.saveBuild(1L, req)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> gear.addBuildToCart(1L, req)).isInstanceOf(BusinessException.class);
        verify(cart, never()).addItem(any(), any(), any(), anyInt());

        req.setLensId(null);
        assertThat(gear.addBuildToCart(1L, req)).isEqualTo(1);
        verify(cart).addItem(1L, 20L, null, 1);
    }

    private Product gearPart(Long id, ComponentType type, ProductStatus status, boolean active,
                             StoreStatus storeStatus, boolean categoryDeleted) {
        Category category = new Category();
        category.setDeleted(categoryDeleted);
        Store store = new Store();
        store.setStatus(storeStatus);
        Product p = new Product();
        p.setId(id);
        p.setName("Linh kiện " + id);
        p.setPrice(BigDecimal.TEN);
        p.setStatus(status);
        p.setActive(active);
        p.setStore(store);
        p.setCategory(category);
        ProductCameraSpec spec = new ProductCameraSpec();
        spec.setProduct(p);
        spec.setComponentType(type);
        p.setSpec(spec);
        return p;
    }

    private ProductEdit form(ComponentType type, String mount, String targetMount, String sensor,
                             String battery, String cards) {
        return new ProductEdit("Thiết bị thử", null, 3L, BigDecimal.TEN, null, 1, null, null, null,
                type, "Sony", mount, targetMount, sensor, null, null, battery, cards, null, null, 300);
    }
}
