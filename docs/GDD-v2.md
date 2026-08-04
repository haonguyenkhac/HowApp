# Thiên Đạo GO — Game Design Document v2

> v2 khác v1 ở một điểm căn bản: v1 được viết như một game GPS tu tiên nói chung,
> còn v2 bám vào **những gì đã tồn tại trong repo này**. Mọi hệ thống dưới đây đều
> ghi rõ trạng thái (đã có / vừa thêm / chưa có) và trỏ tới file thật.
>
> Cập nhật: 2026-08-03 · Kotlin + Jetpack Compose + Room + osmdroid + libGDX, chạy 100% local.

---

## 1. Định vị

**Không phải** "Pokémon GO phong cách tu tiên". Đó là cách mô tả dễ bán nhưng dẫn tới sai
quyết định kỹ thuật, vì nó đặt trọng tâm vào bản đồ và bắt thú — phần dễ bị copy nhất.

Định vị đúng của sản phẩm này:

> **Cơ thể thật của người chơi là lò luyện đan. Thời tiết thật là thiên thời.
> Thế giới thật là bản đồ.** Ba lớp đó cộng lại mới là "Thiên Đạo phủ lên hành tinh".

### Ba pillar, theo đúng thứ tự ưu tiên

| # | Pillar | Vì sao xếp ở đây | Trạng thái |
|---|---|---|---|
| 1 | **Thân thể → Tu vi**: bước chân, giấc ngủ, nhịp tim, SpO2, stress, vòng BLE | Đối thủ khó copy nhất. Cần tích hợp Health Connect + BLE + thiết kế cân bằng, không phải chỉ cần một cái map SDK. Đây là thứ repo đã có mà v1 GDD **không hề nhắc tới**. | Đã có |
| 2 | **Thiên thời → Linh khí**: thời tiết thật đổi hệ ngũ hành, hệ số EXP và buff | Biến "hôm nay trời mưa" thành quyết định gameplay. Rẻ để làm, gần như không ai làm. | Đã có |
| 3 | **Thế giới thật → Bản đồ**: spawn theo GPS, chiến đấu, thu phục | Dễ nhận biết nhưng cũng dễ bị so sánh trực diện với Pokémon GO. Là kênh *tiêu thụ* sức mạnh, không phải kênh tạo ra sức mạnh. | Đã có |

Hệ quả thiết kế quan trọng: **sức mạnh sinh ra từ pillar 1 và 2, được tiêu thụ ở pillar 3.**
Người chơi không thể "farm" mạnh lên bằng cách cắm mặt vào điện thoại — phải sống tử tế
ngoài đời (đi bộ, ngủ đủ, giữ stress thấp) thì tu vi mới lên nhanh.

---

## 2. Trạng thái thực tế của codebase

### Đã có

| Hệ thống | File | Ghi chú |
|---|---|---|
| Cảnh giới vô hạn | `utils/RealmSystem.kt` | 20 Đại Cảnh Giới × 10 Tiểu Cảnh Giới, vượt quá thì tự sinh "Thượng Cổ Tầng N" |
| Sức khỏe → chỉ số | `data/HealthManager.kt`, `viewmodel/CultivationViewModel.kt` | Health Connect: bước, HR, SpO2, ngủ, exercise, speed, elevation, resting HR |
| Vòng đeo tay BLE | `data/BleManager.kt` | Nguồn dữ liệu thay thế Health Connect |
| Đồng bộ nền | `data/SyncWorker.kt` | WorkManager, ghi vào SharedPreferences |
| Thời tiết → ngũ hành | `data/WeatherType.kt` | 12 loại thời tiết map từ mã WMO của Open-Meteo |
| Bản đồ GPS | `ui/MapScreen.kt`, `data/map/LocationTrackingService.kt` | osmdroid + foreground service, độ chính xác balanced-power 45s |
| Sinh spawn | `utils/SpawnGenerator.kt` | Grid 200m, xoay vòng 30 phút, seed tất định theo (cell, timeBucket) |
| Đặt tên linh địa | `utils/LinhDiaNamer.kt` | Địa danh thật → tên tu tiên |
| Tìm địa danh | `data/map/GeocodingService.kt` | Nominatim |
| 4 loại tao ngộ | `data/map/EncounterType.kt` | `YEU_THU` đánh, `LINH_THU` thu phục, `KY_NGO`/`BI_CANH` nhặt thưởng |
| Chiến đấu turn-based | `utils/BattleCalculator.kt`, `ui/BattleScreen.kt` | 4 kỹ năng, math thuần tách khỏi state |
| Thu phục linh thú | `ui/CaptureScreen.kt`, `data/map/LinhThuEntity.kt` | Tốn Bùa Thu Phục, tỉ lệ theo PER/LUK |
| Thiên kiếp & Chuyển thế | `CultivationViewModel.startTribulation()`, `performRebirth()` | |
| Chế độ Thần Hành | `MapViewModel.toggleSimulationMode()` | Giả lập di chuyển để test không cần ra ngoài |
| Hiệu ứng & shader | `ui/EffectsLibrary.kt`, `gdx/CultivationGdxRenderer.kt` | AGSL shader + libGDX |

