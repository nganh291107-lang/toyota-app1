# CarKitKatLauncher — ghi chú bàn giao

Lấy về ngày 19/12/2026.
Phiên Antigravity chạy từ 05/12 đến 18/12/2026 (khoảng 11.900 bước, 170 yêu cầu).

## Dự án là gì
Launcher kiểu CarPlay, gắn nhãn Toyota, cho đầu màn hình Android 4.4 trên Corolla Altis 2012.
- Gói: `com.car.kitkatlauncher`, minSdk 16, targetSdk 28, versionName 2.00 (versionCode 98).
- Nhạc/video YouTube (ExoPlayer 2.18.7 + `YouTubeResolver`), lịch sử, gợi ý, tải nhạc ra USB.
- Bản đồ offline (mapsforge 0.21 + BRouter `libs/brouter-1.7.10-ro.jar`), giao diện giống Navitel,
  giọng đọc tiếng Việt (`assets/voice_vi`), tự tính lại lộ trình khi đi lệch, ưu tiên cao tốc.
- Điều khiển từ điện thoại: `RemoteServer` + mã QR, kết nối qua điểm phát iPhone.
- App iPhone `ios-remote/CarPlayRemote` (SwiftUI), build IPA qua `.github/workflows/build-ipa.yml`.
- Bàn phím một bên, thanh dock tùy chỉnh, nhiều giao diện (Liquid Glass, Porcelain…), cài đặt kiểu iOS.

## Đang làm dở
Yêu cầu cuối (18/12): "điều chỉnh các nút và bàn phím to ra, màn Android hơi bé".
- Xong: phóng to bàn phím một bên (`OneSideKeyboardHelper`, test đi kèm).
- Chưa xong: phóng to nút ở dock / màn chính / nhạc / bản đồ (lần sửa `activity_main.xml`
  bị lỗi, dock vẫn 74dp), thanh điều hướng ảo và các nút trong cài đặt; chạy test và build APK.

## Bản 2.01 (19/12/2026) — sửa lỗi nhạc YouTube trên đầu xe
Đầu xe thật: chip AC8227, báo Android 4.4.4 nhưng SDK_INT = 17 (Android 4.2), RAM khoảng 835 MB.
- Khi không lấy được luồng nhạc, app từng mở m.youtube.com trong WebView "ẩn". WebView của Android 4.2
  vẫn vẽ trang đè lên giao diện và chặn thao tác chạm, mà cũng không phát được. Từ bản này, trên Android < 5.0,
  WebView bị gỡ hẳn khi khởi động. Lỗi mạng/TLS thì báo ngay; lỗi riêng một bài thì tự chuyển bài,
  tối đa 3 bài liên tiếp (`onTrackAudioUnavailable`, `AudioErrorText`).
- Lỗi TLS do giờ trên xe sai (ví dụ bị reset về 2016): chuỗi chứng chỉ được kiểm tra lại đầy đủ
  theo giờ chuẩn lấy từ header Date (HTTP thường) hoặc GPS (`TlsHelper`, `ClockSkewTrust`).
- Test mới: `ClockSkewTrustTest`, `AudioErrorTextTest`.

## 22/12/2026: link chia sẻ Google Maps dẫn sai chỗ
Lỗi: ghim "Rửa xe và Làm đẹp xe Mạnh Giáp" (Tích Lương, Thái Nguyên), dán link vào web điều khiển, xe lại dẫn về Đông Anh (50 km).
- Nguyên nhân: link chia sẻ từ iPhone chỉ có tên + mã địa điểm (`q=...&ftid=0x...:0x...`), không có tọa độ. Trang Google trả về
  có ảnh `staticmap?center=...` và `APP_INITIALIZATION_STATE`, cả hai là vị trí đoán theo IP nhà mạng (21.1320832, 105.8865152).
  `RouteResolver` từng lấy tâm đó làm điểm đến. **Không bao giờ dùng tâm bản đồ (`center`, `@lat,lon`, `!2d!3d`) làm điểm ghim.**
