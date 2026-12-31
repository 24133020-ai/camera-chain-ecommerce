package com.camerachain.config;

import com.camerachain.entity.*;
import com.camerachain.repository.*;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Nạp dữ liệu mẫu một lần khi database còn trống. Mật khẩu mọi tài khoản mẫu: Camera@123 */
@Component
public class DataSeeder implements ApplicationRunner {
    private final RoleRepository roles;
    private final UserRepository users;
    private final UserAddressRepository addresses;
    private final UserLevelRepository userLevels;
    private final StoreLevelRepository storeLevels;
    private final CommissionRepository commissions;
    private final StoreRepository stores;
    private final CategoryRepository categories;
    private final StyleRepository styles;
    private final StyleValueRepository styleValues;
    private final ProductRepository products;
    private final DeliveryRepository deliveries;
    private final OrderRepository orders;
    private final ReviewRepository reviews;
    private final PasswordEncoder encoder;

    public DataSeeder(RoleRepository roles, UserRepository users, UserAddressRepository addresses,
                      UserLevelRepository userLevels, StoreLevelRepository storeLevels, CommissionRepository commissions,
                      StoreRepository stores, CategoryRepository categories, StyleRepository styles,
                      StyleValueRepository styleValues, ProductRepository products, DeliveryRepository deliveries,
                      OrderRepository orders, ReviewRepository reviews, PasswordEncoder encoder) {
        this.roles = roles;
        this.users = users;
        this.addresses = addresses;
        this.userLevels = userLevels;
        this.storeLevels = storeLevels;
        this.commissions = commissions;
        this.stores = stores;
        this.categories = categories;
        this.styles = styles;
        this.styleValues = styleValues;
        this.products = products;
        this.deliveries = deliveries;
        this.orders = orders;
        this.reviews = reviews;
        this.encoder = encoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (roles.count() > 0) return;
        for (RoleName name : RoleName.values()) {
            Role r = new Role();
            r.setName(name);
            roles.save(r);
        }
        UserLevel level = new UserLevel();
        level.setName("Thành viên");
        userLevels.save(level);
        UserLevel silver = new UserLevel();
        silver.setName("Bạc");
        silver.setMinPoint(100);
        silver.setDiscountPercent(3);
        userLevels.save(silver);
        StoreLevel storeLevel = new StoreLevel();
        storeLevel.setName("Shop tiêu chuẩn");
        storeLevels.save(storeLevel);
        Commission commission = new Commission();
        commission.setName("Gói cơ bản");
        commission.setRatePercent(new BigDecimal("5.00"));
        commissions.save(commission);

        user("admin@camera.test", "Quản trị viên", RoleName.ADMIN, level);
        User manager = user("manager@camera.test", "Quản lý vận hành", RoleName.MANAGER, level);
        user("shipper@camera.test", "Nhân viên giao hàng", RoleName.SHIPPER, level);
        User buyer = user("user@camera.test", "Nguyễn Văn Mua", RoleName.USER, level);
        User buyer2 = user("user2@camera.test", "Trần Thị Ảnh", RoleName.USER, level);
        address(buyer);
        address(buyer2);

        Store s1 = store(user("vendor1@camera.test", "Chủ shop Hà Nội", RoleName.VENDOR, level), manager,
                "Camera Chain Hà Nội", "Chuyên máy ảnh và ống kính Sony, Canon chính hãng.", commission, storeLevel);
        Store s2 = store(user("vendor2@camera.test", "Chủ shop Sài Gòn", RoleName.VENDOR, level), manager,
                "Camera Chain Sài Gòn", "Máy ảnh Fujifilm, Nikon và phụ kiện studio.", commission, storeLevel);
        Store s3 = store(user("vendor3@camera.test", "Chủ shop Đà Nẵng", RoleName.VENDOR, level), manager,
                "Gear Hub Đà Nẵng", "Phụ kiện: đèn flash, kính lọc, thẻ nhớ, pin, tripod.", commission, storeLevel);

        Category mirrorless = category("Mirrorless", "mirrorless", null, 1);
        Category dslr = category("DSLR", "dslr", null, 2);
        Category lens = category("Ống kính", "ong-kinh", null, 3);
        Category flash = category("Đèn Flash", "den-flash", null, 4);
        Category accessory = category("Phụ kiện", "phu-kien", null, 5);
        Category filter = category("Kính lọc", "kinh-loc", accessory, 1);
        Category adapter = category("Ngàm chuyển", "ngam-chuyen", accessory, 2);
        Category card = category("Thẻ nhớ", "the-nho", accessory, 3);
        Category battery = category("Pin & Sạc", "pin-sac", accessory, 4);
        Category tripod = category("Tripod", "tripod", accessory, 5);

        Style color = new Style();
        color.setName("Màu sắc");
        color.setCategory(mirrorless);
        styles.save(color);
        StyleValue black = styleValue(color, "Đen");
        StyleValue silverColor = styleValue(color, "Bạc");

        // Thân máy: ngàm, cảm biến, chân flash, pin, thẻ nhớ, trọng lượng
        Product a7m4 = body(s1, mirrorless, "Sony Alpha A7 IV (Body)", "Sony", 52990000, 49990000, 46, "Sony E", "Full-Frame", "Sony MI", "NP-FZ100", "CFexpress Type A", 658);
        Product a6400 = body(s1, mirrorless, "Sony Alpha A6400 (Body)", "Sony", 21990000, 19990000, 63, "Sony E", "APS-C", "Sony MI", "NP-FW50", "SD UHS-I", 403);
        Product r6 = body(s1, mirrorless, "Canon EOS R6 Mark II (Body)", "Canon", 55990000, 0, 28, "Canon RF", "Full-Frame", "Canon", "LP-E6NH", "SD UHS-II", 670);
        Product r50 = body(s1, mirrorless, "Canon EOS R50 (Body)", "Canon", 17990000, 16490000, 54, "Canon RF", "APS-C", "Canon", "LP-E17", "SD UHS-I", 375);
        Product xt5 = body(s2, mirrorless, "Fujifilm X-T5 (Body)", "Fujifilm", 42990000, 0, 33, "Fuji X", "APS-C", "Fuji", "NP-W235", "SD UHS-II", 557);
        Product z6 = body(s2, mirrorless, "Nikon Z6 III (Body)", "Nikon", 62990000, 59990000, 14, "Nikon Z", "Full-Frame", "Nikon", "EN-EL15c", "CFexpress Type B", 760);
        Product d5600 = body(s2, dslr, "Nikon D5600 (Body)", "Nikon", 13990000, 12490000, 19, "Nikon F", "APS-C", "Nikon", "EN-EL14a", "SD UHS-I", 465);
        body(s1, dslr, "Canon EOS 90D (Body)", "Canon", 29990000, 27990000, 8, "Canon EF", "APS-C", "Canon", "LP-E6N", "SD UHS-II", 701);
        a7m4.getStyleValues().add(black);
        a6400.getStyleValues().add(black);
        a6400.getStyleValues().add(silverColor);

        lens(s1, lens, "Sony FE 24-70mm f/2.8 GM II", "Sony", 52990000, 49990000, 22, "Sony E", "Full-Frame", 82, "24-70mm", "f/2.8", 695);
        lens(s1, lens, "Sony FE 85mm f/1.8", "Sony", 13990000, 12490000, 41, "Sony E", "Full-Frame", 67, "85mm", "f/1.8", 371);
        lens(s1, lens, "Canon RF 50mm f/1.8 STM", "Canon", 5490000, 4790000, 88, "Canon RF", "Full-Frame", 43, "50mm", "f/1.8", 160);
        lens(s1, lens, "Canon EF 50mm f/1.8 STM", "Canon", 3490000, 2990000, 95, "Canon EF", "Full-Frame", 49, "50mm", "f/1.8", 160);
        lens(s2, lens, "Fujifilm XF 35mm f/2 R WR", "Fujifilm", 9990000, 0, 37, "Fuji X", "APS-C", 43, "35mm", "f/2", 170);
        lens(s2, lens, "Nikon Z 24-70mm f/4 S", "Nikon", 18990000, 16990000, 11, "Nikon Z", "Full-Frame", 72, "24-70mm", "f/4", 500);

        flash(s3, flash, "Sony HVL-F46RM", "Sony", 9990000, 17, "Sony MI", 430);
        flash(s3, flash, "Canon Speedlite EL-5", "Canon", 10990000, 6, "Canon", 491);
        flash(s3, flash, "Godox TT600 (Universal)", "Godox", 1590000, 72, "Universal", 400);

        Product f67 = item(s3, filter, "Kính lọc Hoya UV 67mm", "Hoya", ComponentType.FILTER, 590000, 51);
        f67.getSpec().setFilterThreadMm(67);
        Product f82 = item(s3, filter, "Kính lọc K&F CPL 82mm", "K&F Concept", ComponentType.FILTER, 890000, 24);
        f82.getSpec().setFilterThreadMm(82);
        Product ef2rf = item(s3, adapter, "Ngàm chuyển Canon EF-EOS R", "Canon", ComponentType.ADAPTER, 2990000, 31);
        ef2rf.getSpec().setLensMount("Canon EF");
        ef2rf.getSpec().setTargetMount("Canon RF");
        Product ef2e = item(s3, adapter, "Ngàm chuyển Sigma MC-11 (EF - Sony E)", "Sigma", ComponentType.ADAPTER, 5990000, 9);
        ef2e.getSpec().setLensMount("Canon EF");
        ef2e.getSpec().setTargetMount("Sony E");
        Product sd = item(s3, card, "Thẻ SanDisk Extreme Pro SD UHS-II 128GB", "SanDisk", ComponentType.ACCESSORY, 2490000, 120);
        sd.getSpec().setCardSlotType("SD UHS-II");
        Product fz100 = item(s3, battery, "Pin Sony NP-FZ100", "Sony", ComponentType.ACCESSORY, 1890000, 66);
        fz100.getSpec().setBatteryCode("NP-FZ100");
        Product lpe6 = item(s3, battery, "Pin Canon LP-E6NH", "Canon", ComponentType.ACCESSORY, 1990000, 29);
        lpe6.getSpec().setBatteryCode("LP-E6NH");
        item(s3, tripod, "Chân máy Benro T880EX", "Benro", ComponentType.ACCESSORY, 990000, 13);

        Delivery delivery = new Delivery();
        delivery.setName("Giao hàng nhanh");
        delivery.setFee(BigDecimal.valueOf(30000));
        deliveries.save(delivery);

        // Đơn đã giao: user@ có 2 sản phẩm CHƯA đánh giá (để thử), user2@ đã đánh giá
        deliveredOrder(buyer, s1, delivery, List.of(a7m4));
        deliveredOrder(buyer, s3, delivery, List.of(sd));
        Order o = deliveredOrder(buyer2, s1, delivery, List.of(a7m4));
        review(buyer2, o.getItems().get(0), 5, "Máy lấy nét rất nhanh, màu da đẹp, quay 4K ổn định. Đóng gói cẩn thận và giao đúng hẹn.");
        Order o2 = deliveredOrder(buyer2, s2, delivery, List.of(xt5));
        review(buyer2, o2.getItems().get(0), 4, "Thiết kế cổ điển rất đẹp, ảnh sắc nét và giả lập màu phim hay. Pin dùng ở mức vừa đủ cho một buổi chụp.");
    }