### Vừa thêm trong đợt này

| Hệ thống | File | Nội dung |
|---|---|---|
| Thời tiết theo GPS thật | `data/HealthManager.kt` | Trước đây hardcode toạ độ Hà Nội; giờ đọc `LocationTrackingService.currentLocation`, `timezone=auto` |
| **Nhật Khoá** (nhiệm vụ hằng ngày) | `data/map/DailyQuestEntity.kt`, `ui/DailyQuestDialog.kt` | 5 nhiệm vụ, reset theo ngày địa phương, chống nhận thưởng hai lần bằng bitmask |
| **Ngũ hành tương sinh tương khắc** | `utils/ElementSystem.kt` | Áp vào sát thương hai chiều; trước đây `QiType` có 6 hệ nhưng combat không dùng |
| Sửa `dominantQi` | `CultivationViewModel.refreshDominantQi()` | Field này được khai báo nhưng **chưa bao giờ được gán**, nên luôn là EARTH. Giờ suy ra từ kho linh khí tích lũy — nếu không sửa thì toàn bộ hệ ngũ hành ở trên sẽ đứng yên vô nghĩa |
| **Linh thú tham chiến** | `utils/BattleCalculator.petStrikes()` | Pet trang bị đánh kèm mỗi lượt, sát thương theo rarity + ngũ hành |
| **Buff thời tiết có tác dụng thật** | `utils/BattleCalculator.kt` | 4 buff thời tiết trước đây chỉ là label, giờ ảnh hưởng sát thương/phòng thủ/crit |
| **Slot ngự thú theo cảnh giới** | `utils/RealmSystem.petSlotsForLevel()` | 1 slot + 1 mỗi Đại Cảnh Giới, trần 6 |
| **Định vị real-time** | `data/map/LocationTrackingService.kt`, `ui/MapScreen.kt` | Hai chế độ ECO/PRECISE; nội suy vị trí 60fps; vòng sai số; follow-mode |
| **Cảnh Giới AR** | `ar/`, `ui/ArScene.kt`, `ui/ArEncounterScreen.kt` | CameraX + cảm biến hướng, vẽ phù chú, thu phục/khai bí cảnh/triệu hồi trong AR |
| **AR chiến đấu** | `ui/ArBattleScreen.kt` | Vẽ phù để ra chiêu, né bằng cách quay người thật, pet đánh kèm |
| **Tự động tương tác** | `MapViewModel.maybeAutoInteract()` | Đi tới sát thực thể là tự khởi tao ngộ, không cần chạm marker |

### Chưa có

Trang bị / pháp bảo · công pháp (build path) · đan dược, lô đỉnh · động phủ ·
tông môn · PvP · event toàn server · **backend và tài khoản** (toàn bộ state nằm ở
Room + SharedPreferences trên máy) · AR đấu boss (AR hiện dùng cho thu phục và bí cảnh).

---

## 3. Vòng lặp lõi

```
Sống ngoài đời (đi bộ, ngủ, giữ stress thấp)
        │
        ▼
Đồng bộ ──► Linh khí theo giờ × Thiên thời giờ đó ──► Chỉ số + EXP
        │
        ▼
Ra bản đồ ──► Tao ngộ ──► Chiến đấu / Thu phục / Nhặt thưởng
        │
        ▼
Nhật Khoá ──► Lĩnh thưởng ──► Đột phá cảnh giới
        │
        ▼
Mở slot ngự thú, kỹ năng, vùng map mới
```

