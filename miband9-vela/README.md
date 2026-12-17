# HowAPP Tu Tiên — Mi Band 9 Quốc tế (Xiaomi Vela Quick App)

Thư mục này chứa mã nguồn mini-app mặt đồng hồ động chuẩn **192×490 px** dành cho **Xiaomi Smart Band 9** chạy **Xiaomi Vela OS**.

> **Lưu ý kiến trúc:** Định dạng mặt đồng hồ `.bin` tĩnh (EasyFace / Mi Create) không thể chạy JavaScript tính công thức RPG hay đồng bộ 2 chiều với app Android. Vì vậy dự án này được viết dạng **Vela Quick App (`.rpk`)** đóng vai trò màn hình mặt đồng hồ động có thể mở trực tiếp trên vòng.

## Tính năng trên vòng
- **Hiển thị thời gian & âm/dương thời thần** (`DƯƠNG` 05:00–17:59, `ÂM` 18:00–04:59) kèm màu sắc theo Đạo Lộ (`ORTHODOX`, `DEMONIC`, `CHAOS`).
- **Tự tính toán cục bộ trên vòng:** Đọc bước chân / nhịp tim (nếu firmware cấp quyền qua `@system.sensor`), tự cộng `deltaSteps * 0.1 * expMultiplier` vào EXP và hiển thị thanh tiến độ + 20 Đại Cảnh Giới khớp `RealmSystem.kt`.
- **Tĩnh Tọa:** Bật/tắt đo độ đứng yên cổ tay qua gia tốc kế để tích phút tĩnh tọa (`+4.0 EXP/phút`, thưởng `WIS/WIL/INT` khi đồng bộ về app).
- **Đồng bộ 2 chiều (`pages/sync`):** Gửi gói JSON `WATCH_REPORT` và nhận `SYNC_STATE` theo đúng chuẩn `WatchSyncProtocol.kt` khi nhấn **ĐỒNG BỘ NGAY**.

## Cách build ra file `.rpk`
1. Cài **Xiaomi AIoT-IDE** trên máy tính (Windows/macOS/Linux).
2. Mở thư mục `miband9-vela/` trong AIoT-IDE, thêm icon `src/common/logo.png` (96×96 px).
3. Chạy preview ở khung **192×490** (Mi Band 9) và chọn **Build / Release `.rpk`**.
4. Với **Mi Band 9 Quốc tế**, sideload file `.rpk` qua **Notify for Xiaomi** hoặc công cụ nạp `.rpk` tương thích.

## Kết nối 2 chiều với HowAPP Android
- Nếu dùng **Interconnect chính chủ** qua Mi Fitness, cần ký file `.rpk` và file APK Android bằng cùng chứng chỉ/keystore.
- Nếu dùng cầu nối trung gian (**Notify for Xiaomi / Tasker / Automate**), mở **HowAPP → Cài đặt → Đồng bộ → Mã cầu nối** để lấy:
  - Action đẩy từ app sang vòng: `com.aistudio.howapp.xianxia.WATCH_PUSH_STATE`
  - Action gửi báo cáo từ vòng về app: `com.aistudio.howapp.xianxia.WATCH_REPORT`
  - Extra keys: `payload` (chuỗi JSON) và `bridge_token` (mã bảo mật sinh cục bộ).
- Ngoài ra có thể test nhanh trực tiếp bằng nút **Đồng bộ sang vòng** / **Nhận từ vòng** (dán JSON `WATCH_REPORT`).

## Kết nối kiểu Gnavi & thông báo GPS rung trên Mi Band 9
1. Trong **HowAPP → Cài đặt → Đồng bộ**, chọn tab **Gnavi (Band 9)** để nhận diện Mi Band đã ghép đôi qua Bluetooth (không cần Auth Key) và hoàn tất 4 bước kiểm tra: Bluetooth lân cận, Thông báo, Tắt tối ưu pin nền, và GPS chính xác.
2. Mở **Mi Fitness → Thiết bị → Thông báo ứng dụng → bật HowAPP**, sau đó quay lại bấm **Thử chỉ đường lên vòng**.
3. Trong **Bản Đồ**, chạm **Truy Tung Mi Band** (hoặc chạm vào một Linh Địa bất kỳ) để đẩy mũi tên chỉ hướng (`⬆ ↗ ➡ ...`), khoảng cách và rung theo mốc `100m → 40m → 15m` sang vòng tay và gói `SYNC_STATE`.

## Lưu ý cảm biến trên Mi Band 9 Global
Tùy phiên bản firmware Vela, quyền đọc trực tiếp nhịp tim hoặc SpO2 qua `@system.sensor` có thể bị hạn chế cho app ngoài. Code đã bọc `try/catch` đầy đủ để không treo vòng và vẫn giữ nhịp tim/SpO2 đồng bộ từ Health Connect qua `SYNC_STATE`.
