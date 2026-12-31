# Hướng dẫn chạy (Windows + VS Code + SQL Server 2022)

## 1. Chuẩn bị
- JDK 17 hoặc 21 (bắt buộc; kiểm tra: `java -version`, và đặt biến JAVA_HOME)
- Maven 3.9.11 (`mvn -v` phải chạy được; nếu chưa, thêm `apache-maven-3.9.11\bin` vào PATH)
- VS Code: Extension Pack for Java, Spring Boot Extension Pack (nên có thêm SQL Server - mssql)
- Internet ở lần chạy đầu để Maven tải thư viện

## 2. SQL Server 2022
1. Mở **SQL Server Configuration Manager** > Protocols for MSSQLSERVER > bật **TCP/IP** > trong tab
   IP Addresses, mục IPAll đặt TCP Port = 1433 > khởi động lại dịch vụ SQL Server.
2. Trong SSMS: chuột phải server > Properties > Security > chọn **SQL Server and Windows Authentication mode**,
   bật login `sa` và đặt mật khẩu, rồi khởi động lại dịch vụ.
3. Chạy file `database/create_database.sql`. Bảng và dữ liệu mẫu được tạo tự động khi web chạy lần đầu.

Nếu máy dùng instance SQLEXPRESS: vẫn bật TCP/IP và đặt cổng 1433 cho instance đó.

## 3. Cấu hình riêng
Trong `src/main/resources`, copy `secret.properties.example` thành `secret.properties`, sửa mật khẩu `sa`.

- **Gmail OTP**: bật xác minh 2 bước > tạo "Mật khẩu ứng dụng" > điền `spring.mail.username/password`.
  Chưa điền thì OTP in ra terminal (dòng `[CHUA CAU HINH MAIL] OTP ...`).
- **Cloudinary**: tạo tài khoản miễn phí, điền cloud-name, api-key, api-secret.
  Chưa điền thì file lưu ở `C:\Users\<tên>\camera-chain-uploads`.

Khi demo chấm điểm nên cấu hình cả hai vì kế hoạch yêu cầu OTP qua Gmail và ảnh trên Cloudinary.

## 4. Chạy cách 1 - nhanh nhất (Tomcat nhúng)
Mở thư mục `camera-chain-ecommerce` bằng VS Code (File > Open Folder), mở Terminal:

    mvn clean spring-boot:run

Thấy `Started CameraChainApplication` thì vào http://localhost:8080

## 5. Chạy cách 2 - Tomcat 10.1.44
Tắt cách 1 trước (cùng cổng 8080). Sửa đường dẫn Tomcat cho đúng máy (PowerShell):

    mvn clean package -DskipTests
    $env:CATALINA_HOME="C:\apache-tomcat-10.1.44"
    Copy-Item target\camera-chain.war "$env:CATALINA_HOME\webapps\" -Force
    & "$env:CATALINA_HOME\bin\catalina.bat" run

Vào http://localhost:8080/camera-chain/ (nhớ có `/camera-chain/`). Đổi code hoặc secret.properties thì build và copy lại.

## 6. Tài khoản mẫu (mật khẩu chung: `Camera@123`)

**Link đăng nhập:** http://localhost:8080/login

| Vai trò | Email đăng nhập | Link trang quản lý / test |
|---|---|---|
| **Admin** | `admin@camera.test` | http://localhost:8080/admin |
| **Manager** | `manager@camera.test` | http://localhost:8080/manager |
| **Shipper** | `shipper@camera.test` | http://localhost:8080/shipper |
| **Vendor 1, 2, 3** | `vendor1@camera.test`, `vendor2@camera.test`, `vendor3@camera.test` | http://localhost:8080/vendor |
| **User 1** | `user@camera.test` | http://localhost:8080/ (có 2 đơn đã giao chưa đánh giá) |
| **User 2** | `user2@camera.test` | http://localhost:8080/ (đã đánh giá) |

## 7. Hướng dẫn test nhanh chức năng Quản trị & Giao vận (TV4)
1. **Admin (`admin@camera.test` → `/admin`):**
   - Xem KPI tổng doanh thu, biểu đồ Chart.js trạng thái đơn hàng và bảng giao dịch gần đây.
   - Vào **Người dùng** (`/admin/users`) để tìm kiếm, khóa/mở khóa tài khoản (hệ thống chặn khóa tài khoản `ADMIN`) và đổi cấp độ.
   - Vào **Cửa hàng** (`/admin/stores`) và **Sản phẩm** (`/admin/products`) để lọc, duyệt hoặc cấm.
   - Vào **Danh mục & Thuộc tính** (`/admin/categories`) để thêm danh mục cha–con, ẩn/khôi phục và thêm thuộc tính `Style`.
   - Vào **Hoa hồng, Voucher & VC** (`/admin/system`) để cấu hình hoa hồng (0–100%), tạo voucher toàn sàn và đơn vị vận chuyển.
2. **Manager (`manager@camera.test` → `/manager`):**
   - Duyệt sản phẩm chờ duyệt và chọn Shipper để bấm **Giao đơn** cho các đơn `CONFIRMED` (hệ thống chặn giao trùng hoặc giao đơn đã hoàn tất).
   - Nếu Shipper báo giao thất bại (`RETURN_REFUND`), đơn tự động mở lại nút **Giao lại** để phân công lần tiếp theo.
3. **Shipper (`shipper@camera.test` → `/shipper`):**
   - Xem danh sách đơn được phân công và thống kê hiệu suất / COD đã thu.
   - Cập nhật trạng thái tuần tự: **Đã lấy** (`PICKED_UP`) → **Đang giao** (`SHIPPING`) → **Đã giao** (`DELIVERED`) hoặc **Thất bại** (`RETURN_REFUND`). Khi đơn kết thúc, các nút thao tác sẽ tự động khóa.