Điểm khác biệt so với v1: vòng lặp **bắt đầu từ cơ thể**, không bắt đầu từ bản đồ.
Người chơi không ra ngoài vẫn tiến bộ (ngủ đủ, stress thấp vẫn cộng chỉ số) — chỉ chậm hơn.
Đây là điều Pokémon GO không làm được và cũng là điều giúp giữ người chơi vào ngày mưa.

Nhịp: một chu kỳ đồng bộ + vài tao ngộ ≈ 3–10 phút.

---

## 4. Thân thể → Tu vi (pillar 1)

Nguồn dữ liệu: Health Connect (chính) hoặc vòng BLE (thay thế), qua `HealthManager`.

### Bước chân → Linh khí theo từng giờ

`CultivationViewModel.processRpgCultivationWithHistory()` không cộng tổng bước chân một cục.
Nó chia bước chân **theo từng giờ**, tra thời tiết của đúng giờ đó, rồi mới quy ra linh khí:

```
delta bước của giờ H  ──►  WeatherType của giờ H  ──►  QiType  ──►  chỉ số tương ứng
```

Nghĩa là đi bộ lúc trời giông (CHAOS, ×1.30 EXP) khác hẳn đi bộ lúc trời âm u
(EARTH, ×0.90 EXP). Đây là cơ chế lõi và là thứ đáng đầu tư nhất về sau.

| Linh khí | Chỉ số cộng |
|---|---|
| Mộc (WOOD) | DEX ×0.5, CHA ×0.2 |
| Hỏa (FIRE) | STR ×0.8, PER ×0.4 |
| Thủy (WATER) | CON ×0.6, RES ×0.3 |
| Kim (METAL) | INT ×0.5, WIL ×0.3 |
| Thổ (EARTH) | WIS ×0.4, CON ×0.2, LUK ×0.1 |

Âm/Dương chia theo giờ (`CultivationUtils.isYang`: 5h–17h là Dương), lệch nhau ít hơn 0.5
thì được cộng LUK — thưởng cho người có nhịp sinh hoạt cân bằng.

### Các nguồn khác

- Giấc ngủ: CON ×0.005/phút, INT ×0.003, WIS ×0.002, cộng thêm Thủy khí
- Nhịp tim tối đa > 120: PER (thưởng vận động cường độ cao)
- Nhịp tim nghỉ 40–65: RES (thưởng thể lực nền tốt)
- SpO2 > 95: CON + RES
- Stress < 30: WIL

### Buff từ sức khỏe

| Buff | Điều kiện | Tác dụng trong chiến đấu |
|---|---|---|
| Sung Mãn (`LINH_THAN`) | Ngủ > 420 phút | Chịu sát thương ×0.92 |
| Sục Sôi (`CHIEN_Y`) | Vận động > 30 phút | Sát thương ×1.10 |
| Dồi Dào (`LINH_KHI_DOI_DAO`) | > 8.000 bước | Sát thương ×1.08 |
| Chỉ Thủy (`TAM_NHU`) | Stress 1–29 | Crit +5% |
| Quấy Nhiễu (`TAM_MA`) | Stress > 70 **hoặc** ngủ < 240 phút | Sát thương ×0.88, chịu đòn ×1.10 |

`TAM_MA` là debuff duy nhất và nó cố ý gắn với việc thiếu ngủ / stress cao. Đây là chỗ
game nói thẳng quan điểm: sống tệ thì đạo tâm bất ổn.

---

## 5. Thiên thời (pillar 2)

`WeatherType` (12 loại) map từ mã WMO của Open-Meteo, kèm toạ độ GPS thật của người chơi.
Mỗi loại mang: một `QiType`, một hệ số EXP, một chỉ số được cộng và (có thể) một chỉ số bị trừ.

| Thời tiết | Linh khí | EXP | Bonus | Penalty |
|---|---|---|---|---|
| Giông Sét | CHAOS | ×1.30 | WIL +0.6 | — |
| Tuyết Rơi | METAL | ×1.25 | WIS +0.5 | — |
| Mưa Đá | CHAOS | ×1.20 | STR +0.6 | CON −0.2 |
| Quang Đãng | FIRE | ×1.15 | CHA +0.5 | — |
| Cuồng Phong | WOOD | ×1.10 | DEX +0.5 | — |
| Mưa Rào | WATER | ×1.10 | DEX +0.4 | — |
| Mưa | WATER | ×1.05 | CON +0.5 | — |
| Ít Mây / Mưa Phùn / Mưa Băng | WOOD / WATER / METAL | ×1.00 | DEX / CON / RES | — / — / CHA −0.2 |
| Âm U | EARTH | ×0.90 | INT +0.3 | — |
| Sương Mù | EARTH | ×0.85 | WIS +0.3 | PER −0.2 |

