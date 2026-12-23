# MEO MUSIC — PROJECT AUDIT REPORT (GIAI ĐOẠN 1)

**Ngày kiểm tra:** 2026-12-23  
**Dự án:** Meo Music (`e:\app\Meo Music\music`)  
**Kiến trúc hiện tại:** Android Single-Module (`:app`), Kotlin `1.9.24`, AGP `8.4.1`, Jetpack Compose (`BOM 2024.05.00`), Material 3, Room `2.6.1`, Media3/ExoPlayer `1.3.1`, Coil `2.6.0`, DataStore `1.1.1`, Glance `1.1.0`.  
**Package / Signing hiện có (đã xác minh từ APK gốc bằng `aapt2` & `apksigner`):**
- `applicationId`: `com.meomusic.app` (Debug suffix: `.debug` → `com.meomusic.app.debug`)
- `versionCode`: `1`, `versionName`: `1.0.0-audiophile`
- Signing hiện tại: Android Debug keystore (không có release keystore trong dự án)
- Test hiện tại: **0 unit tests, 0 instrumentation tests**
- Git / GitHub: Chưa khởi tạo `.git` cục bộ, chưa có repository trên GitHub.

---

## Phân loại vấn đề phát hiện được

### CRITICAL (Ứng dụng mất dữ liệu, không phát nhạc chuẩn, hỏng chức năng lõi)

1. **C1 — Destructive Database Migration (`AppDatabase.kt`)**
   - `AppDatabase.kt` sử dụng `.fallbackToDestructiveMigration()`. Mọi thay đổi schema khi cập nhật phiên bản sẽ **xóa sạch Playlist, Yêu thích, Lịch sử nghe, Tag và EQ Presets** của người dùng.
2. **C2 — Thiếu tích hợp Lock Screen & Media Notification thật (`AudioPlaybackService.kt`, `MusicPlayerController.kt`)**
   - `MusicPlayerController.playSong()` chỉ gọi `controller.setMediaItem(MediaItem.fromUri(song.path))` mà **không gắn `MediaMetadata`** (tên bài hát, nghệ sĩ, album, artworkUri) và **không truyền toàn bộ hàng đợi** vào ExoPlayer.
   - Hậu quả: Màn hình khóa Android & Notification không có thông tin bài hát/ảnh bìa, nút Previous/Next trên Lock Screen và tai nghe Bluetooth không hoạt động khi app ở nền; đường dẫn raw file path có nguy cơ lỗi với Scoped Storage Android 10+ hoặc tên file chứa ký tự `#`/`?`.
   - `MusicPlayerController` không lắng nghe `onMediaItemTransition`, `onShuffleModeEnabledChanged`, `onRepeatModeChanged` từ `MediaController`, dẫn đến lệch trạng thái khi điều khiển từ Lock Screen / Notification / Bluetooth.
3. **C3 — Equalizer hoàn toàn không kết nối với Audio Session (`MusicPlayerController.kt`, `AudiophileEngine.kt`)**
   - `MusicPlayerController` gọi `audiophileEngine.attachToAudioSession(0)`, trong khi `AudiophileEngine.attachToAudioSession()` có điều kiện `if (audioSessionId <= 0) return`. Bộ cân bằng âm sắc 10-band hoàn toàn không tác động tới âm thanh thực tế.
   - Ngoài ra, `AudiophileEngine` gán 10 band UI tuyến tính theo index `0..numBands-1` khiến các band 5..9 bị bỏ qua trên `Equalizer` 5-band chuẩn Android.
4. **C4 — Lỗi quyền bộ nhớ lần mở đầu & Intent mở file nhạc (`MainActivity.kt`, `MeoMusicApp.kt`)**
   - `MeoMusicApp.onCreate()` quét nhạc trước khi người dùng cấp quyền (trả về 0 bài). Sau đó `MainActivity.permissionLauncher` có callback rỗng `{ _ -> }` nên sau khi cấp quyền thư viện vẫn trống.
   - `AndroidManifest.xml` khai báo `ACTION_VIEW` cho `audio/*` nhưng `MainActivity` chưa xử lý `intent.data`.