- Cách mới (`GoogleMapsLink.java`): lấy `ftid`/`cid`/`place_id` trong link, hỏi trang nhúng công khai `google.com/maps/embed?pb=...`
  (khoảng 2,5 KB) để có tên, địa chỉ, tọa độ của chính địa điểm. Không hỏi được thì dùng mã Plus trong địa chỉ, có vùng của `ftid`
  làm mốc. Vẫn không được thì báo lỗi rõ, không đoán.
- Nửa đầu `ftid` là ô S2, lệch 0-9 km với cửa hàng và tới 36 km với mã Plus trần: chỉ dùng để biết khu vực.
- Link chỉ đường `/maps/dir/A/B`: điểm đến là chặng cuối (trước đây có thể lấy nhầm điểm đi).
- Web điều khiển: nút "Chỉ đường lên xe" đi theo tọa độ của link (trước đây chỉ gửi tên đi tìm lại); mỗi kết quả có "Cách xe ... km".
- Test: `GoogleMapsShareLinkTest` dùng phản hồi thật của Google; `MapsLinkAndRemoteServerTest` đã bỏ chỗ coi tâm ảnh bản đồ là điểm ghim.

## Bản 2.10 (22/12/2026): lỗi "kết nối bảo mật tới YouTube" và khởi động chậm
**Chưa chạy trên đầu xe thật.** Đã biên dịch phần Java, chạy R8 với minSdk 16 và chạy test; chưa build bằng Gradle.
`app/build/outputs/CarKitKatLauncher-2.10.apk` được ghép ngoài Gradle: lấy APK release 2.09 làm nền, thay `classes.dex` (cùng bản R8 9.5.29,
cùng cấu hình), `activity_main.xml`, số phiên bản, và ký bằng `debug.keystore` như mọi khi. Hai layout trình phát mới nằm ở hai chỗ thư viện
ExoPlayer không dùng tới. Lần sau cứ build bằng Gradle như bình thường, không cần làm lại cách này.

### Lỗi YouTube
> **Đính chính (23/12/2026):** nguyên nhân ghi ở mục này là đoán sai với xe này. Lỗi thật là DNS của điện thoại trỏ YouTube sang máy chủ khác,
> xem "Bản 2.11". Các thay đổi bên dưới vẫn còn trong mã và vẫn có ích khi mạng yếu.

- Câu "Lỗi kết nối bảo mật tới YouTube" thường không phải lỗi bảo mật. App chỉ chờ 2,2-2,5 giây và không thử lại; Android 4.x đứt mạng giữa
  lúc bắt tay TLS lại báo là lỗi SSL; hết giờ chờ thì ngoại lệ không có nội dung nên bị bỏ qua, và lỗi hiện ra có thể là của một
  máy chủ dự phòng khác. Lúc mở app, trang chủ còn tải cùng lúc nhiều trang lớn (0,9-1,7 MB sau giải nén) nên bài vừa bấm phải chờ.
- Nay: chờ lâu hơn, thử tối đa 3 lần trong khoảng 20 giây và đổi giữa `www.youtube.com` và `youtubei.googleapis.com`
  (`YouTubeResolver.retryOnConnectionDrop`). Vẫn lỗi thì màn hình chính giữ nguyên bài và vị trí, tự nối lại tới khoảng 10 phút, có mạng
  lại là nối ngay (`ReconnectScheduler`, `keepTryingCurrentTrack`). Bấm nút phát = thử lại ngay.
- Bấm chuyển bài liên tục: chỉ yêu cầu mới nhất được chạy tiếp (`YouTubeResolver.latestRequest`), callback của yêu cầu cũ không được gọi.
- Đang phát mà mất sóng: đệm sẵn 45-90 giây, ExoPlayer tự tải lại 7 lần (`CarLoadErrorPolicy`).
- TLS chỉ dùng 1.3/1.2 (Google từ chối 1.0), DNS hỏng thì dùng lại địa chỉ cũ (`ResilientDns`).
- Mã trong câu báo lỗi = nguyên nhân + bước hỏng (`AudioErrorText.shortCode`):
  `cert` chứng chỉ/giờ xe, `dns` không tra được tên miền, `timeout` chờ quá lâu, `drop` đứt kết nối, `tls` lỗi TLS thật;
  `-yt` www.youtube.com, `-api` youtubei.googleapis.com, `-gv` googlevideo.com (tải nhạc). Ví dụ `timeout-gv`.
