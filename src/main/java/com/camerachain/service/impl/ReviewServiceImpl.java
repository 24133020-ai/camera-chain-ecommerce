package com.camerachain.service.impl;

import com.camerachain.dto.ReviewForm;
import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.FileStorageService;
import com.camerachain.service.catalog.ReviewService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

@Service
@Transactional
public class ReviewServiceImpl implements ReviewService {
    public static final int MIN_LENGTH = 50;
    private static final int MAX_FILES = 5;
    private final ReviewRepository reviews;
    private final OrderItemRepository orderItems;
    private final FileStorageService storage;

    public ReviewServiceImpl(ReviewRepository reviews, OrderItemRepository orderItems, FileStorageService storage) {
        this.reviews = reviews;
        this.orderItems = orderItems;
        this.storage = storage;
    }

    @Override
    public Page<Review> forProduct(Long productId, int page) {
        return reviews.findByProductIdOrderByCreatedAtDesc(productId, PageRequest.of(Math.max(page, 0), 5));
    }

    @Override
    public Long reviewableOrderItem(Long userId, Long productId) {
        return orderItems.findReviewable(userId, productId).stream().findFirst().map(OrderItem::getId).orElse(null);
    }

    /** Chỉ đánh giá sản phẩm đã mua, đơn đã giao, mỗi dòng đơn 1 lần, nội dung tối thiểu 50 ký tự. */
    @Override
    public Long create(Long userId, ReviewForm form) {
        OrderItem item = orderItems.findById(form.getOrderItemId())
                .filter(i -> i.getOrder().getUser().getId().equals(userId))
                .orElseThrow(() -> new BusinessException("Bạn chưa mua sản phẩm này."));
        if (item.getOrder().getStatus() != OrderStatus.DELIVERED) {
            throw new BusinessException("Chỉ đánh giá được khi đơn hàng đã giao.");
        }
        if (reviews.existsByOrderItemId(item.getId())) {
            throw new BusinessException("Bạn đã đánh giá sản phẩm này rồi.");
        }
        String content = form.getContent().trim();
        if (content.length() < MIN_LENGTH) {
            throw new BusinessException("Nội dung đánh giá tối thiểu " + MIN_LENGTH + " ký tự.");
        }
        List<MultipartFile> files = form.getFiles() == null ? List.of()
                : form.getFiles().stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (files.size() > MAX_FILES) {
            throw new BusinessException("Tối đa " + MAX_FILES + " ảnh/video cho một đánh giá.");
        }

        Product product = item.getProduct();
        Review review = new Review();
        review.setUser(item.getOrder().getUser());
        review.setProduct(product);
        review.setOrderItem(item);
        review.setRating(form.getRating());
        review.setContent(content);
        for (MultipartFile file : files) {
            FileStorageService.StoredFile stored = storage.upload(file, "reviews", true);
            ReviewMedia media = new ReviewMedia();
            media.setReview(review);
            media.setUrl(stored.url());
            media.setMediaType(stored.type());
            review.getMedia().add(media);
        }
        reviews.saveAndFlush(review);
        refreshRatings(product);
        return product.getId();
    }

    /** Cập nhật điểm sao trung bình của Product và Store. */
    private void refreshRatings(Product product) {
        product.setRatingAvg(reviews.averageByProduct(product.getId()));
        product.setRatingCount((int) reviews.countByProductId(product.getId()));
        Store store = product.getStore();
        store.setRatingAvg(reviews.averageByStore(store.getId()));
        store.setRatingCount((int) reviews.countByStore(store.getId()));
    }
}
