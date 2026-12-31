package com.camerachain.service.checkout;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class VnpayService {

    @Value("${app.vnpay.tmn-code:DEMO_TMN}")
    private String tmnCode;

    @Value("${app.vnpay.hash-secret:DEMO_SECRET_KEY}")
    private String hashSecret;

    @Value("${app.vnpay.pay-url:https://sandbox.vnpayment.vn/paymentv2/vpcpay.html}")
    private String payUrl;

    @Value("${app.vnpay.return-url:http://localhost:8080/checkout/vnpay-return}")
    private String returnUrl;

    public boolean isSandboxConfigured() {
        return tmnCode != null && !tmnCode.isBlank() && !tmnCode.equals("DEMO_TMN")
                && hashSecret != null && !hashSecret.isBlank() && !hashSecret.equals("DEMO_SECRET_KEY");
    }

    public String createPaymentUrl(String txnRef, BigDecimal amountVnd, String orderInfo, String clientIp) {
        if (!isSandboxConfigured()) {
            // Chế độ mô phỏng nội bộ khi chưa khai báo khóa VNPay Sandbox trong secret.properties
            return "/checkout/vnpay-simulate?txnRef=" + URLEncoder.encode(txnRef, StandardCharsets.UTF_8);
        }
        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Version", "2.1.0");
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", tmnCode);
        params.put("vnp_Amount", amountVnd.movePointRight(2).toBigIntegerExact().toString());
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", txnRef);
        params.put("vnp_OrderInfo", orderInfo);
        params.put("vnp_OrderType", "other");
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", returnUrl);
        params.put("vnp_IpAddr", clientIp == null || clientIp.isBlank() ? "127.0.0.1" : clientIp);

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
        LocalDateTime now = LocalDateTime.now();
        params.put("vnp_CreateDate", now.format(fmt));
        params.put("vnp_ExpireDate", now.plusMinutes(15).format(fmt));

        StringBuilder hashData = new StringBuilder();
        StringBuilder query = new StringBuilder();
        for (Map.Entry<String, String> e : params.entrySet()) {
            String key = URLEncoder.encode(e.getKey(), StandardCharsets.US_ASCII);
            String val = URLEncoder.encode(e.getValue(), StandardCharsets.US_ASCII);
            if (!hashData.isEmpty()) {
                hashData.append('&');
                query.append('&');
            }
            hashData.append(e.getKey()).append('=').append(val);
            query.append(key).append('=').append(val);
        }
        String secureHash = hmacSha512(hashSecret, hashData.toString());
        return payUrl + "?" + query + "&vnp_SecureHash=" + secureHash;
    }

    public boolean verifySignature(Map<String, String> params) {
        if (!isSandboxConfigured() || !tmnCode.equals(params.get("vnp_TmnCode"))) return false;
        String receivedHash = params.get("vnp_SecureHash");
        if (receivedHash == null) return false;
        Map<String, String> sorted = new TreeMap<>(params);
        sorted.remove("vnp_SecureHash");
        sorted.remove("vnp_SecureHashType");

        StringBuilder hashData = new StringBuilder();
        for (Map.Entry<String, String> e : sorted.entrySet()) {
            if (!e.getKey().startsWith("vnp_") || e.getValue() == null || e.getValue().isEmpty()) continue;
            if (!hashData.isEmpty()) hashData.append('&');
            hashData.append(e.getKey()).append('=')
                    .append(URLEncoder.encode(e.getValue(), StandardCharsets.US_ASCII));
        }
        String computed = hmacSha512(hashSecret, hashData.toString());
        return MessageDigest.isEqual(computed.getBytes(StandardCharsets.US_ASCII),
                receivedHash.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
    }

    private String hmacSha512(String key, String data) {
        try {
            Mac hmac = Mac.getInstance("HmacSHA512");
            hmac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            byte[] bytes = hmac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể ký HMAC-SHA512 cho VNPay", ex);
        }
    }
}
