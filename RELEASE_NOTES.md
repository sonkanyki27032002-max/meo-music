# MEO MUSIC — RELEASE NOTES (v2.2.1)

**Phiên bản:** `2.2.1`  
**Version Code:** `4`  
**Package ID (Debug):** `com.meomusic.app.debug` (`applicationId = com.meomusic.app`)  
**Ngày phát hành:** 2026-12-23  
**Loại bản dựng:** Debug-signed APK (đồng bộ cùng keystore ký qua GitHub Actions Secret, hỗ trợ Tự động cập nhật 1 chạm cài đè giữ nguyên toàn bộ Playlist, Yêu thích & Lịch sử).

### Nâng cấp trong v2.2.1
- **Kích hoạt Tự động cập nhật trực tuyến (Public GitHub Releases)**: Khắc phục hoàn toàn lỗi HTTP 404 trên API & link tải GitHub Release.
- **Đồng bộ chữ ký APK trên GitHub Actions**: Sử dụng `ANDROID_DEBUG_KEYSTORE_B64` (GitHub Actions Secret) giúp APK phát hành từ CI khớp 100% chứng chỉ chữ ký với bản đã cài, vượt qua bước kiểm tra SHA-256 & chữ ký của `AppUpdateManager` và cài đè không mất dữ liệu.

---

## Tính năng mới trong v2.2.0 — GIAI ĐOẠN 15: MEO MUSIC PREMIUM CAT WIDGET

### 1. 6 Giao diện Widget Mèo 3D Cao Cấp (Tách lớp riêng biệt)
Mỗi Theme sử dụng một hình ảnh mèo 3D độ phân giải cao, nền trong suốt sạch (tách riêng hoàn toàn khỏi khung nền và các nút điều khiển thật):
- **Theme 1 — Sleepy Cat**: Mèo xám trắng ngủ bình yên trên viền khung nhạc, đuôi rủ xuống cạnh phải, kính xanh đen Neon Green + biểu tượng `Zzz` khi tạm dừng.
- **Theme 2 — Headphone Cat**: Mèo đeo tai nghe trắng bạc mắt nhắm thư giãn, viền Neon Green + họa tiết cột Equalizer.
- **Theme 3 — Peeking Cat**: Mèo mở mắt to tròn dễ thương, hai chân trước bám mép khung Widget, trang trí dấu chân mèo.
- **Theme 4 — Orange Cat**: Mèo cam trắng ngủ ấm áp trên **khung nhạc giả gỗ Cozy Wooden** với vân gỗ tự nhiên, nút bấm gỗ nâu vàng và thẻ dấu chân mèo treo cạnh bên.
- **Theme 5 — Playful Cat**: Mèo nằm ngửa giơ hai chân đệm hồng đáng yêu, khung kính xanh ngọc trong suốt + dấu chân mèo trang trí.
- **Theme 6 — Cat Ears Player**: Mèo nhìn thẳng từ phía sau **khung phát nhạc hình tai mèo phát sáng Neon Green** kèm râu mèo & dấu chân phát sáng.

### 2. Điều khiển nhạc thật & Trạng thái Mèo thông minh
- Kết nối trực tiếp với Media3 `MediaSession` & Room Database: **Play/Pause** (vòng phát sáng nổi bật), **Previous**, **Next**, **Shuffle**, **Repeat (Off/All/One)**, **Favorite (lưu trực tiếp vào Room DB)**, bấm bìa/tên bài mở **Now Playing**.
- Hiển thị **Ảnh bìa Album**, **Tên bài hát**, **Nghệ sĩ**, **Thanh tiến trình phát nhạc (ProgressBar)**, **Thời gian hiện tại** và **Tổng thời lượng**.
- 3 trạng thái mèo tiết kiệm pin (không chạy vòng lặp animation nền): **Sleeping (`Zzz`)** khi dừng nhạc, **Listening (`♪`)** khi đang phát, **Happy (Trái tim phát sáng)** khi bài hát nằm trong Yêu thích.
- Hỗ trợ **Dynamic Album Color** (`Palette`) pha nhẹ màu ảnh bìa vào kính mờ & viền khung.

### 3. Hỗ trợ đa kích thước & 3 Chế độ kết hợp Lịch Âm Việt Nam
- Tự động tối ưu bố cục cho **Small**, **Medium**, **Large** khi người dùng Resize trên Launcher (không méo hình mèo, không cắt nút, không chồng chữ).
- Giữ nguyên toàn bộ **Đồng hồ kỹ thuật số (`<TextClock>` 12h/24h)**, **Lịch Dương tiếng Việt**, **Lịch Âm Việt Nam chuẩn thiên văn UTC+7 (tháng nhuận, năm nhuận)** và **Can Chi**.
- 3 Chế độ hiển thị: **Music Cat Widget**, **Clock & Calendar**, và **Music + Clock + Lunar Calendar**.

### 4. CAT WIDGET STUDIO trong Settings (Cấu hình riêng từng Widget)
- Chọn 6 Theme mèo trực quan kèm ảnh mèo thật, chọn màu viền, chọn màu nền, bật/tắt Neon Glow, điều chỉnh độ trong suốt 0–100%, bật/tắt Dynamic Album Color, ảnh bìa, Progress Bar, nút Favorite, chọn cỡ chữ, cấu hình Đồng hồ/Lịch Dương/Lịch Âm/Can Chi.
- **Xem trước trực tiếp (Live Preview)** sát thực tế và nút **APPLY WIDGET** cập nhật ngay lập tức.
- Hỗ trợ chọn và cấu hình riêng lẻ từng Widget khi người dùng đặt nhiều Widget trên màn hình chính.
