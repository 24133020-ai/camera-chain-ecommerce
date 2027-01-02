package com.camerachain;

import com.camerachain.dto.*;
import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.auth.AuthService;
import com.camerachain.service.catalog.ProductQueryService;
import com.camerachain.service.catalog.ReviewService;
import com.camerachain.service.user.InteractionService;
import com.camerachain.service.user.ProfileService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext
@Transactional
@EnabledIfEnvironmentVariable(named = "CAMERA_CHAIN_TEST_DB_PASSWORD", matches = ".+")
class AccountAndCatalogTest {
    @Autowired AuthService auth;
    @Autowired OtpTokenRepository otpTokens;
    @Autowired PasswordEncoder encoder;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired StoreRepository stores;
    @Autowired ProfileService profiles;
    @Autowired InteractionService interactions;
    @Autowired ReviewService reviews;
    @Autowired ProductQueryService catalog;

    @Test
    void registrationRequiresOtpAndPasswordResetIsSingleUse() {
        RegisterForm reg = new RegisterForm();
        reg.setFullName("Người Dùng Mới");
        reg.setEmail("new-user@camera.test");
        reg.setPassword("NewUser@123");
        reg.setConfirmPassword("NewUser@123");
        auth.register(reg);
        User created = users.findByEmailIgnoreCase("new-user@camera.test").orElseThrow();
        assertThat(created.isEnabled()).isFalse();
        assertThatThrownBy(() -> auth.authenticate("new-user@camera.test", "NewUser@123"))
                .isInstanceOf(BusinessException.class);

        useOtp("new-user@camera.test", OtpType.REGISTER, "123456");
        auth.verifyRegistration("new-user@camera.test", "123456");
        assertThat(auth.authenticate("new-user@camera.test", "NewUser@123")).isNotNull();

        auth.requestPasswordReset("new-user@camera.test");
        useOtp("new-user@camera.test", OtpType.RESET_PASSWORD, "654321");
        ResetForm reset = new ResetForm();
        reset.setEmail("new-user@camera.test");
        reset.setOtp("654321");
        reset.setPassword("ResetUser@123");
        reset.setConfirmPassword("ResetUser@123");
        int versionBefore = users.findByEmailIgnoreCase("new-user@camera.test").orElseThrow().getTokenVersion();
        auth.resetPassword(reset);
        assertThatThrownBy(() -> auth.authenticate("new-user@camera.test", "NewUser@123"))
                .isInstanceOf(BusinessException.class);
        assertThat(auth.authenticate("new-user@camera.test", "ResetUser@123")).isNotNull();
        assertThat(users.findByEmailIgnoreCase("new-user@camera.test").orElseThrow().getTokenVersion())
                .isEqualTo(versionBefore + 1);
        assertThatThrownBy(() -> auth.resetPassword(reset)).isInstanceOf(BusinessException.class);
    }

    @Test
    void addressesAreOwnedAndCappedAtSix() {
        Long buyer = userId("user");
        Long other = userId("user2");
        UserAddress first = profiles.addresses(buyer).get(0);
        assertThatThrownBy(() -> profiles.getAddress(other, first.getId())).isInstanceOf(NotFoundException.class);

        int existing = profiles.addresses(buyer).size();
        for (int i = existing; i < 6; i++) {
            profiles.saveAddress(buyer, address("Địa chỉ " + i));
        }
        assertThatThrownBy(() -> profiles.saveAddress(buyer, address("Địa chỉ thừa")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void favoritesFollowsViewsAndReviewsStayScopedToBuyer() {
        Long buyer = userId("user");
        Long other = userId("user2");
        Product product = catalog.bestSellers(0).getContent().get(0);
        Long storeId = product.getStore().getId();

        assertThat(interactions.isFavorite(buyer, product.getId())).isFalse();
        assertThat(interactions.toggleFavorite(buyer, product.getId())).isTrue();
        assertThat(interactions.isFavorite(other, product.getId())).isFalse();
        assertThat(interactions.toggleFavorite(buyer, product.getId())).isFalse();

        assertThat(interactions.toggleFollow(buyer, storeId)).isTrue();
        assertThat(interactions.isFollowing(other, storeId)).isFalse();
        assertThat(interactions.followedStores(buyer)).extracting(Store::getId).contains(storeId);
        interactions.recordView(buyer, product.getId());
        assertThat(interactions.viewed(buyer, 0).getContent()).extracting(Product::getId).contains(product.getId());

        Long itemId = reviews.reviewableOrderItem(buyer, product.getId());
        assertThat(itemId).isNotNull();
        ReviewForm shortForm = new ReviewForm();
        shortForm.setOrderItemId(itemId);
        shortForm.setRating(5);
        shortForm.setContent("Quá ngắn");
        assertThatThrownBy(() -> reviews.create(buyer, shortForm)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> reviews.create(other, shortForm)).isInstanceOf(BusinessException.class);

        ReviewForm form = new ReviewForm();
        form.setOrderItemId(itemId);
        form.setRating(4);
        form.setContent("Sản phẩm dùng rất ổn định, giao hàng nhanh và đóng gói kỹ lưỡng, sẽ ủng hộ lần sau.");
        assertThat(reviews.create(buyer, form)).isEqualTo(product.getId());
        assertThatThrownBy(() -> reviews.create(buyer, form)).isInstanceOf(BusinessException.class);
    }

    @Test
    void hiddenProductsAreNotPubliclyVisible() {
        Product product = catalog.bestSellers(0).getContent().get(0);
        product.setStatus(ProductStatus.PENDING);
        products.saveAndFlush(product);
        assertThatThrownBy(() -> catalog.getVisible(product.getId())).isInstanceOf(NotFoundException.class);
        SearchCriteria criteria = new SearchCriteria();
        criteria.setQ(product.getName());
        assertThat(catalog.search(criteria).getContent()).extracting(Product::getId).doesNotContain(product.getId());
    }

    private void useOtp(String email, OtpType type, String code) {
        OtpToken token = otpTokens.findFirstByEmailAndTypeOrderByIdDesc(email, type).orElseThrow();
        token.setOtpCode(encoder.encode(code));
        otpTokens.saveAndFlush(token);
    }

    private Long userId(String name) {
        return users.findByEmailIgnoreCase(name + "@camera.test").orElseThrow().getId();
    }

    private AddressForm address(String detail) {
        AddressForm form = new AddressForm();
        form.setRecipientName("Người Nhận");
        form.setPhone("0901234567");
        form.setProvince("TP. Hồ Chí Minh");
        form.setDistrict("TP. Thủ Đức");
        form.setWard("Phường Linh Chiểu");
        form.setDetail(detail);
        return form;
    }
}