5. **C5 — Chuỗi lỗi nghiêm trọng ở tính năng Playlist (`LibraryScreen.kt`, `PlaylistDetailView.kt`, `AddToPlaylistDialog.kt`, `LocalMusicScanner.kt`, `MusicPlayerController.kt`)**
   - `AddToPlaylistDialog.kt`: Nút **"Tạo & Thêm"** chỉ gọi `createPlaylist()` mà **không thêm bài hát vào playlist mới tạo**.
   - `LibraryScreen.kt`: Dùng state cục bộ `remember { mutableStateOf<PlaylistEntity?>(null) }` (mất khi recomposition/xoay màn hình, không theo dõi reactive theo ID từ Room); các tab Playlist/Album/Artist thiếu `contentPadding` dưới nên item cuối bị MiniPlayer/BottomNav che khuất khó bấm mở.
   - `HomeScreen.kt`: Bấm thẻ "Playlist" trên Dashboard chuyển sang `NavTab.LIBRARY` tab 0 ("Bài hát") thay vì tab 2 ("Playlist").
   - `PlaylistDetailView.kt`: Nút thùng rác trên từng bài hát trong Playlist đang mở `DeleteSongDialog` (xóa bài hát khỏi toàn bộ thư viện/máy) thay vì xóa khỏi Playlist! Thiếu đổi tên Playlist, thêm bài trực tiếp trong Playlist, sắp xếp lại thứ tự bài, và xuất/nhập playlist.
   - `PlaylistDetailView.kt` đặt `detectHorizontalDragGestures` lên toàn màn hình gốc xung đột với cử chỉ vuốt của từng dòng bài hát và cử chỉ Android Back Gesture.
   - `MusicPlayerController.addSongsToPlaylist()` luôn ghi `orderIndex = idx` từ `0` và `PlaylistSongCrossRef` không kiểm soát trùng lặp `(playlistId, songId)`.
   - `LocalMusicScanner.ensureSmartPlaylists()` dùng `OnConflictStrategy.REPLACE` cho `id = 1L` ở mỗi lần quét, ghi đè metadata/số bài của playlist Yêu thích.
6. **C6 — Lock Screen & AOD mô phỏng giả trong ứng dụng (`MainActivity.kt`, `LockScreenPlayer.kt`, `AlwaysOnDisplayScreen.kt`)**
   - Ứng dụng hiện dùng màn hình khóa và AOD giả dạng overlay trong Compose thay vì tích hợp MediaSession Lock Screen / AOD native của Android. Cần gỡ bỏ màn hình khóa giả và chuyển sang tích hợp Android Media3 Lock Screen chuẩn.

### HIGH (Tính năng chính không hoạt động hoặc dữ liệu giả/mock)

7. **H1 — Thông số âm thanh & tính năng Audiophile giả lập (`CodecDetector.kt`, `AudiophileScreen.kt`, `MusicPlayerController.kt`, `LocalMusicScanner.kt`)**
   - `CodecDetector.kt` hardcode `"Bit-Perfect Direct Master (384kHz / 32-bit)"`, `"Cổng 3.5mm Hi-Res Gold Jack (Xperia 1 IV)"`, `"LDAC (990 kbps)"`, `"Sony WH-1000XM5"` ngay cả khi không thể xác minh hoặc không kết nối.
   - Các nút bật/tắt `DSEE Ultimate`, `DC Phase Linearizer`, `Bit-Perfect Direct Bypass`, `Bit-Perfect AudioTrack Direct` chỉ đổi biến state/UI mà không điều khiển phần cứng/audio thực tế.
   - `LocalMusicScanner` suy đoán `bitDepth = if (sampleRate >= 88200) 24 else 16` thay vì đọc thực tế từ header FLAC/WAV hoặc `MediaExtractor`.
8. **H2 — Dữ liệu giả ở Lyrics, Music Wrapped, Biểu đồ tuần, Cloud Sync, Backup/Restore**
   - `MusicPlayerController.getLyricsForSong()` trả về 8 dòng lời bài hát hardcode cho mọi bài hát.
   - `MusicPlayerController.getMusicWrappedData()` trả về số liệu giả (`48.6f` giờ, `215` lượt, `"Sony Classical Ensemble"`).
   - `HomeScreen.PersonalStatsSection` vẽ biểu đồ 7 ngày hardcode (`0.4f..1.0f`).
   - `CloudSyncManager.kt` giả lập đồng bộ Google Drive/OneDrive bằng `delay(1200)` và chuỗi kết quả giả (`24 playlists`).
   - `exportBackupJson()` xuất mảng rỗng `playlists = []`, `favorites = []`; nút Nhập JSON trong `SettingsScreen` chỉ hiện Toast.