Thời tiết cực đoan cho EXP cao nhất — cố ý, vì đó là "thiên kiếp nhỏ": khó chịu ngoài đời,
đáng giá trong game. Nhưng không tạo áp lực ra ngoài lúc nguy hiểm, vì hệ số áp dụng cho
bước chân **đã đi**, không đòi người chơi phải đi thêm.

### Buff thời tiết

| Buff | Thời tiết | Tác dụng |
|---|---|---|
| Lôi Kiếp | Giông Sét, Mưa Đá | Sát thương ×1.20, nhưng chịu đòn ×1.10 |
| Mê Vụ | Sương Mù | Đối phương khó nhắm: chịu đòn ×0.80 |
| Tuyết Luyện | Tuyết Rơi | Chịu đòn ×0.85 |
| Cuồng Phong | Cuồng Phong | Crit +10% |

Thiên thời còn ảnh hưởng trực tiếp lên sát thương qua quan hệ ngũ hành với bản thân:
thời tiết **sinh** ngũ hành của mình → ×1.15; **trùng** → ×1.12; bị **khắc** → ×0.90.

---

## 6. Ngũ hành

`utils/ElementSystem.kt`.

```
Tương khắc:  Kim → Mộc → Thổ → Thủy → Hỏa → Kim
Tương sinh:  Mộc → Hỏa → Thổ → Kim → Thủy → Mộc
Hỗn Độn (CHAOS): đứng ngoài vòng, đánh mạnh hơn và chịu đòn nặng hơn
```

| Quan hệ | Hệ số sát thương |
|---|---|
| Khắc | ×1.35 |
| Bị khắc | ×0.75 |
| Sinh (vô tình bồi bổ đối phương) | ×0.90 |
| Có Hỗn Độn tham gia | ×1.15 |
| Trung tính | ×1.00 |

Áp dụng **hai chiều** (người chơi đánh yêu thú và yêu thú phản công), cộng thêm cho linh thú
tham chiến. Ngũ hành của người chơi là `dominantQi` — sinh ra từ linh khí tích lũy, tức là
**từ thói quen sinh hoạt và thời tiết nơi họ sống**. Người ở vùng mưa nhiều tự nhiên thiên
Thủy. Đó là chiều sâu miễn phí mà không hệ thống class cố định nào có được.

---

## 7. Cảnh giới

`RealmSystem.getFullRealmName(level)` — mỗi 10 cấp là một Đại Cảnh Giới:

```
Luyện Khí → Trúc Cơ → Kim Đan → Nguyên Anh → Hóa Thần → Luyện Hư → Hợp Thể
→ Đại Thừa → Độ Kiếp → Chân Tiên → Kim Tiên → Thái Ất → Đại La → Đạo Tổ
→ Thần Linh → Vĩnh Hằng → Hư Vô → Sáng Thế → Hỗn Độn → Thái Sơ → Thượng Cổ Tầng N…
```

Tiểu cảnh giới: Sơ Kỳ → Trung Kỳ → Hậu Kỳ → Viên Mãn → Đỉnh Phong → Nửa Bước Đột Phá →
Củng Cố Căn Cơ → Chạm Đến Quy Luật → Dung Hợp Thiên Địa → Nghịch Thiên Cải Mệnh.

Mốc Đại Cảnh Giới (`isMajorBreakthrough`) mở:
- +1 slot ngự thú (trần 6) — **đã làm**
- Thiên kiếp phải vượt — **đã có**
- Kỹ năng mới, bí cảnh cấp cao — **chưa có**

---

## 8. Chiến đấu

### Quyết định: giữ turn-based, không làm real-time

v1 GDD nghiêng về real-time 30–90 giây. v2 bác bỏ, vì ba lý do cụ thể của repo này:

1. **Ngân sách pin đã cạn.** App đang đồng thời chạy foreground location service (45s/lần),
   BLE, đồng bộ Health Connect, osmdroid và libGDX renderer. Chính v1 GDD cũng tự nhận
   diện "AR tốn pin và nóng máy" ở mục 9 — real-time combat làm nặng đúng chỗ đó.
2. **Turn-based đã có và math đã thuần.** `BattleCalculator` không phụ thuộc state, cân
   bằng lại chỉ là đổi hằng số. Real-time đòi game loop, hitbox, animation state — vài
   tháng làm lại từ đầu để đổi lấy một thứ khó cân bằng hơn.
3. **Mâu thuẫn với chính pillar 1.** Nếu combat đòi phản xạ, người chơi phải đứng lại nhìn
   màn hình. Nhưng game này muốn họ *đi bộ*. Turn-based chơi được khi đang đi.

Chiều sâu đến từ **chuẩn bị trước trận** thay vì thao tác trong trận: ngũ hành của mình,
thiên thời hôm nay, buff sức khỏe đang có, và bộ linh thú mang theo.

### AR chiến đấu — nơi "tương tác trực tiếp" thực sự nằm

Quyết định trên vẫn giữ, nhưng **AR mở ra một hướng thứ ba** không có ở cả turn-based lẫn
real-time action: thao tác bằng *thân thể và không gian thật* thay vì bằng ngón tay trên
d-pad ảo. Bật toggle "Đấu AR" thì giao đấu diễn ra trong camera:

| Yếu tố | Cách hoạt động |
|---|---|
| Vị trí yêu thú | Neo **ngay trước mặt** lúc mở camera, rồi đứng yên trong không gian thật. Chỉ đảo nhẹ ±7°. Có nút "ĐƯA VỀ TRƯỚC MẶT" khi mất dấu |
| Đánh thường | **Một lần chạm nút CHÉM** → Trảm Tiên Kiếm, không tốn chân khí |
| Chiêu mạnh | Vẽ phù chú; mỗi phù ứng một kỹ năng (xem bảng dưới) |
| Ngắm | Yêu thú chỉ cần nằm trong vòng 30° là đánh được |
| Né | Cảnh báo đỏ + rung máy, cho **3 giây** để **bấm nút NÉ ĐÒN** hoặc **quay người lệch hơn 28°** |
| Nhịp địch | Tập kích mỗi 9 giây theo thời gian thật, không theo lượt |
| Pet | Vẫn đánh kèm mỗi lần Đạo Hữu ra chiêu, y như combat thường |

**Nguyên tắc cân bằng AR: hình ảnh AR là phần thưởng, không phải bài kiểm tra.** Bản đầu bắt
người chơi đồng thời (1) truy tìm mục tiêu ở một hướng la bàn bất kỳ — có thể ngay sau lưng,
(2) giữ máy trong vòng 20° khi mục tiêu đang trôi ±35°, (3) quay người 45° trong 1.6 giây để
né, (4) vẽ đúng hình phù bằng một ngón tay. Cộng lại là không chơi được. Mọi thao tác bắt buộc
giờ đều có **đường thay thế bằng một lần chạm**, và hướng cảm biến được lọc thông thấp
(α = 0.18) để thực thể không rung theo nhiễu từ kế.

**Phù chú → kỹ năng** (cùng bốn kỹ năng của combat thường, nên toàn bộ cân bằng vẫn nằm ở
`BattleCalculator` — AR chỉ đổi *cách nhập lệnh*, không đổi hệ số):

| Phù | Kỹ năng | Chân khí |
|---|---|---|
| Trấn Yêu Phù 丨 | Trảm Tiên Kiếm | 0 |
| Phong Ấn Phù ◯ | Hộ Thể Tụ Khí | 15 |
| Lôi Đình Phù 乙 | Cửu Thiên Lôi Đình | 25 |
| Khai Môn Phù ✕ | Trảm Sát Thần Thông | 40 |

**Điểm cân bằng quan trọng:** ở AR, yêu thú **không phản công theo lượt**. Sát thương của nó
chỉ đến từ các đòn tập kích có báo trước và né được. Nếu giữ cả hai thì AR khó gấp đôi mà
không có gì bù lại. Đổi lại, AR đòi giữ máy hướng đúng mục tiêu và xoay người liên tục —
mệt hơn nhưng nhập vai hơn. Người chơi chọn bằng toggle, không bị ép.

