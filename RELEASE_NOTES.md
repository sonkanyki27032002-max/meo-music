# MEO MUSIC — RELEASE NOTES (v2.1.0)

**Phiên bản:** `2.1.0`  
**Version Code:** `2`  
**Package ID (Debug):** `com.meomusic.app.debug` (`applicationId = com.meomusic.app`)  
**Ngày phát hành:** 2026-12-23  
**Loại bản dựng:** Debug-signed APK (tương thích nâng cấp trực tiếp lên bản `MeoMusic-v1.0`/`v2.0` đã cài trước đó mà không mất dữ liệu; không tự tạo signing key mới thay thế).

---

## Tính năng mới & Nâng cấp chính

### 1. Real Android Lock Screen & Media Notification (Media3)
- Gỡ bỏ màn hình khóa & AOD mô phỏng giả trong ứng dụng.
- Tích hợp Media3 `MediaSessionService` đơn nhất, hiển thị đầy đủ tên bài hát, nghệ sĩ, album, ảnh bìa trên màn hình khóa thật của Android, MediaStyle Notification, tai nghe Bluetooth AVRCP và AOD được nhà sản xuất hỗ trợ.
- Hỗ trợ điều khiển Play/Pause, Previous/Next, Seek và đồng bộ trạng thái 2 chiều ngay cả khi khóa màn hình hoặc đóng giao diện ứng dụng.

### 2. Meo Music Smart Widget (Home Screen)
- Widget Android thực sự có thể thay đổi kích thước (**Small / Medium / Large**) kết hợp:
  - **Đồng hồ kỹ thuật số** dùng `<TextClock>` gốc của Android (hỗ trợ 12h/24h, không chạy service nền, tiết kiệm pin).
  - **Lịch Dương tiếng Việt** (VD: `Thứ Tư, 23/12/2026`), tự động cập nhật khi sang ngày mới.
  - **Lịch Âm Việt Nam chuẩn thiên văn (UTC+7)** hỗ trợ đầy đủ năm nhuận, tháng nhuận âm lịch và tùy chọn hiển thị Can Chi (Ngày / Tháng / Năm).
  - **Trình phát nhạc trực tiếp** kết nối MediaSession (Ảnh bìa, Tên bài, Nghệ sĩ, Previous / Play-Pause / Next, hiển thị `"Chạm để nghe nhạc"` khi trống).
- Tự phục hồi sau khi khởi động lại điện thoại (`BOOT_COMPLETED`) và tùy biến toàn diện trong **Settings → Smart Widget** (Giao diện, Màu nhấn, Độ trong suốt 0–100%, Cỡ chữ, Bật/tắt từng thành phần).

### 3. Audio Engine thật & Trung thực
- **10-Band Equalizer thật** (`DynamicsProcessing` API 28+ / `Equalizer` nội suy tần số API 26–27) gắn trực tiếp vào `exoPlayer.audioSessionId`, kèm **Bass Boost** và **Pure Audio Mode**.
- **Live Stereo Analog VU Meter & 16-Band Spectrum Visualizer** đọc mẫu PCM trực tiếp từ ExoPlayer (`PcmAudioProcessor`) không cần quyền micro.
- **Đọc thông số âm thanh thật**: phân tích header FLAC/WAV/DSF/ID3v2, ReplayGain (`Track`/`Album`), tốc độ phát (`0.5x–2.0x`), phát hiện thiết bị ngõ ra qua `AudioDeviceCallback` và định dạng giải mã trực tiếp từ `ExoPlayer.onTracksChanged`.
- **Lời bài hát `.lrc` & nhúng thật** kèm trình dán/chỉnh sửa lưu vào cơ sở dữ liệu.

### 4. Sửa triệt để Playlist, Thư viện & Bảo vệ dữ liệu
- Sửa hoàn toàn lỗi tạo Playlist không mở được, sửa lỗi "Tạo & Thêm" không thêm bài, sửa lỗi nút xóa trong Playlist xóa nhầm file nhạc.
- Bổ sung Đổi tên Playlist, Thêm bài trực tiếp trong Playlist, Sắp xếp thứ tự bài lên/xuống, Xuất/Nhập M3U, tab Thể loại, Sắp xếp 6 kiểu, Hành động hàng loạt, Quản lý thư mục loại trừ, và Khôi phục hàng đợi (Queue Recovery).
- Loại bỏ `.fallbackToDestructiveMigration()` và bổ sung `MIGRATION_3_4` bảo toàn 100% dữ liệu người dùng.
- **Backup & Restore thật** ra/từ file JSON qua Android Storage Access Framework.

### 5. GitHub CI/CD & Automatic App Update
- Mục **App Update** trong Settings: kiểm tra phiên bản mới, hiển thị Release Notes, tải APK có tiến trình, xác minh SHA-256 + tên gói + chống downgrade + chữ ký số trước khi mở trình cài đặt Android qua `FileProvider`.
- Tích hợp GitHub Actions tự động chạy 38 unit test → build APK → sinh `update-manifest.json` → tạo GitHub Release.
