package com.camerachain.service.vendor;

import com.camerachain.dto.vendor.VendorForms.ProductEdit;
import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.FileStorageService;
import com.camerachain.service.NotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;

@Service
@Transactional(readOnly = true)
public class VendorProductService {
    public static final List<String> MOUNTS = List.of("Sony E", "Canon RF", "Canon EF", "Nikon Z", "Nikon F", "Fuji X");
    public static final List<String> SENSORS = List.of("Full-Frame", "APS-C", "Micro Four Thirds");
    public static final List<String> SHOES = List.of("Sony MI", "Canon", "Nikon", "Fuji", "Universal");
    public static final List<String> CARD_SLOTS = List.of("SD UHS-I", "SD UHS-II", "CFexpress Type A", "CFexpress Type B");

    private final StoreService stores;
    private final ProductRepository products;
    private final CategoryRepository categories;
    private final StyleValueRepository styles;
    private final FileStorageService files;

    public VendorProductService(StoreService stores, ProductRepository products, CategoryRepository categories,
                                StyleValueRepository styles, FileStorageService files) {
        this.stores = stores;
        this.products = products;
        this.categories = categories;
        this.styles = styles;
        this.files = files;
    }

    public Page<Product> list(Long userId, Long storeId, Pageable page) {
        stores.requireAccess(userId, storeId);
        return products.findByStoreIdOrderByIdDesc(storeId, page);
    }

    public Product detail(Long userId, Long storeId, Long productId) {
        stores.requireAccess(userId, storeId);
        return products.findByIdAndStoreId(productId, storeId).orElseThrow(VendorProductService::notFound);
    }

    public List<Category> categories() {
        return categories.findAll().stream().filter(category -> !category.isDeleted()).toList();
    }

    public List<StyleValue> styles() {
        return styles.findAll().stream().filter(style -> !style.isDeleted() && !style.getStyle().isDeleted()).toList();
    }

    @Transactional
    public Product save(Long userId, Long storeId, Long productId, ProductEdit form) {
        Store store = stores.requireAccess(userId, storeId);
        Product product = productId == null ? new Product()
                : products.lockByIdAndStoreId(productId, storeId).orElseThrow(VendorProductService::notFound);
        if (form.salePrice() != null && form.salePrice().compareTo(form.price()) > 0) {
            throw new BusinessException("Giá khuyến mãi không được cao hơn giá gốc");
        }
        if (productId != null && form.originalStock() != null && !form.stock().equals(form.originalStock())
                && product.getStock() != form.originalStock()) {
            throw new BusinessException("Tồn kho vừa thay đổi. Hãy tải lại sản phẩm trước khi chỉnh số lượng");
        }
        Category category = categories.findById(form.categoryId()).filter(value -> !value.isDeleted())
                .orElseThrow(() -> new BusinessException("Danh mục không còn hoạt động"));
        Set<Long> ids = form.styleIds() == null ? Set.of() : new HashSet<>(form.styleIds());
        List<StyleValue> selected = styles.findAllById(ids);
        if (selected.size() != ids.size() || selected.stream().anyMatch(value -> value.isDeleted() || value.getStyle().isDeleted())) {
            throw new BusinessException("Có phiên bản không còn hoạt động");
        }
        product.setStore(store);
        product.setCategory(category);
        product.setName(form.name().strip());
        product.setDescription(form.description());
        product.setPrice(form.price());
        product.setSalePrice(form.salePrice());
        if (productId == null || !form.stock().equals(form.originalStock())) product.setStock(form.stock());
        product.getStyleValues().clear();
        product.getStyleValues().addAll(selected);
        updateSpec(product, form);
        appendImages(product, form.images());
        return products.save(product);
    }

    @Transactional
    public void setActive(Long userId, Long storeId, Long productId, boolean active) {
        stores.requireAccess(userId, storeId);
        Product product = products.lockByIdAndStoreId(productId, storeId).orElseThrow(VendorProductService::notFound);
        if (active && product.getStatus() == ProductStatus.BANNED) throw new BusinessException("Sản phẩm đang bị cấm bán");
        product.setActive(active);
    }

