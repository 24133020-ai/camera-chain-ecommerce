package com.camerachain.service.impl;

import com.camerachain.entity.*;
import com.camerachain.repository.OrderRepository;
import com.camerachain.repository.ShipperAssignmentRepository;
import com.camerachain.service.BusinessException;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.checkout.OrderService;
import com.camerachain.service.shipper.ShipperService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ShipperServiceImpl implements ShipperService {

    private final ShipperAssignmentRepository assignmentRepo;
    private final OrderService orderService;

    public ShipperServiceImpl(ShipperAssignmentRepository assignmentRepo, OrderService orderService) {
        this.assignmentRepo = assignmentRepo;
        this.orderService = orderService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ShipperAssignment> listAssignedOrders(Long shipperId) {
        return assignmentRepo.findAll().stream()
                .filter(sa -> sa.getShipper() != null && sa.getShipper().getId().equals(shipperId))
                .toList();
    }

    @Override
    @Transactional
    public void updateDeliveryStatus(Long assignmentId, Long shipperId, OrderStatus newStatus, String note) {
        ShipperAssignment sa = assignmentRepo.findById(assignmentId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn giao hàng"));
        if (sa.getShipper() == null || !sa.getShipper().getId().equals(shipperId)) {
            throw new BusinessException("Bạn không có quyền cập nhật đơn hàng này");
        }
        Order order = sa.getOrder();
        Long latestAssignmentId = assignmentRepo.findAll().stream()
                .filter(a -> a.getOrder() != null && a.getOrder().getId().equals(order.getId()))
                .map(ShipperAssignment::getId)
                .max(Long::compareTo)
                .orElse(assignmentId);
        if (!latestAssignmentId.equals(assignmentId)) {
            throw new BusinessException("Đơn hàng đã được phân công lại cho lượt giao mới, không thể thao tác trên phân công cũ.");
        }
        OrderStatus current = order.getStatus();
        if (current == OrderStatus.DELIVERED || current == OrderStatus.RETURN_REFUND || current == OrderStatus.CANCELLED) {
            throw new BusinessException("Đơn hàng đã ở trạng thái kết thúc (" + current + "), không thể cập nhật thêm.");
        }
        if (newStatus == OrderStatus.PICKED_UP && current != OrderStatus.CONFIRMED && current != OrderStatus.NEW) {
            throw new BusinessException("Chỉ có thể nhận lấy hàng khi đơn ở trạng thái đã xác nhận.");
        }
        if (newStatus == OrderStatus.SHIPPING && current != OrderStatus.PICKED_UP) {
            throw new BusinessException("Cần chuyển sang 'Đã lấy hàng' trước khi 'Đang giao'.");
        }
        if (newStatus == OrderStatus.DELIVERED && current != OrderStatus.SHIPPING && current != OrderStatus.PICKED_UP) {
            throw new BusinessException("Đơn hàng phải đang giao mới có thể xác nhận đã giao.");
        }
        if (newStatus == OrderStatus.RETURN_REFUND && current != OrderStatus.PICKED_UP && current != OrderStatus.SHIPPING) {
            throw new BusinessException("Chỉ có thể báo giao thất bại sau khi đã lấy hàng.");
        }
        orderService.changeStatus(order.getId(), newStatus, note);
        if (newStatus == OrderStatus.PICKED_UP) {
            sa.setPickedAt(LocalDateTime.now());
        } else if (newStatus == OrderStatus.DELIVERED) {
            sa.setDeliveredAt(LocalDateTime.now());
            if (order.getPaymentMethod() == PaymentMethod.COD) {
                sa.setCodCollected(order.getTotal());
            }
        }
        if (note != null && !note.isBlank()) {
            sa.setNote(note.trim());
        }
        assignmentRepo.save(sa);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getShipperStats(Long shipperId, String period) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime since = switch (period == null ? "month" : period) {
            case "day" -> now.minusDays(1);
            case "year" -> now.minusYears(1);
            default -> now.minusMonths(1);
        };
        List<ShipperAssignment> list = listAssignedOrders(shipperId).stream()
                .filter(sa -> sa.getAssignedAt() == null || !sa.getAssignedAt().isBefore(since))
                .toList();
        long total = list.size();
        long delivered = list.stream().filter(sa -> sa.getOrder().getStatus() == OrderStatus.DELIVERED).count();
        long failed = list.stream().filter(sa -> sa.getOrder().getStatus() == OrderStatus.RETURN_REFUND).count();
        BigDecimal totalCod = list.stream()
                .map(ShipperAssignment::getCodCollected)
                .filter(v -> v != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        double rate = total > 0 ? (delivered * 100.0 / total) : 0.0;

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("period", period == null ? "month" : period);
        stats.put("totalAssigned", total);
        stats.put("deliveredCount", delivered);
        stats.put("failedCount", failed);
        stats.put("successRate", String.format("%.1f", rate));
        stats.put("totalCod", totalCod);
        return stats;
    }
}
