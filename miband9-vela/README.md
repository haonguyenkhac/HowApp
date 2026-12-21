# HowAPP Tu Tiên — Mi Band 9 Quốc tế (Xiaomi Vela Quick App)

Thư mục này chứa mã nguồn mini-app mặt đồng hồ động chuẩn **192×490 px** dành cho **Xiaomi Smart Band 9** chạy **Xiaomi Vela OS**.

> **Lưu ý kiến trúc:** Định dạng mặt đồng hồ `.bin` tĩnh (EasyFace / Mi Create) không thể chạy JavaScript tính công thức RPG hay đồng bộ 2 chiều với app Android. Vì vậy dự án này được viết dạng **Vela Quick App (`.rpk`)** đóng vai trò màn hình mặt đồng hồ động có thể mở trực tiếp trên vòng.

## Tính năng trên vòng (v1.2.0)
- **Mặt đồng hồ tối giản (`pages/index`):** Giờ lớn trên nền AMOLED đen, vòng Cảnh Giới + nhãn Ngũ Hành (`KIM/MỘC/THỦY/HỎA/THỔ`) + `% EXP`, thanh mục tiêu 3.000 bước/ngày, nhịp tim, nút tắt `TỌA` / `ĐB` và thanh dẫn đường nhanh khi có đích ghim.
- **Màn hình dẫn đường riêng (`pages/nav`):** Mũi tên lớn chuẩn BMP (`↑ ↗ → ↘ ↓ ↙ ← ↖`), khoảng cách, thời gian dự kiến, đổi màu theo mốc (`100m → 40m → 15m`) và rung nhẹ khi tới gần đích.
- **Tự tính & tiết kiệm pin:** Chạy nhịp 10s khi rảnh (1s khi tĩnh tọa), ghi storage có tiết lưu; đọc bước chân/nhịp tim cục bộ và cộng EXP khớp công thức app Android.
- **Đồng bộ 2 chiều (`pages/sync`):** Gửi `WATCH_REPORT` / nhận `SYNC_STATE` (cả bản đầy đủ và bản nén) kèm giới hạn chờ 8s tránh treo nút.

## File `.rpk` đã build sẵn
- Bản `.rpk` release đã ký (v1.2.0, ~24 KB, icon 96×96, biên dịch bằng `aiot-toolkit 2.0.5`) đã được đóng gói sẵn tại:
  - `miband9-vela/dist/com.aistudio.howapp.xianxia.release.1.2.0.rpk`
  - `app/src/main/assets/howapp_miband9.rpk` (có nút **Lưu .rpk** và **Thử nạp BLE** ngay trong **HowAPP → Cài đặt → Đồng bộ**).
- Với **Mi Band 9 Quốc tế**, sideload file `.rpk` này qua **Notify for Xiaomi** hoặc công cụ nạp `.rpk` tương thích.
- Nếu muốn tự build lại từ mã nguồn: chạy `aiot build` hoặc `aiot release` (qua `aiot-toolkit`) hoặc mở `miband9-vela/` trong **Xiaomi AIoT-IDE**.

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
