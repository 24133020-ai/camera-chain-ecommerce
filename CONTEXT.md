# CONTEXT - quy ước chung của nhóm (đính kèm file này khi nhờ AI viết code)

## Công nghệ
Spring Boot 3.5 (Java 17+), Spring MVC, Spring Data JPA, SQL Server 2022, Thymeleaf + Layout Dialect,
Bootstrap 5.3, Spring Security + JWT (cookie HttpOnly AUTH_TOKEN hoặc header Bearer).

## Cấu trúc 3 tầng (package com.camerachain)
controller/<guest|user|vendor|admin|shipper|api> -> service/<module> (+ service/impl) -> repository -> entity

## Bảng / Entity (đã tạo đủ, mỗi người bổ sung method trong Repository của mình)
users User, roles Role, user_addresses UserAddress, otp_tokens OtpToken, user_levels UserLevel,
stores Store, store_staffs StoreStaff, store_levels StoreLevel, commissions Commission,
categories Category, styles Style, style_values StyleValue, user_follow_stores UserFollowStore,
products Product, product_images ProductImage, product_camera_specs ProductCameraSpec,
product_style_values (Product.styleValues), user_follow_products UserFollowProduct, viewed_products ViewedProduct,
carts Cart, cart_items CartItem, orders Order, order_items OrderItem, vouchers Voucher, deliveries Delivery,
transactions Transaction, reviews Review, review_media ReviewMedia, shipper_assignments ShipperAssignment,
chat_messages ChatMessage, notifications Notification, gear_builds GearBuild, gear_build_items GearBuildItem

## Enum
- RoleName: USER, VENDOR, MANAGER, ADMIN, SHIPPER
- OrderStatus: NEW, CONFIRMED, PICKED_UP, SHIPPING, DELIVERED, CANCELLED, RETURN_REFUND
- ComponentType: BODY, LENS, FLASH, ADAPTER, FILTER, ACCESSORY
- PaymentMethod: COD, VNPAY, MOMO | PaymentStatus: UNPAID, PAID, REFUNDED
- ProductStatus: PENDING, APPROVED, BANNED (kèm cờ active) | StoreStatus: PENDING, APPROVED, BANNED

## Thông số tương thích (dùng cho Gear Builder)
- lensMount: "Sony E", "Canon RF", "Canon EF", "Nikon Z", "Nikon F", "Fuji X"
- ADAPTER: lensMount = ngàm phía ống kính, targetMount = ngàm phía thân máy
- sensorFormat: "Full-Frame", "APS-C"; hotShoeType: "Sony MI", "Canon", "Nikon", "Fuji", "Universal"

## URL và quyền (SecurityConfig)
- Công khai: /, /products/**, /category/{slug}, /stores/**, /users/{id}, /gear-builder, /api/products
- Đăng nhập: /user/**, /api/user/**, /vendor/register, và mọi URL không liệt kê (vd /cart, /checkout)
- /vendor/** VENDOR | /manager/** MANAGER, ADMIN | /admin/** ADMIN | /shipper/** SHIPPER
- Trang/API công khai mới (vd IPN thanh toán, WebSocket) phải nhờ TV1 thêm vào SecurityConfig.

## Code dùng chung
- Người đăng nhập trong controller: @AuthenticationPrincipal AppUserDetails me (me.getId())
- Trong template: ${currentUser} (id, fullName, email, roleName) - là DTO, không phải Entity
- Lỗi nghiệp vụ: throw new BusinessException("..."); không tìm thấy: NotFoundException
- Upload file: FileStorageService.upload(file, "thu-muc", choPhepVideo).url()
- Form POST phải dùng th:action (tự gắn CSRF). AJAX POST gửi header lấy từ meta _csrf, _csrf_header.
- Đã bật open-in-view: không đọc Entity trong transaction readOnly rồi sửa chính nó trong cùng request
  (thay đổi sẽ không được lưu).
- Thêm giá trị vào enum sau khi đã tạo DB: phải xóa CHECK constraint cũ hoặc tạo lại DB.

## Giao diện
- Trang khách: layout:decorate="~{layouts/main-layout}"; trang quản lý: layouts/dashboard-layout
- Nội dung đặt trong layout:fragment="content"; thẻ sản phẩm: ~{fragments/common :: card(${p})}
- Màu: nền #f8f9fa, header/footer #121417, nhấn #e85d04 (class btn-accent, accent)

## Git
main (chỉ TV1 merge), develop, feat/tv<số>-<chức-năng>. Commit: feat|fix|ui|refactor|docs(module): mô tả
pom.xml, application.yml, SecurityConfig, main-layout chỉ TV1 sửa.

## Điểm tích hợp TV3 và TV4
- Thay đổi trạng thái giao hàng hoặc hủy qua `OrderService.changeStatus(orderId, next, note)` trong giao dịch. Bên gọi phải kiểm tra quyền với đơn hàng và phân công Shipper trước khi gọi.
- Cửa hàng và sản phẩm mới ở trạng thái `PENDING`. TV4 duyệt bằng `StoreStatus.APPROVED` và `ProductStatus.APPROVED`.
- Rút tiền đã giữ số dư khi tạo giao dịch `WITHDRAW/PENDING`. Khi từ chối, cập nhật `REJECTED` và hoàn đúng số tiền một lần trong cùng giao dịch. Khi duyệt, đặt `SUCCESS` sau đối soát.
- Trạng thái `REFUNDED` thuộc sổ nội bộ. Giao dịch `REFUND/PENDING` cần đối soát trước khi ghi nhận tiền đã hoàn qua cổng thanh toán.
- Chạy kiểm thử SQL Server với `CAMERA_CHAIN_TEST_DB_PASSWORD` trỏ tới database riêng `CameraChainTest` trên cổng 1433. Profile test tạo và dọn bảng trong database này.
