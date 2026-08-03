# Sprite linh thú / yêu thú

Thả file PNG vào thư mục này là xong — **không cần sửa một dòng Kotlin nào.**

Chưa có file nào thì game hiển thị emoji như hiện tại. Có thể làm từng con một, không cần
đủ bộ mới thấy kết quả.

## Quy ước đặt tên

```
<monsterDefId>_<state>_<cols>x<rows>.png
```

| Phần | Ý nghĩa |
|---|---|
| `monsterDefId` | Đúng `id` trong `MonsterCatalog.kt`, ví dụ `lt_bich_lang_tho` |
| `state` | `idle`, `attack`, hoặc `hurt` |
| `cols` × `rows` | Số cột và số dòng frame trong ảnh |

Frame đọc **từ trái sang phải, rồi xuống dòng**. Mọi frame phải cùng kích thước — code chia
đều chiều rộng ảnh cho `cols` và chiều cao cho `rows`.

### Ví dụ

```
lt_bich_lang_tho_idle_4x2.png     → 8 frame (4 cột, 2 dòng)
lt_bich_lang_tho_attack_6x1.png   → 6 frame trên một dòng
yt_thai_co_long_mang_idle_4x1.png → 4 frame
```

## Quy tắc

- **Tốc độ**: 10 frame/giây (cố định trong `SpriteSheet.DEFAULT_FPS`).
- **Thiếu `attack`/`hurt`**: tự lùi về `idle`. Chỉ cần `idle` là đã dùng được.
- **Tên sai quy ước**: file bị bỏ qua im lặng, có ghi log cảnh báo. Không làm sập app.
- **Pixel art**: code tắt hẳn làm mịn (`FilterQuality.None`) nên cạnh giữ nguyên độ sắc.
  Vẽ ở đúng độ phân giải muốn hiển thị, đừng vẽ to rồi thu nhỏ.
- **Kích thước gợi ý**: 96×96 hoặc 128×128 mỗi frame. Thực thể hiển thị lớn nhất ở AR
  (~150dp), nên 128px là dư dả.
- **Nền trong suốt** (PNG-32).

## Danh sách id hiện có

Lấy từ `data/map/MonsterCatalog.kt`. Thứ tự ưu tiên vẽ: **linh thú trước** — đó là thứ người
chơi ngắm nhiều nhất (Linh Thú Các, triệu hồi AR, trợ chiến).

### Linh thú (ưu tiên cao)
```
lt_bich_lang_tho        🐇 Bích Lăng Thỏ
lt_tien_hac_co_phong    🕊️ Tiên Hạc Cổ Phong
lt_hoa_loi_bao          🐆 Hỏa Lôi Báo
lt_thai_co_bich_qui     🐢 Thái Cổ Bích Quy
lt_tuong_tu_dieu        🦜 Tương Tụ Điểu
```

### Yêu thú
```
yt_xich_duyen_ho        🦊 Xích Duyên Hồ
yt_thai_co_long_mang    🐉 Thái Cổ Long Mãng
yt_bang_suong_yeu_lang  🐺 Băng Sương Yêu Lang
yt_u_moc_tho_ma         🌳 U Mộc Thọ Ma
yt_thiet_giap_bo_cap    🦂 Thiết Giáp Bọ Cạp
```

### Kỳ ngộ / Bí cảnh
```
kn_linh_duoc_dien       🌿 Linh Dược Điền
bc_co_tien_dong_phu     ⛩️ Cổ Tiên Động Phủ
bc_thien_thach_linh_mo  ☄️ Thiên Thạch Linh Mỏ
```

## Nhân vật tu sĩ (ưu tiên cao nhất nếu muốn giống game vẽ tay)

Nhân vật ở tab Tu Luyện hiện là **hình vector vẽ bằng Canvas**. Vector dù tinh chỉnh đến đâu
cũng không thành tranh vẽ được — muốn đạt chất lượng như Nhất Niệm Tiêu Dao thì phải thay bằng
tranh. Thả file vào là tự động thay, không sửa code:

```
cultivator_orthodox_idle_4x2.png    Tiên Đạo — bạch y kim tuyến, thanh tĩnh
cultivator_demonic_idle_4x2.png     Ma Đạo — hắc bào huyết văn, sừng
cultivator_chaos_idle_4x2.png       Song Tu — nửa đen nửa trắng
```

Thêm `_attack_` cho trạng thái đang luyện công (lúc bấm Vận Công Luyện Khí).

Kích thước nên **256×256 hoặc 384×384 mỗi frame** — nhân vật hiển thị lớn nhất ở tab Tu Luyện
(~200dp). Nền trong suốt, nhân vật ngồi xếp bằng, chừa khoảng trống quanh cho hào quang.

Lưu ý: nền (trời, núi, mây, sương, hoa bay) và hào quang **vẫn do code vẽ** và vẫn chạy phía
sau tranh, nên tranh chỉ cần vẽ nhân vật, không cần vẽ cảnh.

## Chỗ sprite được dùng

Tất cả đi qua một composable duy nhất là `MonsterVisual`, nên thả file vào là hiện ở mọi nơi:

- Linh Thú Các (tab Túi Đồ)
- Cảnh Giới AR — thu phục, triệu hồi, chiến đấu
- Bản đồ 3D

Marker trên bản đồ 2D vẫn dùng emoji vẽ vào bitmap, vì osmdroid cần `BitmapDrawable` tĩnh
chứ không nhận composable — cần đổi riêng nếu muốn sprite ở đó.
