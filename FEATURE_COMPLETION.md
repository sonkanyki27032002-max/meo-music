# MEO MUSIC — FEATURE COMPLETION REPORT

**Phiên bản:** `2.1.0` (`versionCode = 2`)

---

## A. MUSIC PLAYER

| Chức năng | Trạng thái | Chi tiết triển khai |
|---|---|---|
| Play / Pause / Previous / Next / Seek | **HOÀN THIỆN** | Kết nối trực tiếp Media3 `MediaController` ↔ `AudioPlaybackService` (`ExoPlayer`) |
| Shuffle / Smart Shuffle | **HOÀN THIỆN** | Đồng bộ `shuffleModeEnabled` với ExoPlayer; Smart Shuffle tránh lặp nghệ sĩ/album liên tiếp |
| Repeat Off / Repeat All / Repeat One | **HOÀN THIỆN** | Đồng bộ `repeatMode` hai chiều với ExoPlayer và lưu vào DataStore |
| Playback Speed | **HOÀN THIỆN** | `0.5x`, `0.75x`, `1.0x`, `1.25x`, `1.5x`, `2.0x` qua `PlaybackParameters`, lưu DataStore |
| Gapless Playback | **HOÀN THIỆN** | Truyền nguyên hàng đợi vào ExoPlayer (`setMediaItems`) cho phát liền mạch tự nhiên |
| Crossfade | **HOÀN THIỆN (Envelope)** | Hỗ trợ mượt âm lượng chuyển bài `0s–10s` (tự động tắt khi bật Pure Audio Mode) |
| Background Playback & Foreground Service | **HOÀN THIỆN** | Media3 `MediaSessionService` với `foregroundServiceType="mediaPlayback"` & `WAKE_MODE_LOCAL` |
| Audio Focus & Headphone Unplug (Becoming Noisy) | **HOÀN THIỆN** | `ExoPlayer` tự quản lý `AudioAttributes` (`handleAudioFocus = true`) & `setHandleAudioBecomingNoisy(true)` |
| Notification Controls & Real Lock Screen Controls | **HOÀN THIỆN** | `DefaultMediaNotificationProvider` + `MediaSession` đơn nhất với đầy đủ `MediaMetadata` & ảnh bìa |
| Bluetooth & Headset Controls | **HOÀN THIỆN** | Xử lý chuẩn qua Media3 `MediaSession` (AVRCP metadata + media button events) |
| Queue Management & Queue Recovery | **HOÀN THIỆN** | Thêm tiếp theo, thêm cuối, xóa, đổi thứ tự lên/xuống, xóa toàn bộ, lưu thành Playlist, khôi phục sau khởi động lại app |
| Sleep Timer + Sleep Fade | **HOÀN THIỆN** | 15p / 30p / 60p / 90p / Hết bài hiện tại + giảm âm lượng êm ái trước khi dừng |
| Mở file nhạc ngoài (`ACTION_VIEW`) | **HOÀN THIỆN** | `MainActivity` đọc `intent.data` và phát trực tiếp qua `playExternalUri()` |

## B. MUSIC LIBRARY & C. PLAYLIST

| Chức năng | Trạng thái | Chi tiết triển khai |
|---|---|---|
| Automatic Scan & Manual Scan | **HOÀN THIỆN** | `LocalMusicScanner` singleton với `ContentObserver` (debounce) + `Mutex`, tự quét ngay sau khi cấp quyền |
| Folder Browser & Excluded Folders | **HOÀN THIỆN** | Duyệt cây thư mục, phát cả thư mục, ẩn/bỏ ẩn thư mục trong FolderBrowser & Settings |
| Songs, Albums, Artists, Album Artists, Genres | **HOÀN THIỆN** | 7 tab trong `LibraryScreen` (Bài hát, Yêu thích, Playlist, Album, Nghệ sĩ, Thể loại, Thư mục) |
| Favorites & Smart Favorites | **HOÀN THIỆN** | 5 phân loại Smart Favorite (❤️/💛/🔥/🌙/💙), vuốt/bấm yêu thích, sắp xếp theo Mới thêm / Nghe nhiều / A-Z |
| Smart Playlists | **HOÀN THIỆN** | Mới thêm (Recently Added), Nghe nhiều nhất (Most Played), Nghe gần đây (Recently Played), Nhạc đêm khuya |
| Search & Sort | **HOÀN THIỆN** | Tìm kiếm toàn thư viện + sắp xếp 6 kiểu (`SongSortOrder`) |
| Multi-Select & Batch Actions | **HOÀN THIỆN** | Chọn nhiều bài → Thêm vào Playlist, Đánh dấu Yêu thích, Xóa hàng loạt |
| Metadata, Tag Editor, Mojibake Cleaner & Artwork | **HOÀN THIỆN** | Đọc thông số thật FLAC/WAV/DSF/ID3, sửa Tag, tự sửa lỗi font/tiếng Trung |
| Real Lyrics (`.lrc` & nhúng) | **HOÀN THIỆN** | `LyricsLoader` đọc file `.lrc` cùng thư mục, đọc tag nhúng, cho phép dán/sửa `.lrc` và lưu vào Room |
| Playlist: Create / Open / Rename / Add / Remove / Reorder / Duplicate / Delete / Import & Export M3U | **HOÀN THIỆN** | Mở playlist ổn định theo ID reactive (`observePlaylistById`), gỡ bài chỉ khỏi playlist (không xóa file), đổi thứ tự, xuất/nhập M3U |

