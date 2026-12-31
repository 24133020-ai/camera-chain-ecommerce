package com.camerachain.controller.user;

import com.camerachain.dto.CheckoutForm;
import com.camerachain.entity.*;
import com.camerachain.repository.DeliveryRepository;
import com.camerachain.repository.UserAddressRepository;
import com.camerachain.repository.VoucherRepository;
import com.camerachain.security.AppUserDetails;
import com.camerachain.service.BusinessException;
import com.camerachain.service.cart.CartService;
import com.camerachain.service.checkout.OrderService;
import com.camerachain.service.checkout.VnpayService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Controller
public class CheckoutController {

    private final CartService cartService;
    private final OrderService orderService;
    private final VnpayService vnpayService;
    private final UserAddressRepository addressRepository;
    private final DeliveryRepository deliveryRepository;
    private final VoucherRepository voucherRepository;

    public CheckoutController(CartService cartService,
                              OrderService orderService,
                              VnpayService vnpayService,
                              UserAddressRepository addressRepository,
                              DeliveryRepository deliveryRepository,
                              VoucherRepository voucherRepository) {
        this.cartService = cartService;
        this.orderService = orderService;
        this.vnpayService = vnpayService;
        this.addressRepository = addressRepository;
        this.deliveryRepository = deliveryRepository;
        this.voucherRepository = voucherRepository;
    }

    @GetMapping("/checkout")
    public String checkoutPage(@AuthenticationPrincipal AppUserDetails me, Model model, RedirectAttributes ra) {
        List<CartItem> selected = cartService.getSelectedItems(me.getId());
        if (selected.isEmpty()) {
            ra.addFlashAttribute("error", "Vui lòng chọn ít nhất 1 sản phẩm trong giỏ hàng để thanh toán");
            return "redirect:/cart";
        }
        List<UserAddress> addresses = addressRepository.findByUserIdOrderByDefaultAddressDescIdAsc(me.getId());
        List<Delivery> deliveries = deliveryRepository.findAll();
        BigDecimal subtotal = cartService.calculateSelectedSubtotal(me.getId());

        CheckoutForm form = new CheckoutForm();
        if (!addresses.isEmpty()) form.setAddressId(addresses.get(0).getId());
        if (!deliveries.isEmpty()) form.setDeliveryId(deliveries.get(0).getId());

        model.addAttribute("selectedItems", selected);
        model.addAttribute("subtotal", subtotal);
        model.addAttribute("addresses", addresses);
        model.addAttribute("deliveries", deliveries);
        model.addAttribute("vouchers", voucherRepository.findByActiveTrueOrderByEndAtAsc());
        model.addAttribute("paymentMethods", PaymentMethod.values());
        model.addAttribute("form", form);
        return "cart/checkout";
    }

    @PostMapping("/checkout/place")
    public String placeOrder(@AuthenticationPrincipal AppUserDetails me,
                             @Valid @ModelAttribute("form") CheckoutForm form,
                             BindingResult br,
                             HttpServletRequest request,
                             RedirectAttributes ra) {
        if (br.hasErrors()) {
            ra.addFlashAttribute("error", "Vui lòng điền đầy đủ thông tin nhận hàng và thanh toán");
            return "redirect:/checkout";
        }
        try {
            List<Order> orders = orderService.placeOrders(me.getId(), form);
            if (form.getPaymentMethod() == PaymentMethod.COD) {
                ra.addFlashAttribute("success", "Đặt hàng thành công " + orders.size() + " đơn hàng (COD)!");
                return "redirect:/user/orders";
            }
            BigDecimal grandTotal = orders.stream()
                    .map(Order::getTotal)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            String txnRef = orders.get(0).getVnpTxnRef();
            String paymentUrl = vnpayService.createPaymentUrl(
                    txnRef, grandTotal, "Thanh toan don hang Camera Chain " + txnRef, request.getRemoteAddr());
            return "redirect:" + paymentUrl;
        } catch (BusinessException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
            return "redirect:/checkout";
        }
    }

    @GetMapping("/checkout/vnpay-simulate")
    public String vnpaySimulate(@RequestParam String txnRef,
                                @RequestParam long amount,
                                Model model) {
        model.addAttribute("txnRef", txnRef);
        model.addAttribute("amount", amount);
        return "cart/vnpay-simulate";
    }

