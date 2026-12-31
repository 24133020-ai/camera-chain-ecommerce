package com.camerachain.service.catalog;

import com.camerachain.dto.ReviewForm;
import com.camerachain.entity.Review;
import org.springframework.data.domain.Page;

public interface ReviewService {
    Page<Review> forProduct(Long productId, int page);
    /** Trả về id dòng đơn hàng đã giao mà người dùng còn được đánh giá, hoặc null. */
    Long reviewableOrderItem(Long userId, Long productId);
    Long create(Long userId, ReviewForm form);
}