### Công thức

```
HP  = 80 + CON×4 + level×8
MP  = 40 + INT×2 + WIL×2
HP yêu thú  = 50 × battleTier
ATK yêu thú = 8 × battleTier
```

| Kỹ năng | Khí | Hiệu quả |
|---|---|---|
| Trảm Tiên Kiếm | 0 | 10 + STR×1.2 + level×0.5 |
| Cửu Thiên Lôi Đình | 25 | 20 + INT×1.5 + WIL×0.8 |
| Hộ Thể Tụ Khí | 15 | Hồi 15 + CON + WIL×0.5, giảm nửa sát thương lượt này |
| Trảm Sát Thần Thông | 40 | 35 + STR×0.8 + PER×1.0, crit ×2 (tỉ lệ (LUK+PER)/200 + buff) |

Sát thương cuối = công thức trên × ngũ hành × thiên thời × buff.

### Linh thú tham chiến

```
Sát thương pet = (6 + level×0.4 + statBonus×1.5) × hệ số rarity × ngũ hành
hệ số rarity: COMMON 1.0 · UNCOMMON 1.2 · RARE 1.5 · EPIC 1.9 · LEGENDARY 2.4
```

Pet đánh **mỗi lượt**, kể cả lượt người chơi dùng kỹ năng phòng thủ. Vì thế slot ngự thú
bắt buộc phải có trần — không thì trang bị cả bộ sưu tập là thắng mọi trận.

---

## 9. Nhật Khoá

`data/map/DailyQuestEntity.kt`. Một hàng duy nhất trong DB, reset tại chỗ khi sang ngày mới
(so `dateKey` với ngày địa phương trước mỗi lần ghi, nên app mở xuyên đêm vẫn reset đúng).

| Nhiệm vụ | Mục tiêu | Thưởng | Nguồn đếm |
|---|---|---|---|
| Hành Cước Tam Thiên | 3.000 bước | 30 Linh Thạch + 40 EXP | Health Connect |
| Luyện Công Nhật Khoá | 1 lần luyện hoá | 15 Linh Thạch + 25 EXP | Đồng bộ thành công |
| Trảm Yêu Trừ Ma | 3 yêu thú | 1 Yêu Đan + 60 EXP | Thắng trận |
| Thu Phục Linh Thú | 1 linh thú | 1 Bùa Thu Phục + 50 EXP | Thu phục |
| Thải Linh Tầm Bảo | 3 kỳ ngộ/bí cảnh | 25 Linh Thạch + 30 EXP | Nhặt thưởng |

Không nhiệm vụ nào đòi người chơi đi tới một địa điểm cụ thể — cố ý, để người ở vùng ít
điểm POI hoặc người không tiện ra ngoài vẫn hoàn thành được phần lớn Nhật Khoá.

---

## 10. Kinh tế

| Tài nguyên | Nguồn | Chỗ tiêu |
|---|---|---|
| Bùa Thu Phục | Bí cảnh, Nhật Khoá | Thu phục linh thú ✅ |
| Linh Thạch | Thắng trận, kỳ ngộ, Nhật Khoá | **Chưa có** ❌ |
| Yêu Đan | Thắng trận (25%), Nhật Khoá | **Chưa có** ❌ |

Đây là lỗ hổng kinh tế lớn nhất hiện tại: hai trong ba loại tài nguyên chỉ tăng, không bao
giờ giảm. Con số sẽ phình vô nghĩa và mọi phần thưởng mất giá trị.

**Ưu tiên số 1 sau đợt này**: tạo sink. Đề xuất theo thứ tự:
1. **Trang bị / pháp bảo** — Linh Thạch mua và nâng cấp
2. **Đan dược** — Yêu Đan luyện thành đan, dùng khi đột phá hoặc trước trận khó
3. **Tăng tỉ lệ thu phục** — Linh Thạch mua bùa cấp cao

---

## 11. Roadmap

Roadmap v1 chia 3 giai đoạn theo content. v2 chia theo **rào cản kỹ thuật**, vì đó mới là
thứ quyết định thứ tự làm được.

### Giai đoạn A — Hoàn thiện vòng lặp đơn máy (không cần backend)

Toàn bộ làm được với Room + SharedPreferences hiện tại.

