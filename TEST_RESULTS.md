# MEO MUSIC — TEST RESULTS REPORT

**Ngày chạy kiểm thử:** 2026-12-23  
**Phiên bản kiểm thử:** `2.1.0` (`versionCode = 2`, `com.meomusic.app.debug`)  
**Môi trường:** Windows, JDK 17 (`17.0.10+7`), Android SDK 34, Gradle 8.6, Robolectric SDK 33  
**Thiết bị vật lý / Emulator ADB:** Không có thiết bị kết nối (`adb devices` trống)

---

## 1. Kết quả kiểm thử tự động (Gradle `:app:testDebugUnitTest`)

**Tổng kết: 38 / 38 PASS — 0 FAIL — 0 ERROR — 0 SKIPPED**

| Bộ kiểm thử | Số test | PASS | FAIL | Thời gian | Phạm vi xác minh |
|---|---:|---:|---:|---:|---|
| `VietnameseLunarCalendarTest` | 10 | 10 | 0 | 0.003s | Tết 2023/2024/2025/2026, tháng 2 nhuận 2023, tháng 6 nhuận 2025, 23/12/2026 → 15/11 Bính Ngọ, Can Chi, định dạng Dương/Âm lịch |
| `VietnameseMetadataCleanerTest` | 5 | 5 | 0 | 0.015s | Tiếng Việt UTF-8, fallback tên file, khôi phục mojibake CP1252/GBK |
| `AudioMetadataAndLyricsTest` | 5 | 5 | 0 | 0.031s | Parse nhị phân FLAC (`STREAMINFO` + `VORBIS_COMMENT`), WAV `fmt`, ReplayGain & clamp chống clipping, LRC timestamps/offset/plain/sidecar |
| `AudiophileEngineTest` | 3 | 3 | 0 | 0.004s | Nội suy 10-band EQ sang phần cứng 5-band, logic `qualityBadgeText` & `isHiRes` trung thực |
| `AppUpdateManagerTest` | 7 | 7 | 0 | 0.016s | Parse manifest JSON, lọc bỏ Draft/Prerelease, kiểm tra versionCode + chống downgrade + `minimumSupportedVersion`, xác minh SHA-256 hợp lệ/lỗi, lọc URL HTTPS-only, so sánh SemVer |
| `AppDatabaseAndPlaylistTest` | 2 | 2 | 0 | 2.448s | **Migration thật SQLite v3 → Room v4 (`MIGRATION_3_4`) bảo toàn 100% dữ liệu cũ** + kiểm thử toàn bộ Playlist CRUD (tạo, mở reactive `observePlaylistById`, chống trùng, reorder, đổi tên, gỡ bài không xóa song, xóa playlist, `insertPlaylistIgnore`) |
| `BackupManagerTest` | 2 | 2 | 0 | 0.399s | Vòng lặp Export → Wipe → Import JSON (Playlist, Favorites, History, EQ Presets, DataStore Settings) + vòng lặp Export/Import M3U |
| `SmartWidgetLayoutAndPrefsTest` | 4 | 4 | 0 | 0.169s | Chọn layout Small/Medium/Large theo kích thước, lưu/đọc `WidgetPreferences`, cập nhật/xóa `WidgetPlaybackSnapshot`, dựng `RemoteViews` cả 3 kích thước |

---

## 2. Đối chiếu danh sách 20 bài kiểm thử (Giai đoạn 6), Lock Screen (Giai đoạn 12), Auto-Update (Giai đoạn 10.F) & Widget (Giai đoạn 14)

> **Nguyên tắc trung thực:** Không đánh dấu `PASS` đối với các bài kiểm thử tương tác phần cứng/OS cần điện thoại thật hoặc emulator đang chạy.

| Bài kiểm thử | Trạng thái | Ghi chú bằng chứng |
|---|---|---|
| Build Clean + Compile + Assemble Debug APK | **PASS** | `./gradlew clean testDebugUnitTest assembleDebug` thành công (`app-debug.apk`, 22.75 MB, SHA-256 xác minh, chữ ký khớp APK v1.0/v2.0) |
| **TEST 5** (Logic tạo, mở, thêm/xóa/sắp xếp Playlist trong Room) | **PASS (Automated)** | Xác minh bằng `AppDatabaseAndPlaylistTest` (cần xác nhận thêm thao tác chạm thực tế trên điện thoại) |
| **TEST 10** (Logic ánh xạ 10-band EQ) | **PASS (Automated)** | Xác minh bằng `AudiophileEngineTest`; cần nghe thử trực tiếp trên loa/tai nghe điện thoại thật |
| **TEST 13** (Backup & Restore JSON / M3U) | **PASS (Automated)** | Xác minh vòng lặp toàn phần bằng `BackupManagerTest` |
| **TEST 14** (Room Migration v3 → v4 + APK package/signing/versionCode) | **PASS (Automated)** | `MIGRATION_3_4` PASS; `aapt2` & `apksigner` xác nhận cùng `com.meomusic.app.debug`, cùng debug cert, `versionCode 1 → 2` (cần cài đè thực tế trên máy thật) |
| **Update Tests (F.1–F.6)**: Không có bản mới, Có bản mới, Draft/Prerelease, Lỗi checksum SHA-256, Chống downgrade, URL HTTPS | **PASS (Automated)** | Xác minh qua `AppUpdateManagerTest` |
| **Widget Tests (14.2–14.6)**: Chọn layout Small/Medium/Large, Lịch Dương, Lịch Âm VN, Tháng nhuận âm lịch, Widget Settings | **PASS (Automated)** | Xác minh qua `VietnameseLunarCalendarTest` & `SmartWidgetLayoutAndPrefsTest` |
| **TEST 1, 2, 3, 4** (Mở app phát nhạc thật, chuyển bài liên tục, tắt màn hình phát nền, điều khiển Notification) | **NOT TESTED (No Device/Emulator)** | Cần điện thoại Android thật hoặc emulator có file nhạc |
| **TEST 6, 7, 8, 9, 11, 12, 15, 16, 17, 18, 19, 20** (Đóng/mở lại app, vuốt Back gesture, Bottom Sheets, Mini↔Full Player, quét thư viện lớn, đổi theme, leak/ANR, đa kích thước màn hình, mất mạng, Bluetooth, lifecycle) | **NOT TESTED (No Device/Emulator)** | Đã rà soát mã nguồn & sửa nguyên nhân gốc; cần xác nhận thực tế trên điện thoại |
| **Lock Screen Tests (12.4: 1–12)** (Khóa màn hình thật, AOD, Bluetooth, rút tai nghe, cuộc gọi) | **NOT TESTED (No Device/Emulator)** | Cần xác nhận trên điện thoại thật (Xperia / Xiaomi / Samsung) |
| **Widget On-Device Tests (14.1, 14.7–14.15)** (Ghim Widget lên Home Screen, Play/Pause/Next từ Widget, sau Reboot, pin thực tế) | **NOT TESTED (No Device/Emulator)** | Cần xác nhận trên điện thoại thật |
| **Update On-Device Tests (F.7–F.10)** (Cài đặt APK thật qua Android Package Installer & kiểm tra dữ liệu sau cài) | **NOT TESTED (No Device/Emulator)** | Cần xác nhận trên điện thoại thật |