- Tìm kiếm và "bài liên quan" gọi API JSON (`/youtubei/v1/search`, `/next`) và đọc theo luồng (`YouTubeItemScanner`), trang HTML là dự phòng.
  Trang chủ và trang thịnh hành không còn trả video cho khách chưa đăng nhập nên đã bỏ.

### Khởi động và RAM
- Thứ tự mới: màn hình -> TLS và YouTube -> bản đồ -> (sau 3 giây) danh sách app, USB, ảnh bìa, gói tốc độ. Xem
  `completeDeferredBootStartup`, `startBackgroundStartup`, `onYouTubeReady`, `onNavigationReady`, `runIdleStartupTasks`.
- **Không dựng TLS / OkHttpClient trên luồng giao diện.** `TlsHelper.createOkHttpClient` trả về một client dùng chung.
- Bấm bài khi YouTube chưa sẵn sàng thì app nhớ lại và tự phát khi xong (`waitForYouTube`).
- Gói tốc độ (17,8 MB, 334.543 dòng) từng bị đọc lại mỗi lần mở app, sinh 263 MB rác. Nay chỉ đọc ở lần mở đầu tiên sau khi cài, rồi lưu
  `files/vn_speed_index.bin` (5,9 MB); các lần sau nạp tệp này. Tệp tự làm lại khi cài bản mới (dựa vào `lastUpdateTime`).
- Lấy tên địa điểm từ tệp bản đồ: một lần cho mỗi tệp. USB: chỉ quét lại khi cắm/rút hoặc sau 3 phút.
- ExoPlayer tạo khi phát bài đầu tiên; hai `PlayerView` là `ViewStub`, chỉ nạp khi mở video USB (`inflateVideoViews`).
- Ảnh bìa: tối đa 4 MB trong RAM, lưu trên máy ở `cache/yt_thumbs` (`ThumbDiskCache`).
- Đo trên máy tính (JVM), chưa đo trên xe: đọc gói tốc độ 331 ms -> 7 ms khi đã có tệp lưu.

## Bản 2.11 (23/12/2026): nhạc YouTube (mã cert-api), hết giật, tìm đường nhanh hơn
**Chưa chạy trên đầu xe thật.** Đã biên dịch, chạy R8 với minSdk 16 và chạy toàn bộ test trên máy tính. APK ghép ngoài Gradle như bản 2.10
(thêm tệp `assets/vn_speed_index.bin`). Lần sau cứ build bằng Gradle.

### Nhạc YouTube: mã `cert-api`
- Xe vào mạng qua điểm phát của iPhone nên dùng DNS của iPhone. Chủ xe xác nhận (23/12) iPhone đang cài LocketGold. Nhật ký Antigravity
  07/12 trên máy tính: `youtubei.googleapis.com` bị trả về một máy chủ đứng giữa có chứng chỉ do "LocketGold Custom Root CA" cấp; lỗi
  `cert-api` trên xe tối 22/12 cùng loại. Chưa bắt được tận tay trên xe. Sáng 23/12 máy tính lại gặp máy chủ thật, nên có lúc nó không chuyển
  hướng. App từ chối chứng chỉ đó là đúng. **Không bao giờ nới việc kiểm tra chứng chỉ, không nhận CA đó.**
- `TrustedDns` hỏi thẳng 8.8.8.8 và 1.1.1.1 để tìm máy chủ thật của YouTube/Google; gặp chứng chỉ giả thì bỏ địa chỉ đó và tra lại
  (`TlsHelper.ImpostorGuard`). Chỉ client của YouTube dùng lớp này.
- YouTube cấp mã khách (`visitorData`) ngẫu nhiên, khoảng một phần ba số mã chỉ tải được phút đầu rồi bị 403. `YouTubeResolver` thử 2 byte cuối của
  bài trước khi phát; mã nào tốt thì giữ lại, kể cả sau khi tắt máy (`VisitorMemory`).