    private User user(String email, String name, RoleName role, UserLevel level) {
        User u = new User();
        u.setEmail(email);
        u.setFullName(name);
        u.setPassword(encoder.encode("Camera@123"));
        u.setRole(roles.findByName(role).orElseThrow());
        u.setLevel(level);
        u.setEnabled(true);
        return users.save(u);
    }

    private void address(User user) {
        UserAddress a = new UserAddress();
        a.setUser(user);
        a.setRecipientName(user.getFullName());
        a.setPhone("0901234567");
        a.setProvince("TP. Hồ Chí Minh");
        a.setDistrict("TP. Thủ Đức");
        a.setWard("Phường Linh Chiểu");
        a.setDetail("1 Võ Văn Ngân");
        a.setDefaultAddress(true);
        addresses.save(a);
    }

    private Store store(User owner, User manager, String name, String bio, Commission c, StoreLevel level) {
        Store s = new Store();
        s.setOwner(owner);
        s.setManager(manager);
        s.setName(name);
        s.setBio(bio);
        s.setOpen(true);
        s.setStatus(StoreStatus.APPROVED);
        s.setCommission(c);
        s.setLevel(level);
        return stores.save(s);
    }

    private Category category(String name, String slug, Category parent, int order) {
        Category c = new Category();
        c.setName(name);
        c.setSlug(slug);
        c.setParent(parent);
        c.setSortOrder(order);
        return categories.save(c);
    }