9. **H3 — Không lưu cấu hình & không khôi phục hàng đợi (Queue Recovery)**
   - Theme, Shuffle, Repeat, ReplayGain, Gapless, Crossfade, Sleep Fade, EQ bands/preset, Excluded Folders và Hàng đợi đang phát không được lưu vào `DataStore`.
   - `loadInitialSongFromDb()` chỉ truy vấn `id = 1L` (không tồn tại trong MediaStore thật).
10. **H4 — Thiếu Smart Widget (Đồng hồ + Lịch Dương + Lịch Âm Việt Nam + Trình phát nhạc)**
    - `XperiaMusicWidget.kt` hiện chỉ hiển thị tiêu đề/nghệ sĩ tĩnh (mặc định hardcode `"Chiều tím"` trong XML), không có nút Previous, không cập nhật icon Play/Pause, không tải Album Artwork, không có đồng hồ, không có lịch dương, không có lịch âm Việt Nam, không tự cập nhật khi đổi bài, không có cài đặt Widget và không phục hồi sau khởi động lại máy.
11. **H5 — Thiếu hệ thống tự động cập nhật qua GitHub Releases & CI/CD**
    - Chưa có module kiểm tra bản cập nhật, xác minh SHA-256/package/versionCode/chữ ký, tải APK có tiến trình, mở trình cài đặt Android, và chưa có GitHub Actions workflow.
12. **H6 — Thiếu chức năng thư viện & phát nhạc nâng cao**
    - Thiếu Playback Speed, Real ReplayGain parsing & gain application, Real VU Meter / Audio Visualizer, Folder Selection / Excluded Folders, Genres, Smart Playlists (Recently Added, Recently Played, Most Played), Sort danh sách bài hát, Batch Add-to-Playlist / Favorite, và dọn dẹp file đã bị xóa khỏi máy khi quét lại.

### MEDIUM (Lỗi giao diện, thao tác, hiệu suất)

13. **M1 — Rò rỉ `ContentObserver` (`LocalMusicScanner.kt`, `HomeScreen.kt`, `LibraryScreen.kt`)**
    - `HomeScreen` và `LibraryScreen` mỗi lần khởi tạo đều tạo mới `LocalMusicScanner(context)` đăng ký thêm `ContentObserver` mới không bao giờ hủy đăng ký.
14. **M2 — Xung đột cử chỉ & nút Back**
    - `AudiophileScreen`, `SettingsScreen`, `PlaylistDetailView`, `AlbumDetailView`, `ArtistDetailView` dùng `detectHorizontalDragGestures` toàn màn hình gây cản trở cử chỉ vuốt cạnh Android Back Gesture và thao tác kéo ngang.
    - `FolderBrowserView` không có `BackHandler` khi đang ở trong thư mục con.
15. **M3 — Tràn giao diện & màu sắc hardcode**
    - `LibraryScreen` Tab 1 dùng `Row` không cuộn cho 6 chip `SmartFavoriteCategory` gây tràn/cắt chữ trên màn hình hẹp (như Xperia 21:9).
    - `NowPlayingScreen` cố định kích thước đĩa than `290.dp` dễ gây chật/tràn trên màn hình nhỏ.
    - `AudiophileScreen` và `FolderBrowserView` hardcode màu tím (`XperiaPurple`) và `Color.White` thay vì dùng `MaterialTheme.colorScheme` theo chủ đề Signature Black & Gold.
    - `AppDatabase` chưa có index trên `songs(album)`, `songs(artist)`, `songs(isFavorite)`, `playlist_songs(playlistId)` cho thư viện lớn (>20.000 bài).

### LOW (Tối ưu trải nghiệm & dọn dẹp code)

16. **L1 — Tài nguyên & mã không sử dụng**
    - `Glance` được khai báo nhưng chưa sử dụng (widget đang dùng `AppWidgetProvider` — phù hợp hơn với `<TextClock>` gốc tiết kiệm pin).
    - File mô phỏng `LockScreenPlayer.kt`, `AlwaysOnDisplayScreen.kt`, `CloudSyncManager.kt` cần thay thế bằng cơ chế thật.
    - Thiếu Dynamic Album Glow và Live VU Meter thật trên `NowPlayingScreen`.
