package com.camerachain.controller.user;

import com.camerachain.dto.CheckoutForm;
import com.camerachain.dto.CheckoutQuote;
import com.camerachain.entity.*;
import com.camerachain.repository.DeliveryRepository;
import com.camerachain.repository.UserAddressRepository;
import com.camerachain.repository.VoucherRepository;
import com.camerachain.security.AppUserDetails;
import com.camerachain.service.BusinessException;
import com.camerachain.service.NotFoundException;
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
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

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
        List<Delivery> deliveries = deliveryRepository.findByActiveTrueAndDeletedFalse();
        BigDecimal subtotal = cartService.calculateSelectedSubtotal(me.getId());

        CheckoutForm form = new CheckoutForm();
        if (!addresses.isEmpty()) form.setAddressId(addresses.get(0).getId());
        if (!deliveries.isEmpty()) form.setDeliveryId(deliveries.get(0).getId());

        model.addAttribute("selectedItems", selected);
        model.addAttribute("subtotal", subtotal);
        model.addAttribute("addresses", addresses);
        model.addAttribute("deliveries", deliveries);
        model.addAttribute("vouchers", voucherRepository.findByActiveTrueOrderByEndAtAsc());
        model.addAttribute("paymentMethods", List.of(PaymentMethod.COD, PaymentMethod.VNPAY));
        model.addAttribute("form", form);
        return "cart/checkout";
    }

    @GetMapping("/checkout/quote")
    @ResponseBody
    public ResponseEntity<?> quote(@AuthenticationPrincipal AppUserDetails me, @ModelAttribute CheckoutForm form) {
        try {
            CheckoutQuote quote = orderService.quote(me.getId(), form);
            return ResponseEntity.ok(quote);
        } catch (BusinessException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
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
    public String vnpaySimulate(@AuthenticationPrincipal AppUserDetails me, @RequestParam String txnRef, Model model) {
        requireSimulation();
        model.addAttribute("txnRef", txnRef);
        model.addAttribute("amount", orderService.getPaymentTotal(me.getId(), txnRef));
        return "cart/vnpay-simulate";
    }

    @PostMapping("/checkout/vnpay-simulate")
    public String vnpaySimulateSubmit(@AuthenticationPrincipal AppUserDetails me,
                                      @RequestParam String txnRef, @RequestParam boolean success,
                                      RedirectAttributes ra) {
        requireSimulation();
        BigDecimal amount = orderService.getPaymentTotal(me.getId(), txnRef);
        if (success) {
            orderService.confirmVnpayPayment(me.getId(), txnRef, amount);
            ra.addFlashAttribute("success", "Đã mô phỏng thanh toán VNPay thành công.");
        } else {
            ra.addFlashAttribute("error", "Thanh toán mô phỏng đã hủy. Đơn hàng vẫn chưa thanh toán.");
        }
        return "redirect:/user/orders";
    }

    private void requireSimulation() {
        if (vnpayService.isSandboxConfigured()) throw new NotFoundException("Trang mô phỏng không khả dụng");
    }

    @GetMapping("/checkout/vnpay-return")
    public String vnpayReturn(@AuthenticationPrincipal AppUserDetails me, @RequestParam Map<String, String> params,
                              RedirectAttributes ra) {
        if (vnpayService.verifySignature(params) && "00".equals(params.get("vnp_ResponseCode"))
                && "00".equals(params.get("vnp_TransactionStatus"))) {
            try {
                String encodedAmount = params.getOrDefault("vnp_Amount", "");
                if (!encodedAmount.matches("[0-9]{1,17}")) throw new BusinessException("Số tiền VNPay không hợp lệ");
                orderService.confirmVnpayPayment(me.getId(), params.get("vnp_TxnRef"),
                        new BigDecimal(encodedAmount).movePointLeft(2));
                ra.addFlashAttribute("success", "Thanh toán VNPay thành công!");
            } catch (BusinessException ex) {
                ra.addFlashAttribute("error", ex.getMessage());
            }
        } else {
            ra.addFlashAttribute("error", "Chưa xác nhận được giao dịch VNPay.");
        }
        return "redirect:/user/orders";
    }

    @GetMapping("/checkout/vnpay-ipn")
    @ResponseBody
    public ResponseEntity<Map<String, String>> vnpayIpn(@RequestParam Map<String, String> params) {
        if (!vnpayService.verifySignature(params)) {
            return ResponseEntity.ok(Map.of("RspCode", "97", "Message", "Invalid signature"));
        }
        if (!"00".equals(params.get("vnp_ResponseCode")) || !"00".equals(params.get("vnp_TransactionStatus"))) {
            return ResponseEntity.ok(Map.of("RspCode", "00", "Message", "Payment not completed"));
        }
        try {
            String encodedAmount = params.getOrDefault("vnp_Amount", "");
            if (!encodedAmount.matches("[0-9]{1,17}")) {
                return ResponseEntity.ok(Map.of("RspCode", "04", "Message", "Invalid amount"));
            }
            orderService.confirmVnpayIpn(params.get("vnp_TxnRef"),
                    new BigDecimal(encodedAmount).movePointLeft(2));
            return ResponseEntity.ok(Map.of("RspCode", "00", "Message", "Confirm Success"));
        } catch (NotFoundException ex) {
            return ResponseEntity.ok(Map.of("RspCode", "01", "Message", "Order not found"));
        } catch (BusinessException ex) {
            return ResponseEntity.ok(Map.of("RspCode", "04", "Message", ex.getMessage()));
        }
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
                                @RequestParam String reason,
                                @RequestParam(required = false) MultipartFile image,
                                RedirectAttributes ra) {
        try {
            orderService.requestReturn(me.getId(), id, reason, image);
            ra.addFlashAttribute("success", "Đã gửi yêu cầu trả hàng / hoàn tiền.");
        } catch (BusinessException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/user/orders/" + id;
    }

    @PostMapping("/user/orders/{id}/pay")
    public String retryPayment(@AuthenticationPrincipal AppUserDetails me,
                               @PathVariable Long id,
                               HttpServletRequest request,
                               RedirectAttributes ra) {
        try {
            Order order = orderService.retryVnpayPayment(me.getId(), id);
            String paymentUrl = vnpayService.createPaymentUrl(order.getVnpTxnRef(), order.getTotal(),
                    "Thanh toan lai don hang #" + order.getId(), request.getRemoteAddr());
            return "redirect:" + paymentUrl;
        } catch (BusinessException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
            return "redirect:/user/orders/" + id;
        }
    }
}