    private StyleValue styleValue(Style style, String name) {
        StyleValue v = new StyleValue();
        v.setStyle(style);
        v.setValueName(name);
        return styleValues.save(v);
    }

    private Product product(Store store, Category category, String name, String brand, ComponentType type,
                            long price, long sale, int sold, String image) {
        Product p = new Product();
        p.setStore(store);
        p.setCategory(category);
        p.setName(name);
        p.setDescription(name + " - hàng chính hãng, bảo hành 24 tháng tại hệ thống Camera Chain.");
        p.setPrice(BigDecimal.valueOf(price));
        if (sale > 0) p.setSalePrice(BigDecimal.valueOf(sale));
        p.setStock(20);
        p.setSoldCount(sold);
        p.setStatus(ProductStatus.APPROVED);
        p.setCreatedAt(LocalDateTime.now().minusDays(60).plusDays(products.count()));
        ProductImage img = new ProductImage();
        img.setProduct(p);
        img.setUrl("/images/" + image + ".svg");
        p.getImages().add(img);
        ProductCameraSpec spec = new ProductCameraSpec();
        spec.setProduct(p);
        spec.setBrand(brand);
        spec.setComponentType(type);
        p.setSpec(spec);
        return products.save(p);
    }

    private Product body(Store s, Category c, String name, String brand, long price, long sale, int sold,
                         String mount, String sensor, String shoe, String battery, String card, int weight) {
        Product p = product(s, c, name, brand, ComponentType.BODY, price, sale, sold,
                c.getSlug().equals("dslr") ? "dslr" : "mirrorless");
        ProductCameraSpec spec = p.getSpec();
        spec.setLensMount(mount);
        spec.setSensorFormat(sensor);
        spec.setHotShoeType(shoe);
        spec.setBatteryCode(battery);
        spec.setCardSlotType(card);
        spec.setWeightGram(weight);
        return p;
    }