- YouTube luôn chỉ phát tiếng: không video, không WebView.

### Hết giật
Bản 2.10 giật hơn bản cũ, một phần do chính bản 2.10. Nguyên nhân và cách sửa:
- Chỉ mục giới hạn tốc độ bị dựng lại sau khi cài trong lúc luồng giao diện chờ cùng một khóa. Nay dựng sẵn (xem "Bản 2.12").
- Bản đồ vẽ khoảng 30 lần/giây trên luồng giao diện, lúc xem trước lộ trình còn tính lại khoảng cách tới cả lộ trình ở mỗi khung hình. Nay số liệu
  lộ trình tính một lần (`RouteGeometry`). Cách vẽ của bản 2.11 đã được thay hẳn ở bản 2.12.
- Mỗi giây chữ đổi làm cả màn hình xếp lại: dùng `setTextIfChanged`, `setTickingText`, `styleChanged`.
- Một cú bấm trên bản đồ tô lại mọi nút tới 4-5 lần: `updateMapChromeButtons()` chỉ ghi nhận rồi tô một lần sau khi xử lý xong cú bấm.
- Dữ liệu Overpass (vài MB) đọc theo luồng, mỗi vùng 30 ngày một lần (`JsonObjectStream`, `SyncedRegions`). Tra tên đường dùng `RoadSheet`, `NearbyPlaces`.
- Luồng nền luôn tạo qua `CarThreads` để nhường giao diện. Mức `WHEN_IDLE` không được giữ khóa mà luồng khác cần.
- Một máy chủ chậm từng làm cả app coi như mất mạng 15 giây; nay `NetHealthChecker` thử nối ra ngoài trước khi kết luận.

### Tìm đường
- `RouteResolver.findRoutes` hỏi Valhalla và OSRM cùng lúc (`SearchRace`), có đường đầu tiên là hiện ngay. Đường tìm được sau chỉ thêm vào cuối danh sách, đường đã hiện
  không đổi chỗ. Sau 2,5 giây mạng chưa trả lời thì tính bằng dữ liệu trong máy; mất mạng thì tính ngay.
- BRouter chỉ dò một lượt (`pass2coefficient = -1`) và đưa từng đường ra ngay khi có.
- Tên đường máy chủ không ghi được tra sau, trong bản đồ trên máy; số bước không đổi.
- Gợi ý địa điểm: dữ liệu trong máy hiện trước, Photon bổ sung sau. Nominatim chỉ hỏi khi người lái bấm tìm (họ cấm gợi ý từng chữ).
- Mở ô tìm đường là mở sẵn kết nối tới các máy chủ (`prepareForSearch`); xe vừa có dấu hiệu đi chệch cũng vậy (`openRouteServersAsync`).

### Khi xe báo lỗi
Bảng "Chẩn đoán" (chạm dòng trạng thái nhạc đang báo lỗi, hoặc menu cài đặt nhạc) ghi các bước gọi YouTube, thời gian từng nguồn tìm đường và chỗ giao diện bị khựng
(`NetTrace`, `UiStallMonitor`). Bấm "Kiểm tra mạng" rồi chụp ảnh là đủ dữ kiện.

## Bản 2.12 (23/12/2026): nhẹ cho màn hình 1 GB RAM
Đã cài và chạy thử trong BlueStacks (Android 9) của chủ xe; **chưa chạy trên đầu xe thật (Android 4.2)**. APK ghép ngoài Gradle như bản 2.10.

### Bản đồ: vẽ nền một lần, mỗi khung hình chỉ kéo hình
Bản cũ vẽ lại ảnh nền và lộ trình bằng CPU ở mọi khung hình. Nay:
- Luồng "map-render" (`MapSceneRenderer`) vẽ một bức nền (`MapScene`) rộng hơn màn hình. `CarPlayRouteView.onDraw` chỉ kéo bức nền tới góc nhìn hiện tại bằng
  `drawBitmapMesh` rồi dán xe và các nhãn đã vẽ sẵn (`MapSprite`), chip đồ họa làm nên gần như không tốn CPU.