1. ~~Nhật Khoá~~ ✅
2. ~~Ngũ hành trong combat~~ ✅
3. ~~Linh thú tham chiến + slot theo cảnh giới~~ ✅
4. **Trang bị / pháp bảo** — sink cho Linh Thạch, chiều sâu build
5. **Đan dược + lô đỉnh** — sink cho Yêu Đan, gắn với đột phá
6. **Công pháp** — chọn hướng build (Kiếm/Pháp/Thể/Ngự Thú/Phù Tu) bằng cách đổi hệ số
   kỹ năng, không cần class cố định
7. **Boss theo linh mạch** — dùng lại `SpawnGenerator` với tier cao, cooldown dài
8. **Động phủ** — base cá nhân, nơi linh thú không trang bị vẫn sinh lợi

### 🚧 Cổng kiến trúc: BACKEND

Mọi thứ dưới đây **không thể** làm dần từ code hiện tại. Hiện `SyncWorker` chỉ ghi
SharedPreferences; không có tài khoản, không có server, không có chống gian lận.
Phải quyết trước khi hứa bất cứ tính năng xã hội nào:

- Chọn hạ tầng (Firebase là đường ngắn nhất: Auth + Firestore + Functions)
- Di trú state từ SharedPreferences/Room lên server, giữ chế độ chơi offline
- Chống giả mạo GPS (kiểm tra tốc độ di chuyển, `isFromMockProvider`, so sánh với bước chân
  Health Connect — đi 5km mà 0 bước là dấu hiệu rõ ràng)
- Xác thực dữ liệu sức khỏe phía server để chống sửa client

### Giai đoạn B — Sau khi có backend

Tông môn · chiếm linh mạch · PvP · event toàn server · raid nhiều người · bảng xếp hạng.

### Giai đoạn C — AR ✅ (đã làm phần lõi)

**Quyết định kỹ thuật: không dùng ARCore.** ARCore đòi Google Play Services for AR, chỉ chạy
trên danh sách máy được hỗ trợ, kéo theo hàng chục MB và cần asset 3D thật. Nhưng đọc lại đúng
những gì tài liệu gốc muốn — "triệu hồi linh thú trước mắt", "mở bí cảnh", "vẽ phù chú" — thì
yêu cầu thực sự chỉ là **thực thể đứng yên tại một hướng trong thế giới thực khi người chơi
quay máy**. Vector quay của thiết bị làm được đúng việc đó, chạy trên mọi máy có gyroscope
(hoặc chỉ cần accelerometer + từ kế), và không cần một asset 3D nào.

| Thành phần | File | Nội dung |
|---|---|---|
| Neo hướng | `ar/ArOrientationTracker.kt` | `TYPE_ROTATION_VECTOR` → azimuth (la bàn) + pitch, bù trục theo hướng màn hình |
| Nhận dạng phù chú | `ar/TalismanRecognizer.kt` | 4 phù, phân biệt bằng đặc trưng hình học (khép kín, số khúc gấp, độ thẳng, cắt nhau) |
| Màn hình AR | `ui/ArEncounterScreen.kt` | CameraX Preview (không ImageAnalysis) + thực thể neo + vùng vẽ + HUD |

Thực thể được chiếu lên màn hình theo góc lệch so với tâm ống kính (FOV ngang 62°, dọc 48°).
Ra ngoài khung thì hiện mũi chỉ hướng "quay sang trái/phải" kèm nút đưa về trước mặt.

**Hướng neo được đặt bằng chính hướng máy lúc mở camera** (`rememberArAnchor`), giống cách
Pokémon GO đưa Pokémon vào khung hình. Bản đầu suy hướng tất định từ `spawnId` — nghe hợp lý
về mặt "thế giới nhất quán" nhưng thực tế nghĩa là mục tiêu có 50% khả năng nằm sau lưng, và
người chơi phải quay nửa vòng mới thấy. Sau khi neo, thực thể vẫn đứng yên trong không gian
thật khi quét máy — đó mới là cảm giác AR — chỉ là điểm bắt đầu luôn nằm trong khung hình.

**Bốn loại phù chú**

| Phù | Cách vẽ | Dùng cho |
|---|---|---|
| Phong Ấn Phù ◯ | Vòng tròn khép kín | Thu phục linh thú |
| Khai Môn Phù ✕ | Hai nét chéo cắt nhau | Khai mở bí cảnh / kỳ ngộ |
| Trấn Yêu Phù 丨 | Một nét dọc thẳng | (dành cho AR chiến đấu) |
| Lôi Đình Phù 乙 | Đường gấp khúc ≥3 khúc | (dành cho AR chiến đấu) |