    @Transactional
    public void removeImage(Long userId, Long storeId, Long productId, Long imageId) {
        stores.requireAccess(userId, storeId);
        Product product = products.lockByIdAndStoreId(productId, storeId).orElseThrow(VendorProductService::notFound);
        if (!product.getImages().removeIf(image -> image.getId().equals(imageId))) throw notFound();
    }

    private void updateSpec(Product product, ProductEdit form) {
        ProductCameraSpec spec = product.getSpec() == null ? new ProductCameraSpec() : product.getSpec();
        spec.setProduct(product);
        spec.setComponentType(form.componentType());
        spec.setBrand(form.brand().strip());
        spec.setLensMount(allowed(form.lensMount(), MOUNTS));
        spec.setTargetMount(allowed(form.targetMount(), MOUNTS));
        spec.setSensorFormat(allowed(form.sensorFormat(), SENSORS));
        spec.setHotShoeType(allowed(form.hotShoeType(), SHOES));
        spec.setFilterThreadMm(form.filterThreadMm());
        String battery = blankToNull(form.batteryCode());
        spec.setBatteryCode(battery == null ? null : battery.toUpperCase(Locale.ROOT)
                .replaceAll("\\s*-\\s*", "-").replaceAll("\\s+", "-"));
        spec.setCardSlotType(allowed(form.cardSlotType(), CARD_SLOTS));
        spec.setFocalLength(blankToNull(form.focalLength()));
        spec.setMaxAperture(blankToNull(form.maxAperture()));
        spec.setWeightGram(form.weightGram());
        validateSpec(spec);
        product.setSpec(spec);
    }

    private void validateSpec(ProductCameraSpec spec) {
        switch (spec.getComponentType()) {
            case BODY -> {
                if (spec.getLensMount() == null || spec.getSensorFormat() == null
                        || spec.getBatteryCode() == null || spec.getCardSlotType() == null) {
                    throw new BusinessException("Thân máy cần có ngàm, cảm biến, mã pin và chuẩn thẻ nhớ");
                }
            }
            case LENS -> {
                if (spec.getLensMount() == null || spec.getSensorFormat() == null) {
                    throw new BusinessException("Ống kính cần có ngàm và độ phủ cảm biến");
                }
            }
            case ADAPTER -> {
                if (spec.getLensMount() == null || spec.getTargetMount() == null
                        || spec.getLensMount().equals(spec.getTargetMount())) {
                    throw new BusinessException("Ngàm chuyển cần có hai loại ngàm khác nhau");
                }
            }
            case FILTER -> {
                if (spec.getFilterThreadMm() == null || spec.getFilterThreadMm() <= 0) {
                    throw new BusinessException("Kính lọc cần có đường kính lớn hơn 0");
                }
            }
            case FLASH -> {
                if (spec.getHotShoeType() == null) throw new BusinessException("Đèn flash cần có loại chân đèn");
            }
            case ACCESSORY -> { }
        }
    }

    private void appendImages(Product product, List<MultipartFile> uploads) {
        if (uploads == null) return;
        List<MultipartFile> images = uploads.stream().filter(image -> !image.isEmpty()).toList();
        if (product.getImages().size() + images.size() > 8) throw new BusinessException("Tối đa 8 ảnh trên mỗi sản phẩm");
        int next = product.getImages().stream().mapToInt(ProductImage::getSortOrder).max().orElse(-1) + 1;
        for (MultipartFile image : images) {
            var entry = new ProductImage();
            entry.setProduct(product);
            entry.setSortOrder(next++);
            entry.setUrl(files.upload(image, "products", false).url());
            product.getImages().add(entry);
        }
    }

    private String allowed(String value, List<String> options) {
        String normalized = blankToNull(value);
        if (normalized != null && !options.contains(normalized)) throw new BusinessException("Thông số máy ảnh không hợp lệ");
        return normalized;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Không tìm thấy sản phẩm trong cửa hàng");
    }
}