    private void lens(Store s, Category c, String name, String brand, long price, long sale, int sold,
                      String mount, String sensor, int filterMm, String focal, String aperture, int weight) {
        ProductCameraSpec spec = product(s, c, name, brand, ComponentType.LENS, price, sale, sold, "lens").getSpec();
        spec.setLensMount(mount);
        spec.setSensorFormat(sensor);
        spec.setFilterThreadMm(filterMm);
        spec.setFocalLength(focal);
        spec.setMaxAperture(aperture);
        spec.setWeightGram(weight);
    }

    private void flash(Store s, Category c, String name, String brand, long price, int sold, String shoe, int weight) {
        ProductCameraSpec spec = product(s, c, name, brand, ComponentType.FLASH, price, 0, sold, "flash").getSpec();
        spec.setHotShoeType(shoe);
        spec.setWeightGram(weight);
    }

    private Product item(Store s, Category c, String name, String brand, ComponentType type, long price, int sold) {
        String image = type == ComponentType.FILTER ? "filter" : type == ComponentType.ADAPTER ? "adapter" : "accessory";
        return product(s, c, name, brand, type, price, 0, sold, image);
    }

    private Order deliveredOrder(User buyer, Store store, Delivery delivery, List<Product> list) {
        Order o = new Order();
        o.setUser(buyer);
        o.setStore(store);
        o.setDelivery(delivery);
        o.setStatus(OrderStatus.DELIVERED);
        o.setPaymentStatus(PaymentStatus.PAID);
        o.setRecipientName(buyer.getFullName());
        o.setRecipientPhone("0901234567");
        o.setShippingAddress("1 Võ Văn Ngân, Phường Linh Chiểu, TP. Thủ Đức, TP. Hồ Chí Minh");
        BigDecimal subtotal = BigDecimal.ZERO;
        for (Product p : list) {
            OrderItem item = new OrderItem();
            item.setOrder(o);
            item.setProduct(p);
            item.setPrice(p.getCurrentPrice());
            o.getItems().add(item);
            subtotal = subtotal.add(p.getCurrentPrice());
        }
        o.setSubtotal(subtotal);
        o.setShippingFee(delivery.getFee());
        o.setTotal(subtotal.add(delivery.getFee()));
        return orders.saveAndFlush(o);
    }

    private void review(User user, OrderItem item, int rating, String content) {
        Product product = item.getProduct();
        Review r = new Review();
        r.setUser(user);
        r.setProduct(product);
        r.setOrderItem(item);
        r.setRating(rating);
        r.setContent(content);
        reviews.saveAndFlush(r);
        product.setRatingAvg(reviews.averageByProduct(product.getId()));
        product.setRatingCount((int) reviews.countByProductId(product.getId()));
        Store store = product.getStore();
        store.setRatingAvg(reviews.averageByStore(store.getId()));
        store.setRatingCount((int) reviews.countByStore(store.getId()));
    }
}