- `GroundPlanner` quyết định khi nào phải vẽ lại nền: sắp hở mép, phóng to nhỏ, có dữ liệu mới... `GroundPlannerTest` mô phỏng cả chuyến đi và đếm số lần vẽ;
  đổi lề hay ngưỡng thì xem test này.
- Mọi trạng thái của `CarPlayRouteView` chỉ do luồng giao diện đụng tới, không có khóa. Thứ gì luồng vẽ cần thì chụp vào `MapScene.Request`.
- `invalidate()` của bản đồ nghĩa là "nội dung đổi, vẽ lại nền". Chỉ muốn dán lại hình thì gọi `redraw()`. **Không** gọi `postInvalidateOnAnimation()`.
- Lưới thay vì ma trận phối cảnh vì HWUI của Android 4.2 bỏ qua phần phối cảnh khi loại hình ngoài màn hình.
- Lỡ đầu xe nào vẽ méo: "Chẩn đoán" -> "Bản đồ mượt: tắt" thì quay về cách vẽ lại mỗi khung hình.
- Đổi mạng không còn xóa các ô bản đồ trong RAM (mỗi lần xóa là nạp hoặc vẽ lại vài chục ô).

### RAM
- Giới hạn tốc độ cả nước ánh xạ thẳng từ gói cài (`BundledVnSpeedIndex.open`), không chép vào vùng nhớ Java. `assets/vn_speed_index.bin` phải để **không nén**
  (`noCompress += "bin"`). Gói dạng chữ dời sang `app/speed-data/`, không đóng vào APK nữa. Sửa gói chữ thì chạy `BundledSpeedCacheTest`: test báo lỗi và để
  tệp mới trong `app/build`, chép đè lên tệp trong assets.
- Số ô bản đồ giữ trong RAM tự theo cỡ màn hình, khoảng hai màn hình (`MapTiles.keepEnoughFor`). Kiểu vẽ offline ngày/đêm chỉ dựng khi phải tự vẽ ô.

### Khởi động và khựng
- Danh sách bài hát gắn ở khung hình thứ hai để dock, bản đồ hiện ra trước.
- `NsdManager` (cho iPhone dò thấy xe) bắt luồng gọi nó chờ: chỉ gọi trên luồng nền.
- Giọng đọc có luồng riêng "voice-play" (`VoiceNavigator`): mở `MediaPlayer` trên luồng giao diện làm màn hình khựng mỗi lần bắt đầu đọc.
- Mẫu đọc liên kết bản đồ (`RouteResolver.LinkPatterns`) chỉ dựng khi có liên kết.

### Nhạc
- YouTube tạm từ chối (HTTP 403/429, hỏi có phải bot, chỉ cho nghe phút đầu) thì tự làm lại chính bài đó tối đa 5 lần, không bỏ qua cả danh sách
  (`AudioErrorText.isYouTubeRefusing`). Trình phát hỏng giữa chừng thì dựng lại rồi phát tiếp (`rebuildPlayerAndContinue`).
- Câu báo lỗi luôn kèm mã: `limit`, `login`, `http403`, `stall`, hoặc mã của trình phát như `decoder-init`. Các lần không phát được lưu ở `files/failures.txt`
  và hiện trong "Chẩn đoán", tắt máy vẫn còn.

### Đo máy
Cài đặt -> iPhone & Hệ thống -> "Chẩn đoán & đo tốc độ máy" -> "Đo máy 10 giây": CPU từng luồng, số hình bản đồ, vì sao phải vẽ nền, RAM (`PerfProbe`). Lần mở app kế
tiếp sau khi đo sẽ kèm bảng luồng giao diện bận gì lúc khởi động (`StartupSampler`). Chụp ảnh bảng này là đủ để biết chậm ở đâu.

Số đo trong BlueStacks (4 nhân máy tính, nhanh hơn đầu xe nhiều lần nên chỉ dùng để so trước/sau), vừa phát nhạc vừa "Chạy thử" tuyến Bắc Thanh Miện:

| | 2.11 | 2.12 |
|---|---|---|
| CPU cả app (100% = 1 nhân) | 40% | 18-19%, đường thẳng 15% |
| Luồng vẽ bản đồ | 24% | 3%, đường thẳng 0% |
| Bản đồ | 18 hình/giây, 13,9 ms/hình | 34 hình/giây, 0,1 ms/hình |
| Vẽ lại nền | mọi khung hình | 1,8 lần/giây ở đoạn quanh co, 0,1 lần/giây ở đoạn thẳng |
| RAM (PSS) | 132 MB | 90-107 MB |
| Vùng nhớ Java | 28-30 MB | 9-13 MB |

Bản 2.11 lúc đo được cho vẽ giống đầu xe. Máy Android 5 trở lên vẽ 30 hình/giây, đầu xe 22 hình/giây (`FramePacer`).

### Sửa thêm
- Đóng lưới ứng dụng mà khung nhạc trống trơn (lỗi có từ bản 2.10 hoặc trước đó): `showAppGridPage` nay gọi `updateAudioStageUi()`.

## Bản 2.13 (23/12/2026): chỉ dùng bàn phím của app
Yêu cầu: bấm tìm kiếm ở bản đồ hay bất cứ đâu cũng không hiện bàn phím của màn hình xe (hay lỗi), chỉ hiện bàn phím của app.
- Nguyên nhân nó vẫn nhảy ra: app chặn bằng `setShowSoftInputOnFocus`, hàm chỉ có từ Android 5, còn xe là Android 4.2. Bảng tìm đường và năm hộp
  thoại khác thì dùng hẳn bàn phím hệ thống.
- `SystemKeyboardGuard.block(Window)` đặt `FLAG_ALT_FOCUSABLE_IM`: hệ thống không coi cửa sổ là nơi cần bàn phím, có hiệu lực trên mọi đời Android.
  Gọi cho cửa sổ chính, bảng cài đặt và mọi `TypingDialog`. Cửa sổ chính lấy lại tiêu điểm thì `putAwayLeftover` cất bàn phím app khác để lại.
- `TypingDialog`: hộp thoại có ô nhập + bàn phím của app ở một bên. **Thêm ô nhập mới thì phải đưa qua `TypingDialog.addInput`**, nếu không sẽ
  không gõ được; `OneSideKeyboardHelperTest.noScreenOpensTheSystemKeyboard` đọc mã nguồn để nhắc.
- Bảng tìm đường mở ra là gõ được ngay. Đang gõ thì ẩn hàng nút dưới cùng (phím "Đường" = "Tìm nhiều tuyến gợi ý"); đóng bàn phím thì hiện lại.
- Đã bỏ nút "⌨ Xe" và lựa chọn "Hệ thống". Ô mật khẩu, khóa API, tên có trang ký hiệu đủ mọi ký tự ASCII. Bàn phím chưa gõ được dấu tiếng Việt.
- Bàn phím dựng một lần rồi dùng lại; trước đây mỗi lần chạm ô tìm kiếm dựng lại hai lần hơn 80 phím.
- Tìm địa điểm: gõ "ho guom" rồi bấm tìm đường từng dẫn xe sang quán Ho Guom ở München (10.745 km), vì nơi trùng tên hoàn toàn được cộng 200 điểm
  còn ở xa chỉ bị trừ 25 (lỗi có từ 2.09 hoặc trước đó). Nay bỏ hẳn nơi cách xe trên 2.500 km, hỏi Photon trong khung quanh Việt Nam (`bbox`), và tên
  trong ngoặc cũng tính là tên: "Hồ Hoàn Kiếm (Hồ Gươm)".
- `ImpostorServerTest`: chạy hai máy chủ HTTPS thật trong máy, một cái giả làm YouTube bằng chứng chỉ tự cấp; app tới đúng máy chủ thật và không
  gửi yêu cầu nào cho máy chủ giả.