## D. AUDIOPHILE & E. PREMIUM EXPERIENCE

| Chức năng | Trạng thái | Chi tiết triển khai |
|---|---|---|
| Real 10-Band Equalizer & Presets | **HOÀN THIỆN** | `DynamicsProcessing` 10-band (API 28+) / `Equalizer` nội suy tần số (API 26–27) gắn thật vào `exoPlayer.audioSessionId`, 9 preset + tùy chỉnh |
| Hardware Bass Boost & Pure Audio Mode | **HOÀN THIỆN** | `BassBoost` AudioEffect (0–1000) & chế độ Pure Audio tắt toàn bộ EQ/BassBoost/ReplayGain |
| Real ReplayGain | **HOÀN THIỆN** | Đọc tag `REPLAYGAIN_TRACK_GAIN` / `REPLAYGAIN_ALBUM_GAIN` và áp dụng hệ số khuếch đại chống clipping |
| Real Audio Info & Output Device Info | **HOÀN THIỆN** | `CodecDetector` + `AudioDeviceCallback` + `ExoPlayer.onTracksChanged` — **không giả lập thông số** |
| Real Hi-Res Detection | **HOÀN THIỆN** | Chỉ gắn nhãn Hi-Res khi `bitDepth >= 24 && sampleRate >= 44.1kHz`, `sampleRate >= 88.2kHz` hoặc `DSD` |
| Real Live VU Meter & 16-Band Audio Visualizer | **HOÀN THIỆN** | `PcmAudioProcessor` xử lý mẫu PCM trực tiếp từ ExoPlayer (RMS Stereo + Radix-2 FFT 128 điểm, không cần quyền micro) |
| Dynamic Album Glow, Vinyl Animation, 4 Signature Themes, Cat Mascot | **HOÀN THIỆN** | `Palette` tạo ánh sáng nền theo ảnh bìa, đĩa than xoay 60fps, 4 chủ đề (Signature Black & Gold, Purple Dream, Sonic Minimal, Retro Player), Mascot Mèo Sunny |
| Native Lock Screen & System AOD Compatibility | **HOÀN THIỆN** | Tích hợp Media3 native; AOD phụ thuộc hỗ trợ của nhà sản xuất/Android (không giữ sáng màn hình giả lập) |
| **MEO MUSIC SMART WIDGET** | **HOÀN THIỆN** | Widget đa kích thước (Small/Medium/Large): `<TextClock>` 12h/24h không hao pin + Dương lịch VN + Âm lịch VN chuẩn UTC+7 (tháng nhuận, Can Chi) + Trình phát nhạc MediaSession + Cài đặt tùy biến đầy đủ + `BOOT_COMPLETED` |

## F. DATA MANAGEMENT, GITHUB CI/CD & AUTO-UPDATE

| Chức năng | Trạng thái | Chi tiết triển khai |
|---|---|---|
| Local Room Database + Non-Destructive Migration | **HOÀN THIỆN** | Room v4 với `MIGRATION_3_4` + 6 index hiệu năng, đã kiểm thử giữ nguyên dữ liệu |
| DataStore Settings & Queue Persistence | **HOÀN THIỆN** | `UserPreferencesRepository` lưu bền vững toàn bộ cấu hình & hàng đợi |
| Real Backup & Restore (JSON + M3U) | **HOÀN THIỆN** | Xuất/nhập file JSON thật qua Storage Access Framework + Clipboard, khôi phục Playlist, Yêu thích, Lịch sử, EQ, Cài đặt |
| GitHub Actions CI/CD & Release Automation | **HOÀN THIỆN** | `.github/workflows/android-ci-release.yml` chạy unit test → build APK → sinh SHA-256 & `update-manifest.json` → tạo GitHub Release khi push tag `v*` |
| Automatic App Update (`AppUpdateManager`) | **HOÀN THIỆN** | Kiểm tra GitHub Releases / custom HTTPS manifest, bỏ qua Draft/Prerelease, tải APK có tiến trình, xác minh SHA-256 + packageName + chống downgrade + chữ ký số, mở trình cài đặt Android qua `FileProvider` |

### Các hạng mục phụ thuộc phần cứng / quyền truy cập (không giả lập)
- **Bit-Perfect USB DAC Bypass / LDAC 990kbps forced control / Sony DSEE Ultimate**: Android SDK công khai không cung cấp API chuẩn để buộc codec Bluetooth LDAC hoặc bỏ qua hoàn toàn AudioFlinger trên mọi thiết bị Android mà không có driver USB riêng; do đó ứng dụng **không tuyên bố giả** và chỉ hiển thị thông số thật từ hệ thống.
- **Tự động tải trực tiếp từ Private GitHub Repo trong APK**: Theo quy tắc bảo mật, không nhúng GitHub PAT/token vào APK. Khi repo ở chế độ Private, `AppUpdateManager` phát hiện HTTP 401/403/404 và thông báo rõ ràng kèm nút mở trang GitHub Releases hoặc nhập URL `update-manifest.json` HTTPS nội bộ.
