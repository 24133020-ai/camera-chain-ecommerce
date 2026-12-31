package com.camerachain.dto;

import com.camerachain.entity.PaymentMethod;
import jakarta.validation.constraints.NotNull;

public class CheckoutForm {
    @NotNull(message = "Vui lòng chọn địa chỉ nhận hàng")
    private Long addressId;

    @NotNull(message = "Vui lòng chọn đơn vị vận chuyển")
    private Long deliveryId;

    @NotNull(message = "Vui lòng chọn phương thức thanh toán")
    private PaymentMethod paymentMethod = PaymentMethod.COD;

    private String voucherCode;

    public Long getAddressId() { return addressId; }
    public void setAddressId(Long addressId) { this.addressId = addressId; }
    public Long getDeliveryId() { return deliveryId; }
    public void setDeliveryId(Long deliveryId) { this.deliveryId = deliveryId; }
    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(PaymentMethod paymentMethod) { this.paymentMethod = paymentMethod; }
    public String getVoucherCode() { return voucherCode; }
    public void setVoucherCode(String voucherCode) { this.voucherCode = voucherCode; }
}