## Bản 2.14 (23/12/2026): nhạc YouTube bền hơn
Yêu cầu: rà lại toàn bộ mã YouTube để không phải sửa đi sửa lại, thử mọi trường hợp, cấu hình sẵn cho xe.

### Lỗi thật tìm được
- **Mọi bài nhạc thiếu nhi đều báo "không có video".** App chỉ hỏi YouTube bằng một vai là app Vision Pro (`VISIONOS`), mà YouTube không cho vai này
  mở video dành cho trẻ em. Đo 30 bài: VISIONOS 25 bài, 5 bài hỏng đều là nhạc thiếu nhi; ANDROID và IOS đủ 30.
- **Buổi phát trực tiếp chỉ nghe được vài giây** rồi nhảy bài: app lấy luồng tiếng riêng, mà luồng đó chỉ là đoạn 5 giây mới nhất.
- Vai dự phòng ANDROID bản cũ đã chết: link chỉ tải được khoảng 1 MB đầu. Thêm tham số `params: "2AMB"` thì tải được trọn bài.

### Cách lấy nhạc (`StreamFinder`)
- Năm cách độc lập, xem `WayMemory.Way`: ANDROID, IOS, VISIONOS tải thẳng; ANDROID và IOS nhận từng đoạn (SABR, `SabrAudio`). Cách nào vừa chạy được thì
  dùng luôn cho bài sau và nhớ qua lần tắt máy; cách bị từ chối thì nghỉ 1 phút, càng bị liên tiếp càng nghỉ lâu, tối đa một tiếng.
  Đang phải dùng cách kém hơn ANDROID thì bài thứ hai sau khi mở app, rồi mỗi tiếng một lần, thử lại từ cách tốt nhất.
- `PlayerAnswer` phân biệt lỗi của bài (xóa, riêng tư, giới hạn tuổi...) với việc YouTube từ chối ứng dụng. Chỉ kết luận bài hỏng khi hai ứng dụng cùng nói vậy.
- `StreamProbe` đọc thử hai byte cuối trước khi phát. Máy chủ nhạc đầu không nối được thì đổi sang máy chủ thứ hai ghi sẵn trong link (`mn`, `fvip`).
- YouTube từ chối phiên bản cũ hơn khoảng hai năm (đo được: bản 19 bị chê, bản 20.03 còn được). Khi bị chê, `NewestAppVersion` hỏi App Store của Apple số bản mới nhất.
- SABR: mỗi yêu cầu POST trả một đoạn khoảng 10 giây, máy chủ ghi vị trí của đoạn trong tệp gốc nên ghép lại thành đúng tệp m4a. Đã đối chiếu với câu trả lời
  thật của YouTube (`SabrAudioTest.REAL_ANSWER`).
- Nếu có ngày YouTube bắt mọi ứng dụng phải có mã xác thực (PO token) thì không cách nào ở trên chạy được nữa, vì Android 4.2 không chạy nổi đoạn mã sinh mã đó.

### Tự cứu lúc đang phát
- `PlaybackGuard` xem vị trí bài mỗi giây, cả khi app nằm nền: chờ dữ liệu 15 giây thì nối lại, có dữ liệu mà bài không chạy 8 giây thì dựng lại trình phát.
- Luồng bị từ chối, hết hạn hoặc bị cắt cụt giữa bài: đổi cách lấy nhạc rồi phát tiếp đúng chỗ (`switchStreamAndContinue`), tối đa 6 lần liên tiếp.
- Mất mạng hẳn thì chờ tới hai tiếng, có mạng là phát tiếp. Có Wi-Fi mà không ra được Internet (điện thoại mất sóng) thì cứ 15 giây thử một lần trong
  nửa tiếng (`ReconnectScheduler`). Số lần bị từ chối đếm riêng với số lần mất sóng (`Trouble`), để qua đoạn đèo dài không bị coi là hết kiên nhẫn.
