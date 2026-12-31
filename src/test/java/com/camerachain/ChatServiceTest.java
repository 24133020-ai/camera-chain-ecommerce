package com.camerachain;

import com.camerachain.dto.CheckoutForm;
import com.camerachain.entity.PaymentMethod;
import com.camerachain.repository.*;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.cart.CartService;
import com.camerachain.service.checkout.OrderService;
import com.camerachain.service.realtime.ChatService;
import com.camerachain.service.realtime.NotifyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext
@EnabledIfEnvironmentVariable(named = "CAMERA_CHAIN_TEST_DB_PASSWORD", matches = ".+")
class ChatServiceTest {
    @Autowired ChatService chat;
    @Autowired NotifyService notifications;
    @Autowired UserRepository users;
    @Autowired StoreRepository stores;
    @Autowired ProductRepository products;
    @Autowired UserAddressRepository addresses;
    @Autowired DeliveryRepository deliveries;
    @Autowired CartService carts;
    @Autowired OrderService checkout;

    @Test
    void conversationIsVisibleOnlyToItsBuyerAndShop() {
        Long buyer = user("user");
        Long owner = user("vendor1");
        Long outsider = user("vendor2");
        Long store = stores.findByOwnerIdOrderById(owner).get(0).getId();
        assertThatThrownBy(() -> chat.send(owner, store, buyer, "Chào bạn")).isInstanceOf(NotFoundException.class);

        chat.send(buyer, store, null, "Cửa hàng còn máy này không?");
        chat.send(buyer, store, null, "Tôi muốn xem thêm ảnh");
        assertThat(notifications.list(owner).unread()).isEqualTo(1);
        assertThat(chat.customers(owner, store)).extracting(ChatMessageRepository.Customer::getId).containsExactly(buyer);
        assertThatThrownBy(() -> chat.history(outsider, store, buyer)).isInstanceOf(NotFoundException.class);
        assertThat(chat.history(outsider, store, null)).isEmpty();

        chat.markRead(owner, store, buyer);
        chat.send(owner, store, buyer, "Cửa hàng còn máy.");
        assertThat(chat.history(buyer, store, null)).extracting(ChatService.Message::senderId)
                .containsExactly(buyer, buyer, owner);
        assertThat(notifications.list(buyer).items()).anyMatch(item -> item.link().equals("/messages/shop/" + store));
        notifications.markRead(buyer);
        assertThat(notifications.list(buyer).unread()).isZero();
    }

    @Test
    void orderNotificationIsPersistedWithTheOrder() {
        Long buyer = user("user2");
        Long owner = user("vendor2");
        Long store = stores.findByOwnerIdOrderById(owner).get(0).getId();
        var product = products.findByStoreIdOrderByIdDesc(store, org.springframework.data.domain.PageRequest.of(0, 1))
                .getContent().get(0);
        carts.addItem(buyer, product.getId(), null, 1);
        var form = new CheckoutForm();
        form.setAddressId(addresses.findByUserIdOrderByDefaultAddressDescIdAsc(buyer).get(0).getId());
        form.setDeliveryId(deliveries.findByActiveTrueAndDeletedFalse().get(0).getId());
        form.setPaymentMethod(PaymentMethod.COD);
        Long orderId = checkout.placeOrders(buyer, form).get(0).getId();
        assertThat(notifications.list(owner).items())
                .anyMatch(item -> item.link().equals("/vendor/orders/" + orderId + "?storeId=" + store));
    }

    private Long user(String name) {
        return users.findByEmailIgnoreCase(name + "@camera.test").orElseThrow().getId();
    }
}
