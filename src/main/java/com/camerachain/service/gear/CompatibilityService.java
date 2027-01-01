package com.camerachain.service.gear;

import com.camerachain.dto.CompatibilityIssue;
import com.camerachain.dto.GearBuildRequest;
import com.camerachain.dto.GearCompatibilityResult;
import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.cart.CartService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class CompatibilityService {

    private final ProductRepository productRepository;
    private final ProductCameraSpecRepository specRepository;
    private final GearBuildRepository gearBuildRepository;
    private final UserRepository userRepository;
    private final CartService cartService;

    public CompatibilityService(ProductRepository productRepository,
                                ProductCameraSpecRepository specRepository,
                                GearBuildRepository gearBuildRepository,
                                UserRepository userRepository,
                                CartService cartService) {
        this.productRepository = productRepository;
        this.specRepository = specRepository;
        this.gearBuildRepository = gearBuildRepository;
        this.userRepository = userRepository;
        this.cartService = cartService;
    }

    @Transactional(readOnly = true)
    public List<ProductCameraSpec> listByType(ComponentType type) {
        return specRepository.findByComponentType(type).stream().filter(this::isVisible).toList();
    }

    private boolean isVisible(Product p) {
        return p.getStatus() == ProductStatus.APPROVED && p.isActive()
                && p.getStore() != null && p.getStore().getStatus() == StoreStatus.APPROVED
                && p.getCategory() != null && !p.getCategory().isDeleted();
    }

    private boolean isVisible(ProductCameraSpec s) {
        return s.getProduct() != null && isVisible(s.getProduct());
    }

    private Product requireAvailable(ComponentType slot, Long productId) {
        Product p = productRepository.findById(productId)
                .filter(x -> x.getSpec() != null && isVisible(x))
                .orElseThrow(() -> new BusinessException("Sản phẩm trong bộ gear hiện không thể mua"));
        if (p.getSpec().getComponentType() != slot) {
            throw new BusinessException(p.getName() + " không thuộc nhóm " + slotLabel(slot));
        }
        return p;
    }

    private String slotLabel(ComponentType slot) {
        return switch (slot) {
            case BODY -> "thân máy";
            case LENS -> "ống kính";
            case ADAPTER -> "ngàm chuyển";
            case FLASH -> "đèn flash";
            case FILTER -> "kính lọc";
            case ACCESSORY -> "phụ kiện";
        };
    }

    @Transactional(readOnly = true)
    public GearCompatibilityResult evaluate(GearBuildRequest req) {
        ProductCameraSpec body = findSpec(req.getBodyId());
        ProductCameraSpec lens = findSpec(req.getLensId());
        ProductCameraSpec adapter = findSpec(req.getAdapterId());
        ProductCameraSpec flash = findSpec(req.getFlashId());
        ProductCameraSpec filter = findSpec(req.getFilterId());
        ProductCameraSpec accessory = findSpec(req.getAccessoryId());

        List<CompatibilityIssue> issues = new ArrayList<>();
        List<String> recommendations = new ArrayList<>();
        int score = 100;

        // 1. Ngàm ống kính (Lens Mount) + Gợi ý Adapter
        if (body != null && lens != null) {
            String bodyMount = norm(body.getLensMount());
            String lensMount = norm(lens.getLensMount());
            if (!bodyMount.isEmpty() && !lensMount.isEmpty()) {
                if (bodyMount.equalsIgnoreCase(lensMount)) {
                    issues.add(new CompatibilityIssue("OK", "Ngàm ống kính",
                            "Khớp hoàn toàn: " + body.getLensMount() + " ↔ " + lens.getLensMount() + " (Tương thích 100%)."));
                } else if (adapter != null
                        && norm(adapter.getLensMount()).equalsIgnoreCase(lensMount)
                        && norm(adapter.getTargetMount()).equalsIgnoreCase(bodyMount)) {
                    issues.add(new CompatibilityIssue("OK", "Ngàm ống kính + Adapter",
                            "Tương thích qua ngàm chuyển " + adapter.getProduct().getName()
                                    + " (" + lens.getLensMount() + " → " + body.getLensMount() + ")."));
                } else {
                    score -= 40;
                    List<ProductCameraSpec> suggested = specRepository.findByComponentType(ComponentType.ADAPTER)
                            .stream()
                            .filter(this::isVisible)
                            .filter(a -> norm(lens.getLensMount()).equalsIgnoreCase(norm(a.getLensMount()))
                                    && norm(body.getLensMount()).equalsIgnoreCase(norm(a.getTargetMount())))
                            .toList();
                    if (!suggested.isEmpty()) {
                        Product sugProd = suggested.get(0).getProduct();
                        issues.add(new CompatibilityIssue("ERROR", "Ngàm ống kính",
                                "Lệch ngàm: Thân máy " + body.getLensMount() + " không gắn trực tiếp được ống kính "
                                        + lens.getLensMount() + ". Đề xuất thêm ngàm chuyển: " + sugProd.getName(),
                                sugProd.getId(), sugProd.getName()));
                    } else {
                        issues.add(new CompatibilityIssue("ERROR", "Ngàm ống kính",
                                "Lệch ngàm: Thân máy " + body.getLensMount() + " không gắn trực tiếp được ống kính "
                                        + lens.getLensMount() + " (chưa có ngàm chuyển phù hợp trong cửa hàng)."));
                    }
                }
            }
        }

        // 2. Cảm biến & Độ phủ (Sensor Format)
        if (body != null && lens != null) {
            String bs = norm(body.getSensorFormat());
            String ls = norm(lens.getSensorFormat());
            if (!bs.isEmpty() && !ls.isEmpty()) {
                if (bs.equalsIgnoreCase("Full-Frame") && ls.equalsIgnoreCase("APS-C")) {
                    score -= 15;
                    issues.add(new CompatibilityIssue("WARNING", "Cảm biến & Độ phủ",
                            "Thân máy Full-Frame lắp ống kính APS-C: có thể tối góc hoặc máy tự chuyển về chế độ Crop 1.5x giảm độ phân giải."));
                } else if (bs.equalsIgnoreCase("APS-C") && ls.equalsIgnoreCase("Full-Frame")) {
                    issues.add(new CompatibilityIssue("OK", "Cảm biến & Độ phủ",
                            "Tương thích tốt! Lưu ý tiêu cự quy đổi trên APS-C sẽ nhân hệ số 1.5x/1.6x."));
                } else {
                    issues.add(new CompatibilityIssue("OK", "Cảm biến & Độ phủ",
                            "Đồng bộ cảm biến " + body.getSensorFormat() + "."));
                }
            }
        }

        // 3. Đường kính Filter (Filter Thread)
        if (lens != null && filter != null) {
            Integer lt = lens.getFilterThreadMm();
            Integer ft = filter.getFilterThreadMm();
            if (lt != null && ft != null) {
                if (lt.equals(ft)) {
                    issues.add(new CompatibilityIssue("OK", "Đường kính Filter",
                            "Vừa khít: " + lt + "mm."));
                } else {
                    score -= 25;
                    Optional<ProductCameraSpec> matchedFilter = specRepository.findByComponentType(ComponentType.FILTER)
                            .stream()
                            .filter(this::isVisible)
                            .filter(f -> lt.equals(f.getFilterThreadMm()))
                            .findFirst();
                    if (matchedFilter.isPresent()) {
                        Product sug = matchedFilter.get().getProduct();
                        issues.add(new CompatibilityIssue("ERROR", "Đường kính Filter",
                                "Lệch kích thước Filter: Ống kính " + lt + "mm nhưng Filter là " + ft
                                        + "mm. Đề xuất Filter phù hợp: " + sug.getName(),
                                sug.getId(), sug.getName()));
                    } else {
                        issues.add(new CompatibilityIssue("ERROR", "Đường kính Filter",
                                "Lệch kích thước Filter: Ống kính " + lt + "mm nhưng Filter là " + ft
                                        + "mm. Vui lòng chọn đúng kích thước hoặc dùng vòng chuyển (Step-up Ring)."));
                    }
                }
            }
        }

        // 4. Chân đèn Flash (Hot-shoe TTL)
        if (body != null && flash != null) {
            String bShoe = norm(body.getHotShoeType());
            String fShoe = norm(flash.getHotShoeType());
            if (!bShoe.isEmpty() && !fShoe.isEmpty()) {
                if (bShoe.equalsIgnoreCase(fShoe)) {
                    issues.add(new CompatibilityIssue("OK", "Chân đèn Flash",
                            "Khớp hãng (" + bShoe + "): Hỗ trợ đầy đủ đo sáng tự động TTL & HSS."));
                } else if (fShoe.equalsIgnoreCase("Universal")) {
                    score -= 10;
                    issues.add(new CompatibilityIssue("WARNING", "Chân đèn Flash",
                            "Flash chân Universal: gắn được nhưng chỉ đánh chế độ Manual (mất TTL)."));
                } else {
                    score -= 20;
                    issues.add(new CompatibilityIssue("WARNING", "Chân đèn Flash",
                            "Khác hệ chân đèn (" + bShoe + " vs " + fShoe + "): cần kiểm tra tương thích TTL."));
                }
            }
        }

        // 5. Pin & Thẻ nhớ (Accessory)
        if (body != null && accessory != null) {
            if (!norm(body.getBatteryCode()).isEmpty() && !norm(accessory.getBatteryCode()).isEmpty()) {
                if (body.getBatteryCode().equalsIgnoreCase(accessory.getBatteryCode())) {
                    issues.add(new CompatibilityIssue("OK", "Pin dự phòng",
                            "Đúng chuẩn pin " + body.getBatteryCode() + "."));
                } else {
                    score -= 20;
                    issues.add(new CompatibilityIssue("ERROR", "Pin dự phòng",
                            "Sai mã pin: Máy dùng " + body.getBatteryCode() + " nhưng phụ kiện là " + accessory.getBatteryCode() + "."));
                }
            }
            if (!norm(body.getCardSlotType()).isEmpty() && !norm(accessory.getCardSlotType()).isEmpty()) {
                if (body.getCardSlotType().equalsIgnoreCase(accessory.getCardSlotType())) {
                    issues.add(new CompatibilityIssue("OK", "Thẻ nhớ",
                            "Đúng chuẩn khe thẻ " + body.getCardSlotType() + "."));
                } else {
                    score -= 10;
                    issues.add(new CompatibilityIssue("WARNING", "Thẻ nhớ",
                            "Lưu ý khe thẻ: Máy hỗ trợ " + body.getCardSlotType() + ", phụ kiện là " + accessory.getCardSlotType() + "."));
                }
            }
        }

        // Tổng giá & tổng trọng lượng
        List<ProductCameraSpec> chosen = new ArrayList<>();
        for (ProductCameraSpec s : Arrays.asList(body, lens, adapter, flash, filter, accessory)) {
            if (s != null) chosen.add(s);
        }
        BigDecimal totalPrice = chosen.stream()
                .map(s -> s.getProduct().getCurrentPrice())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        int totalWeight = chosen.stream()
                .mapToInt(s -> s.getWeightGram() != null ? s.getWeightGram() : 0)
                .sum();

        // Nhận xét tự động
        if (totalWeight > 0) {
            if (totalWeight <= 1000) {
                recommendations.add("Trọng lượng nhẹ (" + totalWeight + "g) — Rất phù hợp du lịch, chụp đường phố.");
            } else if (totalWeight <= 1600) {
                recommendations.add("Trọng lượng đầm tay (" + totalWeight + "g) — Cân bằng tốt cho chụp sự kiện, chân dung.");
            } else {
                recommendations.add("Bộ máy khá nặng (" + totalWeight + "g) — Nên kèm dây đeo bản rộng hoặc tripod.");
            }
        }

        String purposeSummary = "Hãy chọn thêm thân máy và ống kính để hệ thống gợi ý mục đích chụp phù hợp.";
        if (lens != null && !norm(lens.getFocalLength()).isEmpty()) {
            String fl = lens.getFocalLength();
            if (fl.contains("16") || fl.contains("14") || fl.contains("18")) {
                purposeSummary = "Thế mạnh: Phong cảnh, kiến trúc, vlog & góc rộng.";
            } else if (fl.contains("85") || fl.contains("50") || fl.contains("56")) {
                purposeSummary = "Thế mạnh: Chân dung xóa phông, đời thường, chụp thiếu sáng.";
            } else if (fl.contains("70-200") || fl.contains("100-400")) {
                purposeSummary = "Thế mạnh: Thể thao, sự kiện, chân dung tele.";
            } else {
                purposeSummary = "Thế mạnh: Đa dụng hàng ngày (tiêu cự " + fl + ").";
            }
        }

        boolean hasError = issues.stream().anyMatch(i -> "ERROR".equals(i.level()));
        boolean hasWarn = issues.stream().anyMatch(i -> "WARNING".equals(i.level()));
        String overall = hasError ? "ERROR" : (hasWarn ? "WARNING" : "OK");
        score = Math.max(0, score);

        return new GearCompatibilityResult(overall, score, totalPrice, totalWeight, issues, recommendations, purposeSummary);
    }

    @Transactional
    public GearBuild saveBuild(Long userId, GearBuildRequest req) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy người dùng"));
        GearCompatibilityResult res = evaluate(req);
        String name = (req.getName() == null || req.getName().isBlank())
                ? "Bộ Gear ngày " + LocalDateTime.now().toLocalDate()
                : req.getName().trim();

        GearBuild build = new GearBuild();
        build.setUser(user);
        build.setName(name);
        build.setTotalPrice(res.totalPrice());
        build.setTotalWeight(res.totalWeightGram());
        build.setCreatedAt(LocalDateTime.now());

        Map<ComponentType, Long> slots = new LinkedHashMap<>();
        slots.put(ComponentType.BODY, req.getBodyId());
        slots.put(ComponentType.LENS, req.getLensId());
        slots.put(ComponentType.ADAPTER, req.getAdapterId());
        slots.put(ComponentType.FLASH, req.getFlashId());
        slots.put(ComponentType.FILTER, req.getFilterId());
        slots.put(ComponentType.ACCESSORY, req.getAccessoryId());

        for (Map.Entry<ComponentType, Long> e : slots.entrySet()) {
            if (e.getValue() != null) {
                Product p = requireAvailable(e.getKey(), e.getValue());
                GearBuildItem item = new GearBuildItem();
                item.setBuild(build);
                item.setProduct(p);
                item.setSlot(e.getKey());
                build.getItems().add(item);
            }
        }
        if (build.getItems().isEmpty()) {
            throw new BusinessException("Vui lòng chọn ít nhất một thiết bị để lưu cấu hình");
        }
        return gearBuildRepository.save(build);
    }

    @Transactional(readOnly = true)
    public List<GearBuild> getUserBuilds(Long userId) {
        return gearBuildRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional
    public int addBuildToCart(Long userId, GearBuildRequest req) {
        Map<ComponentType, Long> slots = new LinkedHashMap<>();
        slots.put(ComponentType.BODY, req.getBodyId());
        slots.put(ComponentType.LENS, req.getLensId());
        slots.put(ComponentType.ADAPTER, req.getAdapterId());
        slots.put(ComponentType.FLASH, req.getFlashId());
        slots.put(ComponentType.FILTER, req.getFilterId());
        slots.put(ComponentType.ACCESSORY, req.getAccessoryId());
        slots.values().removeIf(Objects::isNull);
        if (slots.isEmpty()) {
            throw new BusinessException("Bạn chưa chọn thiết bị nào để thêm vào giỏ");
        }
        slots.forEach((slot, pid) -> requireAvailable(slot, pid));
        slots.values().forEach(pid -> cartService.addItem(userId, pid, null, 1));
        return slots.size();
    }

    private ProductCameraSpec findSpec(Long productId) {
        if (productId == null) return null;
        return specRepository.findByProductId(productId).orElse(null);
    }

    private String norm(String s) {
        return s == null ? "" : s.trim();
    }
}
