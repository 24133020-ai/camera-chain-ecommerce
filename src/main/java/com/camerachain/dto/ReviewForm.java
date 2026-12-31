package com.camerachain.dto;

import jakarta.validation.constraints.*;
import org.springframework.web.multipart.MultipartFile;
import java.math.BigDecimal;
import java.util.*;

public class ReviewForm {
    @NotNull
    private Long orderItemId;

    @Min(value = 1, message = "Chọn từ 1 đến 5 sao")
    @Max(value = 5, message = "Chọn từ 1 đến 5 sao")
    private int rating = 5;

    @NotBlank(message = "Vui lòng nhập nội dung")
    @Size(max = 2000, message = "Tối đa 2000 ký tự")
    private String content;

    private List<MultipartFile> files = new ArrayList<>();

    public Long getOrderItemId() { return orderItemId; }
    public void setOrderItemId(Long orderItemId) { this.orderItemId = orderItemId; }
    public int getRating() { return rating; }
    public void setRating(int rating) { this.rating = rating; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public List<MultipartFile> getFiles() { return files; }
    public void setFiles(List<MultipartFile> files) { this.files = files; }
}
