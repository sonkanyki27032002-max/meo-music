# MEO MUSIC — REMAINING ISSUES & ON-DEVICE VERIFICATION CHECKLIST

**Phiên bản:** `2.1.0` (`versionCode = 2`)  
**Ngày lập:** 2026-12-23

---

## 1. Hạng mục cần xác nhận trên điện thoại thật

Vì môi trường build hiện tại không có điện thoại Android hoặc Android Emulator kết nối qua `adb`, các kịch bản sau **chưa thể kiểm thử thực thi UI/phần cứng** và cần xác nhận trên máy thật (ưu tiên Sony Xperia 1 IV, Xiaomi 14 Ultra, Samsung Galaxy Ultra):

1. **Cài đặt nâng cấp đè APK (Data Protection Verification):**
   - Cài `MeoMusic-v2.1.0-debug.apk` trực tiếp lên bản cũ (`versionCode = 1`, `com.meomusic.app.debug`).
   - Xác nhận hệ điều hành cho phép cập nhật tại chỗ và toàn bộ Playlist, Yêu thích, Lịch sử cũ vẫn nguyên vẹn nhờ `MIGRATION_3_4`.
2. **Real Android Lock Screen & AOD:**
   - Phát nhạc → bấm nút nguồn khóa máy → bật sáng màn hình khóa → kiểm tra hiển thị Tên bài hát, Nghệ sĩ, Ảnh bìa và bấm Play/Pause, Previous/Next trực tiếp trên màn hình khóa.
   - Kiểm tra hiển thị Media Controls trên AOD của từng hãng (Xperia / Xiaomi / Samsung).
   - Kiểm tra rút tai nghe có dây / ngắt Bluetooth (nhạc tự dừng) và nhận cuộc gọi (Audio Focus tự tạm dừng rồi tiếp tục).
3. **Meo Music Smart Widget:**
   - Ghim Widget lên màn hình chính, thay đổi kích thước qua 3 mức Small / Medium / Large.
   - Kiểm tra `<TextClock>`, ngày dương, ngày âm (`23/12/2026` → `15/11 Bính Ngọ`), độ trong suốt theo hình nền.
   - Bấm Previous / Play-Pause / Next trực tiếp từ Widget khi ứng dụng đã đóng.
   - Khởi động lại điện thoại và xác nhận Widget vẫn hiển thị chính xác.
4. **Playlist & Gesture Navigation thực tế:**
   - Tạo Playlist mới → bấm mở → thêm bài → di chuyển lên/xuống → gỡ bài khỏi playlist → đổi tên → phát nhạc → đóng hẳn app mở lại xác nhận dữ liệu & Queue Recovery còn nguyên.
   - Vuốt cạnh màn hình (Android Predictive Back Gesture) qua tất cả màn hình & Bottom Sheets.
5. **Audio Engine & Equalizer thực tế:**
   - Nghe thử sự khác biệt khi kéo 10-Band EQ, Bass Boost, bật Pure Audio Mode, đổi Playback Speed, và kiểm tra Live VU Meter / Spectrum Visualizer khi phát FLAC / MP3 / WAV / AAC / OGG.
   - Kết nối tai nghe Bluetooth / USB DAC và kiểm tra `CodecDetector` tự cập nhật tên thiết bị ngõ ra.

---

## 2. Giới hạn kỹ thuật & Ghi chú vận hành

1. **Signing Key (Release vs Debug):**
   - Dự án hiện chưa có release keystore riêng (các APK cũ cũng ký bằng Android Debug keystore). Do đó bản build hiện tại là **Debug APK** (`com.meomusic.app.debug`) để tương thích nâng cấp với bản đã cài.
   - Khi muốn phát hành bản Production độc lập (Release), người dùng cần tự tạo keystore riêng, lưu bảo mật vào GitHub Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) — không commit vào mã nguồn.
2. **Auto-Update với Private GitHub Repository:**
   - Repository GitHub được tạo ở chế độ **Private** theo yêu cầu bảo mật. APK **không nhúng** GitHub Personal Access Token.
   - Do đó, nút "Kiểm tra bản cập nhật" trong app khi gọi trực tiếp API GitHub công khai trên Private repo sẽ nhận mã `404` và hiển thị trạng thái `PrivateRepoAuthRequired` một cách an toàn, cho phép người dùng mở trang GitHub Releases trên trình duyệt (nơi đã đăng nhập GitHub) hoặc cấu hình một URL `update-manifest.json` HTTPS riêng có xác thực/phân phối riêng nếu cần tự động tải hoàn toàn trong app.
3. **Các cảnh báo biên dịch nhỏ (Non-blocking):**
   - Một số icon Material 3 (`Icons.Filled.PlaylistAdd`, `QueueMusic`, `ArrowBack`) có cảnh báo deprecation nhẹ sang `Icons.AutoMirrored.*`; không ảnh hưởng hoạt động hay tương thích API 26–34 và có thể chuẩn hóa dần ở bản cập nhật sau.
   - Phụ thuộc `androidx.glance` hiện còn khai báo trong `app/build.gradle.kts` dù Smart Widget sử dụng `AppWidgetProvider` + `<TextClock>` gốc (tiết kiệm pin tối đa); có thể gỡ bỏ để giảm dung lượng APK khoảng ~1–2 MB ở bản tiếp theo.