- Giữ sẵn 2-3 phút nhạc (trước là 45-90 giây), khoảng 3 MB. Bài kế tiếp được chọn và lấy link từ đầu bài hiện tại (`plannedNextVideoId`).
- Đang chờ bài mới mà bài cũ hết thì không nhảy sang bài khác nữa (`isLoadingAnotherTrack`).
- Tìm danh sách bài tách hẳn khỏi việc phát (`searchSeq`, `searchReconnect` riêng). Trước đây bấm tìm lúc bài vừa chọn còn đang tải, hoặc lúc bài đang
  chờ mạng, thì bài đó bị bỏ và nhạc im luôn.
- Tạm dừng lúc bài đang tải thì giữ im, bấm phát mới chạy (`stopWaitingForNetwork`). Bấm phát hay chạm lại cùng một bài lúc đang tải thì không xin lại từ đầu.
- `isMusicWanted()`: đang chờ mạng để phát tiếp thì vẫn giữ `BackgroundAudioService`, nếu không máy ít RAM có thể dọn mất app lúc nằm nền.
- Mọi câu YouTube từ chối đều phải có chữ "YouTube từ chối": `AudioErrorText.isYouTubeRefusing` dựa vào đó để chờ và thử lại đúng bài thay vì nhảy bài.
- Tải nhạc về USB: đứt mạng thì chờ rồi tải tiếp phần còn lại, bỏ cuộc sau khoảng một phút rưỡi không tải thêm được gì; USB đầy hay bị rút thì báo ngay.
- Tìm kiếm chỉ xin đúng các phần cần hiện: phản hồi từ 390 KB còn 19 KB.

### Khi xe báo lỗi
"Chẩn đoán" -> "Kiểm tra mạng" nay thử cả năm cách lấy nhạc và ghi cách nào nghe được trọn bài.

### Kiểm thử
- `FakeYouTube` đóng vai YouTube với 20 kiểu trục trặc; `StreamFinderTest`, `SabrAudioTest`, `PlaybackGuardTest`, `YouTubeSearchTest` chạy trên máy tính.
- Bản tự thử trong BlueStacks (không giao cho người dùng): app tự phát YouTube thật, tự ngắt mạng, làm hỏng link, cắt luồng, rồi đo số giây im tiếng.

## Bản 2.15 (23/12/2026): nút dừng, tự cập nhật, app đọc mã máy

- Nút dừng khi bài đang tải: đang xin bài (`isAskingYouTube`) thì nút hiện dấu dừng và bấm vào là thôi tải, dù bài cũ đang kêu hay im.
- Tự cập nhật (`AppUpdater`): đọc release mới nhất của kho GitHub công khai, chỉ cài tệp đúng gói, số bản cao hơn, cùng chữ ký; bỏ qua tệp có chữ THU. Mời cài khi xe dừng; máy đã root sẵn thì tự `pm install -r`. App không tự root.
  - **Chưa bật**: `AppUpdater.REPO` còn trống (R8 bỏ luôn phần tải). Điền `"tên-tài-khoản/tên-kho"`, đóng gói lại.
  - Ra bản mới: tăng versionCode/versionName, ký bằng đúng `debug.keystore`, tạo release, đính `CarKitKatLauncher-x.y.apk`.
  - Đã thử trên BlueStacks: hỏi GitHub (kho chưa tồn tại, trả 404 đúng như mong đợi). Chưa thử tải và cài thật vì chưa có kho.
- App "Mã máy xe" (gói `com.car.mamayxe`, mã nguồn thư mục `mamayxe/`): chỉ đọc thông tin máy, cài đặt, tệp cấu hình và dãy số trong app hệ thống. Đóng gói bằng `mamayxe/build.py`, không cần tài nguyên.

## Lưu ý
- Trên máy, mã nguồn đang nằm sai chỗ: `app\src\src\main` thay vì `app\src\main`
  (bị giải nén lồng một cấp vào khoảng 13h08 ngày 18/12). Gradle sẽ không thấy mã nguồn.
  Bản này đã được sắp lại đúng `app/src/main`, `app/src/test`.
- Git chỉ có một commit (v1.85, 14/12); mọi thay đổi sau đó chưa commit.
- Đã bỏ khỏi bản này: `build/`, `.gradle/`, `.idea/`, `.git/`, `__pycache__/`, `src.rar`, `src_fixed.zip`.