    @PostMapping("/checkout/vnpay-simulate")
    public String vnpaySimulateSubmit(@RequestParam String txnRef,
                                      @RequestParam boolean success,
                                      RedirectAttributes ra) {
        orderService.confirmVnpayPayment(txnRef, success);
        if (success) {
            ra.addFlashAttribute("success", "Thanh toán VNPay Sandbox thành công (mã GD: " + txnRef + ")!");
        } else {
            ra.addFlashAttribute("error", "Thanh toán VNPay đã bị hủy hoặc thất bại. Đơn hàng vẫn được lưu ở trạng thái chưa thanh toán.");
        }
        return "redirect:/user/orders";
    }

    @GetMapping("/checkout/vnpay-return")
    public String vnpayReturn(@RequestParam Map<String, String> params, RedirectAttributes ra) {
        String txnRef = params.get("vnp_TxnRef");
        String responseCode = params.get("vnp_ResponseCode");
        boolean valid = vnpayService.verifySignature(params);
        boolean success = valid && "00".equals(responseCode);
        if (txnRef != null) {
            orderService.confirmVnpayPayment(txnRef, success);
        }
        if (success) {
            ra.addFlashAttribute("success", "Thanh toán VNPay thành công!");
        } else {
            ra.addFlashAttribute("error", "Thanh toán VNPay không thành công (mã: " + responseCode + ").");
        }
        return "redirect:/user/orders";
    }

    @GetMapping("/user/orders")
    public String orderHistory(@AuthenticationPrincipal AppUserDetails me,
                               @RequestParam(required = false) OrderStatus status,
                               Model model) {
        model.addAttribute("orders", orderService.getUserOrders(me.getId(), status));
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", OrderStatus.values());
        return "cart/order-history";
    }

    @GetMapping("/user/orders/{id}")
    public String orderDetail(@AuthenticationPrincipal AppUserDetails me,
                              @PathVariable Long id,
                              Model model) {
        model.addAttribute("order", orderService.getUserOrderDetail(me.getId(), id));
        return "cart/order-detail";
    }

    @PostMapping("/user/orders/{id}/cancel")
    public String cancelOrder(@AuthenticationPrincipal AppUserDetails me,
                              @PathVariable Long id,
                              RedirectAttributes ra) {
        try {
            orderService.cancelOrder(me.getId(), id);
            ra.addFlashAttribute("success", "Đã hủy đơn hàng và hoàn lại tồn kho.");
        } catch (BusinessException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/user/orders/" + id;
    }

    @PostMapping("/user/orders/{id}/return")
    public String requestReturn(@AuthenticationPrincipal AppUserDetails me,
                                @PathVariable Long id,
                                @RequestParam(defaultValue = "Yêu cầu trả hàng / hoàn tiền") String reason,
                                RedirectAttributes ra) {
        try {
            orderService.requestReturn(me.getId(), id, reason);
            ra.addFlashAttribute("success", "Đã gửi yêu cầu trả hàng / hoàn tiền.");
        } catch (BusinessException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/user/orders/" + id;
    }

    @GetMapping("/user/orders/{id}/pay")
    public String retryPayment(@AuthenticationPrincipal AppUserDetails me,
                               @PathVariable Long id,
                               HttpServletRequest request,
                               RedirectAttributes ra) {
        Order order = orderService.getUserOrderDetail(me.getId(), id);
        if (order.getPaymentMethod() == PaymentMethod.COD
                || order.getPaymentStatus() == PaymentStatus.PAID
                || order.getStatus() == OrderStatus.CANCELLED) {
            ra.addFlashAttribute("error", "Đơn hàng này không thể thanh toán lại.");
            return "redirect:/user/orders/" + id;
        }
        String txnRef = order.getVnpTxnRef() != null ? order.getVnpTxnRef() : "CC" + System.currentTimeMillis() + me.getId();
        String paymentUrl = vnpayService.createPaymentUrl(
                txnRef, order.getTotal(), "Thanh toan lai don hang #" + order.getId(), request.getRemoteAddr());
        return "redirect:" + paymentUrl;
    }
}