**AR là lợi thế, không phải cửa sau.** Vẽ đúng phù không đảm bảo thu phục thành công: độ chuẩn
nét vẽ cộng tối đa **+25%** vào tỉ lệ cơ bản, vẫn tốn 1 Bùa Thu Phục, vẫn phải trong tầm 50m.
Người không dùng AR chơi được đầy đủ, chỉ kém lợi thế một chút.

**Kiểm soát pin:** AR mở theo từng lần tao ngộ, chỉ dùng use-case Preview (không xử lý khung
hình), và `unbindAll()` khi rời màn hình — nếu không camera sẽ tiếp tục chạy vì `bindToLifecycle`
neo vào lifecycle của Activity.

**AR chiến đấu** đã làm (xem mục 8). Còn thiếu: boss riêng cho AR (hiện AR dùng chung yêu thú
với combat thường), và raid nhiều người — cái sau phải chờ backend.

---

## 12. Rủi ro

| Rủi ro | Đánh giá | Đối phó |
|---|---|---|
| Giả mạo GPS | Cao, nhưng chỉ thành vấn đề khi có PvP/xếp hạng | Đối chiếu chéo với bước chân Health Connect — cơ chế mà game GPS thuần không có |
| Pin ở chế độ định vị PRECISE | 1Hz high-accuracy tốn đáng kể | Chỉ bật khi tab Bản Đồ mở, tự về ECO khi rời (`setMapScreenActive`) |
| Không có sink tài nguyên | **Đang xảy ra** | Trang bị + đan dược, ưu tiên số 1 |
| Wipe DB khi đổi schema | Đang bật `fallbackToDestructiveMigration(dropAllTables = true)` | Chấp nhận trong lúc dev; phải viết Migration thật trước khi phát hành |
| Phụ thuộc Health Connect | Không phải máy nào cũng có | Đã có đường BLE thay thế + chế độ Thần Hành |
| Pin | Location service + BLE + shader + libGDX cùng chạy | Đã dùng balanced-power 45s; giữ combat turn-based; AR để cuối |
| An toàn khi đi đường | Một phần | Tự động tương tác **tự ngắt khi tốc độ > 5 m/s (≈18 km/h)** — nhanh hơn chạy bộ thì gần như chắc chắn đang trên xe. Cả tự-cảm-ứng và đấu-AR đều là toggle người chơi tự tắt được |
| Quyền riêng tư vị trí | Chưa có chính sách | Chỉ lưu toạ độ nơi thu phục; cần policy trước khi có backend |

---

## 13. Monetization

Không bán sức mạnh. Đặc biệt **không bán bước chân, giấc ngủ hay chỉ số** — bán những thứ
đó là phá thẳng pillar 1, tức là phá luôn lý do tồn tại của sản phẩm.

Bán được: skin kiếm/pet/pháp trận, hiệu ứng kỹ năng, avatar, trang trí động phủ, Battle Pass.
Cân nhắc: mở thêm slot ngự thú — nhưng cẩn thận, đây là ranh giới pay-to-win.

---

## 14. Câu hỏi còn treo

1. **Backend hay không?** Nếu chấp nhận game đơn máy vĩnh viễn thì bỏ hẳn tông môn/PvP khỏi
   tầm nhìn và dồn sức cho chiều sâu build — cũng là một lựa chọn hợp lý, không phải thất bại.
2. **Xử lý người chơi khuyết tật vận động?** Toàn bộ pillar 1 dựa vào bước chân. Cần đường
   tu luyện thay thế (thiền định theo nhịp tim? SpO2? thời gian ngủ?) — không chỉ vì công
   bằng, mà vì đây là một phân khúc người chơi thật.
3. **Đơn vị đo cân bằng?** Hiện chưa có mục tiêu rõ: bao nhiêu bước để lên 1 cấp ở Luyện Khí?
   Ở Kim Đan? Cần một bảng đường cong trước khi thêm nhiều nội dung.
4. **Chuyển thế (rebirth) cho lại gì?** Đã có code nhưng chưa có thiết kế phần thưởng.
