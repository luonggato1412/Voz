# Kế hoạch phát triển & Hướng dẫn triển khai App VOZ cho Google Antigravity

Tài liệu này vừa là **đặc tả kỹ thuật (SPEC)** vừa là **bộ hướng dẫn thực thi (Agent Playbook)** đặt tại thư mục gốc của repo (`PLAN.md`) để triển khai từng bước.

---

## 1. Tổng quan sản phẩm

- **Mục tiêu:** Xây dựng ứng dụng **Android Native** (`com.vozreader`) đọc và tương tác với diễn đàn **voz.vn** (nền tảng XenForo 2).
- **Tiêu chí cốt lõi:** Nhẹ, không quảng cáo/SDK tracking, cuộn mượt, hỗ trợ Dark Mode/AMOLED, hỗ trợ xác minh Cloudflare Turnstile qua WebView nội bộ và đồng bộ phiên liền mạch, tách biệt hoàn toàn tầng parse HTML để dễ bảo trì khi diễn đàn đổi giao diện.
- **Đối tượng sử dụng ban đầu:** Cá nhân hóa trên điện thoại Android (Android 10+ / API 29+, targetSdk 35).

---

## 2. Quy tắc bắt buộc cho Antigravity (Agent Guidelines)

Khi thực hiện các tác vụ trong dự án này, Antigravity phải tuân thủ nghiêm ngặt các quy tắc sau:

1. **Tech Stack cố định:**
   - **Ngôn ngữ & UI:** Kotlin 2.x, KSP, Jetpack Compose (Material 3), Navigation Compose.
   - **DI & Bất đồng bộ:** Hilt (KSP), Kotlin Coroutines & StateFlow.
   - **Mạng & DNS:** OkHttp 4, `okhttp-dnsoverhttps` (`DynamicDns` chuyển tức thì qua DataStore giữa Cloudflare `1.1.1.1`, Google `8.8.8.8`, và System DNS), `PersistentCookieJar` mã hóa bằng Android Keystore và đồng bộ 2 chiều với `android.webkit.CookieManager`.
   - **Parse dữ liệu:** Jsoup (HTML) + `kotlinx.serialization` (JSON XenForo & Imgur).
   - **Ảnh & GIF:** Coil 3 (`coil-compose`, `coil-gif`, `coil-network-okhttp`) **dùng chung `OkHttpClient`** của app để chia sẻ DoH, Cookie và User-Agent.
   - **Lưu trữ cục bộ:** Room Database (KSP) + Jetpack DataStore (Preferences) + Android Keystore (AES-256-GCM) cho dữ liệu phiên nhạy cảm (không dùng `EncryptedSharedPreferences` đã deprecated).
   - **Không thêm:** AdMob, Facebook Audience Network, Firebase Analytics/Crashlytics hoặc bất kỳ SDK quảng cáo/theo dõi nào.
2. **Kiến trúc bắt buộc (Clean Architecture + MVVM):**
   - Toàn bộ CSS selector của XenForo chỉ được phép nằm trong package `data.parser` (tuyệt đối không để logic parse HTML lọt vào ViewModel hoặc Composable).
   - Mọi request mạng phải dùng chung một `User-Agent` di động nhất quán lấy từ `WebSettings.getDefaultUserAgent(context)` cho cả `OkHttpClient` và `WebView`.
3. **Kỷ luật kiểm thử & build:**
   - Mỗi tầng hạ tầng mạng và mỗi hàm parse mới phải có Unit Test (Parser dùng HTML mẫu trong `app/src/test/resources/fixtures/`).
   - Sau mỗi Phase, phải chạy thành công `./gradlew testDebugUnitTest` và `./gradlew assembleDebug` trước khi báo hoàn thành.
4. **Cơ chế làm việc theo từng Phase:**
   - Không viết gộp nhiều Phase cùng lúc. Chỉ triển khai đúng phạm vi của Phase được yêu cầu, giải thích ngắn gọn các file đã tạo/sửa và lỗi (nếu có).

---

## 3. Cấu trúc thư mục dự án

Dự án Gradle đặt trực tiếp tại thư mục gốc của repo (`rootProject.name = "VozReader"`):

```text
Voz/
├── PLAN.md
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/
│   └── libs.versions.toml
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── assets/
│   │   │   │   └── emoticons/          # 5 bộ icon (fallback URL voz.vn nếu chưa có assets offline)
│   │   │   └── java/com/vozreader/
│   │   │       ├── VozApp.kt
│   │   │       ├── MainActivity.kt
│   │   │       ├── di/                 # NetworkModule, DatabaseModule, ParserModule
│   │   │       ├── data/
│   │   │       │   ├── network/        # VozClient, PersistentCookieJar, CookieSyncManager, DohConfig, DynamicDns, UserAgentProvider, UserAgentInterceptor, CloudflareInterceptor, CloudflareChallengeCoordinator
│   │   │       │   ├── parser/         # VozHtmlParser, ForumListParser, ThreadListParser, ThreadDetailParser, BbCodeParser
│   │   │       │   ├── model/          # XenForoResponse, ImgurAlbumResponse
│   │   │       │   ├── local/          # CryptoManager, NetworkPreferencesRepository, VozDatabase, DAO & Entities (Account, Bookmark, History, Ignore)
│   │   │       │   └── repository/     # ForumRepository, AuthRepository, UserRepository
│   │   │       ├── domain/
│   │   │       │   ├── model/          # Forum, ThreadItem, Post, User, Alert, Conversation
│   │   │       │   └── error/          # VozException (IOException: Cloudflare, Captcha, TwoStep, SessionExpired, RateLimit, Forum, Parse, Network)
│   │   │       └── ui/
│   │   │           ├── theme/          # Light, Dark, AMOLED Black theme
│   │   │           ├── navigation/     # AppNavHost, DeepLinkHandler (voz.vn)
│   │   │           ├── components/     # PostCard, QuoteBox, SpoilerBox, EmoticonPicker, CloudflareWebViewDialog
│   │   │           └── screen/
│   │   │               ├── home/       # Danh sách chuyên mục & Bài mới
│   │   │               ├── forum/      # Danh sách thớt theo box (ForumThreads)
│   │   │               ├── thread/     # Chi tiết thớt (ThreadDetail), phân trang, lọc OP, trả lời nhanh
│   │   │               ├── auth/       # Đăng nhập, 2FA, WebView auth
│   │   │               ├── search/     # Tìm kiếm cơ bản & nâng cao
│   │   │               ├── inbox/      # Thông báo (Alerts) & Hộp thư (Conversations)
│   │   │               ├── gallery/    # Xem ảnh toàn màn hình (zoom/save)
│   │   │               └── settings/   # Giao diện, cỡ chữ, DoH, danh sách chặn
│   │   └── test/
│   │       ├── java/com/vozreader/
│   │       │   ├── network/            # Unit tests tầng mạng & Cloudflare
│   │       │   └── parser/             # Unit tests parser
│   │       └── resources/fixtures/     # File .html mẫu để test parser offline
```

---

## 4. Đặc tả kỹ thuật XenForo 2 & voz.vn

### 4.1. Domain & Bộ tham số chuẩn

- **Base URL:** `https://voz.vn` (không dùng domain cũ `forums.voz.vn`).
- **Tham số tương tác XenForo 2:** Khi gửi các request POST hoặc lấy dữ liệu động (trả lời bài, multi-quote, thả reaction, xem thông báo), gửi kèm:
  - `_xfToken`: Lấy từ thẻ `<input name="_xfToken">` hoặc thuộc tính `data-csrf` trên trang HTML hiện tại.
  - `_xfResponseType=json`
  - `_xfWithData=1`
  - `_xfRequestUri`: Đường dẫn tương đối của trang hiện tại (ví dụ: `/t/123456/`).
  - Header bắt buộc: `X-Requested-With: XMLHttpRequest`.
- **Redirect & `finalUrl`:** `VozClient` phải giữ lại `finalUrl` sau khi follow redirect (ví dụ `/t/{id}/unread` hoặc `/p/{postId}` → `/t/{slug}.{id}/page-{n}#post-{id}`) để tầng parser/UI xác định chính xác trang và vị trí bài viết.
- **Cấu trúc JSON trả về (`XenForoBaseResponse`):** Chứa `status` (`ok` / `error`), `errors` (mảng thông báo lỗi), `html` (`content`, `title`) và `visitor` (chứa `alerts_unread`, `conversations_unread` để cập nhật badge tức thì).

### 4.2. Bảng Endpoints cốt lõi

| Nhóm chức năng | Method | Endpoint | Ghi chú |
| :--- | :--- | :--- | :--- |
| Danh sách chuyên mục | GET | `/` | Parse danh sách box & sub-forum |
| Danh sách thớt trong box | GET | `/f/{id}/page-{page}` | Hỗ trợ sticky & normal threads |
| Tạo thớt mới | POST | `/f/{id}/post-thread` | Kèm `_xfToken`, `title`, `message_html` |
| Chi tiết thớt | GET | `/t/{id}/page-{page}` | Hoặc `/t/{id}/unread` để nhảy tới bài chưa đọc |
| Trả lời thớt | POST | `/t/{id}/add-reply` | Kèm `_xfToken`, `message_html`, `_xfResponseType=json` |
| Multi-quote | POST | `/t/{id}/multi-quote` | Lấy nội dung BBCode của nhiều bài đã chọn |
| Theo dõi thớt | POST | `/t/{id}/watch` | Bật/tắt nhận thông báo thớt |
| Tương tác bài viết | POST | `/p/{id}/react`, `/p/{id}/edit`, `/p/{id}/delete`, `/p/{id}/report` | Trả về JSON trạng thái |
| Đăng nhập & 2FA | POST | `/login/login`, `/login/two-step` | Nên ưu tiên hỗ trợ fallback qua WebView |
| Thông báo & Hộp thư | GET/POST | `/account/alerts`, `/conversations/page-{page}`, `/conversations/{id}/add-reply` | Cập nhật badge chưa đọc |
| Bài mới & Tìm kiếm | GET/POST | `/whats-new/posts/`, `/search/search`, `/search/member?content=post` | Lọc theo bài viết hoặc thớt |
| Thành viên & Chặn | GET/POST | `/u/{id}`, `/u/{id}/ignore` | Xem hồ sơ hoặc ẩn bài người dùng |
| Bung album Imgur | GET | `https://api.imgur.com/post/v1/albums/{albumId}?include=media` | Hỗ trợ cấu hình `Client-ID` hoặc fallback parse HTML |

### 4.3. CSS Selectors tham chiếu (Jsoup)

| Dữ liệu cần lấy | CSS Selector |
| :--- | :--- |
| Tên chuyên mục | `.node--forum .node-title a`, `.node-title a` |
| Mỗi dòng thớt | `.structItem` |
| Tiêu đề thớt | `.structItem-title` |
| Trạng thái thớt | `.structItem-status--sticky`, `--locked`, `--starred`, `--watched` |
| Meta & Bài mới nhất | `.structItem-cell--meta`, `.structItem-cell--latest`, `.structItem-pageJump` |
| Phân trang | `.pageNav-main`, `.pageNav-page--current` |
| Nội dung bài viết | `.message-body .bbWrapper` |
| Chữ ký thành viên | `.message-signature .bbWrapper` |
| Trạng thái đăng nhập & Badge | `.p-navgroup--member`, `.p-navgroup-link--user > span:last-child`, `.p-navgroup-link[data-badge]` |

### 4.4. Cơ chế xử lý Cloudflare & Đồng bộ Cookie

1. `CloudflareInterceptor` trong OkHttp **chỉ kiểm tra khi response có HTTP `403` hoặc `503`** (không bao giờ gọi `peekBody` trên response `200` hay tải ảnh từ Coil):
   - Ưu tiên kiểm tra header `cf-mitigated: challenge` trước; nếu khớp lập tức ném `CloudflareChallengeException(url, code)`.
   - Nếu chưa khớp header trên, mới gọi `response.peekBody(64 * 1024L)` kiểm tra dấu hiệu Cloudflare (`cf-turnstile`, `Just a moment...`, `_cf_chl_opt`, `challenges.cloudflare.com`) kết hợp header Cloudflare (`Server: cloudflare` / `cf-ray`) → ném `CloudflareChallengeException` (kế thừa `IOException`).
2. `VozClient` bắt `CloudflareChallengeException` và gọi `CloudflareChallengeCoordinator` (dùng `Mutex` đảm bảo single-flight — nhiều request lỗi đồng thời chỉ mở **1 dialog duy nhất**).
3. Lớp UI lắng nghe `CloudflareChallengeCoordinator` và mở `CloudflareWebViewDialog` tải đúng `url` với **cùng `User-Agent`** (`WebSettings.getDefaultUserAgent(context)`):
   - Lưu lại giá trị `cf_clearance` cũ (và xóa `cf_clearance` hết hạn trước khi load) để tránh nhận nhầm cookie cũ.
   - Chỉ khi `cf_clearance` mới tồn tại, **khác giá trị cũ** và tiêu đề trang khác `"Just a moment..."` thì mới gọi `CookieSyncManager.syncFromWebView()` (có gọi `CookieManager.flush()`), đóng dialog và `VozClient` retry **tối đa 1 lần**.

### 4.5. Cơ sở dữ liệu Room, Bảo mật & Tài nguyên Offline

- **Bảo mật Cookie:** Lưu cookie trong DataStore và mã hóa bằng `CryptoManager` (Android Keystore AES-256-GCM). Bắt các lỗi giải mã (`AEADBadTagException` / `GeneralSecurityException`) để tự xóa cookie hỏng và fallback sạch, đồng thời tắt backup / exclude file cookie DataStore trong manifest & backup rules.
- **Room Entities:**
  - `AccountEntity`: Lưu metadata tài khoản đang đăng nhập (tên, userId, avatarUrl).
  - `BookmarkEntity`: Lưu `threadId`, `title`, `lastPage`, `lastPostId`, `updatedAt`.
  - `HistoryEntity`: Lịch sử thớt đã xem (tự động dọn cũ hơn 30 ngày).
  - `IgnoreEntity`: Danh sách `userId` hoặc từ khóa bị ẩn ở tầng client.
- **Emoticon Offline:** Khi có thư mục `assets/emoticons/` (5 gói *Official*, *Islam*, *Namek*, *ShadesOfVozer*, *Bow*) và `emoticon_map.json`, ưu tiên load từ `file:///android_asset/emoticons/...`; nếu chưa có assets offline thì fallback load trực tiếp từ URL của `voz.vn`.

---

## 5. Lộ trình triển khai 6 Phase

### Phase 1: Khởi tạo dự án & Hạ tầng Mạng
- [x] Tạo dự án Android tại root repo (Kotlin 2.x, KSP, Compose, Hilt, Gradle Version Catalog `libs.versions.toml`).
- [x] Cấu hình `OkHttpClient` với `UserAgentProvider` thống nhất, `DynamicDns` (`okhttp-dnsoverhttps` bật/tắt tức thì qua DataStore), `PersistentCookieJar` (mã hóa bằng `CryptoManager` Keystore AES-GCM, tắt backup cookie), và Coil `ImageLoader` dùng chung `OkHttpClient`.
- [x] Xây dựng `CloudflareInterceptor`, `CookieSyncManager`, `CloudflareChallengeCoordinator`, `VozClient` và `CloudflareWebViewDialog`.
- [x] Định nghĩa hệ thống ngoại lệ `VozException : IOException` (`CloudflareChallengeException`, `CaptchaError`, `TwoStepAuthenticationError`, `SessionExpiredException`, `RateLimitException`, `ForumError`, `ParseError`, `NetworkError`).
- [x] Viết Unit Tests cho tầng mạng và vượt qua `./gradlew testDebugUnitTest assembleDebug`.

### Phase 2: Tầng Parser Jsoup & Unit Tests
- [x] Xây dựng `VozHtmlParser` tách nhỏ theo từng module: `ForumListParser`, `ThreadListParser`, `ThreadDetailParser`, `BbCodeParser` (xử lý Quote lồng nhau, Spoiler, Code block, Video/YouTube, Ảnh, Link Imgur).
- [x] Parse `csrfToken` (`_xfToken`) và thông tin `Visitor` (tên, avatar, badge thông báo/inbox) từ mọi trang tải về.
- [x] Viết Unit Test kiểm chứng parser với các file HTML mẫu trong `src/test/resources/fixtures/`.

### Phase 3: Giao diện MVP Chỉ đọc
- [x] Thiết lập Material 3 Theme (Light, Dark, AMOLED Black) và điều chỉnh cỡ chữ động.
- [x] Màn hình **Home / Forums**: Danh sách chuyên mục, tab *Bài mới* (`/whats-new/posts/`).
- [x] Màn hình **ForumThreads**: Danh sách thớt có phân trang (Paging 3 hoặc load-more mượt), phân biệt thớt ghim/khóa.
- [x] Màn hình **ThreadDetail**: Hiển thị bài viết đầy đủ BBCode, thanh chuyển trang nhanh (chọn số trang / đầu / cuối), xem ảnh toàn màn hình (`GalleryScreen` hỗ trợ zoom & lưu ảnh).

### Phase 4: Đăng nhập, 2FA & Tương tác
- [x] Luồng đăng nhập qua form native hoặc WebView nội bộ (hỗ trợ 2FA `/login/two-step`), đồng bộ phiên đăng nhập.
- [x] Trả lời bài viết (`/t/{id}/add-reply`) hỗ trợ quote đơn, multi-quote và chèn Emoticon từ `EmoticonPicker`.
- [x] Thả reaction (`/p/{id}/react`), tạo thớt mới (`/f/{id}/post-thread`), sửa/xóa bài của mình.
- [x] Màn hình **Alerts** (thông báo) và **Conversations** (đọc & trả lời inbox).

### Phase 5: Tính năng chuyên biệt cho người dùng VOZ
- [x] Chế độ **Chỉ xem bài chủ thớt (OP filter)** trong `ThreadDetail`.
- [x] **Bookmark & Lịch sử đọc** lưu trong Room DB (nhớ chính xác trang đang đọc dở).
- [x] **Tìm kiếm** cơ bản và nâng cao (lọc theo thành viên/chuyên mục).
- [x] **Ignore List** (ẩn bài theo user hoặc từ khóa) và **Deep Link** bắt link `https://voz.vn/t/...` mở thẳng vào app.
- [x] Tự động bung album Imgur qua Imgur API (có fallback) khi gặp link album trong bài.

### Phase 6: Tối ưu hiệu năng & Đóng gói
- [x] Tối ưu bộ nhớ Coil cho thớt nhiều ảnh/GIF (memory cache limit, pause GIF khi cuộn nhanh).
- [x] Bật R8/ProGuard với bộ rule giữ nguyên model `kotlinx.serialization` & Jsoup.
- [x] Build APK release ký nội bộ để cài và kiểm thử thực tế trên thiết bị Android.

---

## 6. Bộ Prompt mẫu để điều khiển Google Antigravity

### Prompt 1 — Khởi tạo & Tầng Mạng / Cloudflare
> Đọc kỹ file `PLAN.md` ở thư mục gốc. Hãy thực hiện **Phase 1**: khởi tạo dự án Android Kotlin (`com.vozreader`, Jetpack Compose, Material 3, Hilt, KSP, `libs.versions.toml`), cấu hình `OkHttpClient` với `DynamicDns` (DoH qua DataStore) và `PersistentCookieJar` (mã hóa Keystore + đồng bộ 2 chiều với `CookieManager`), xây dựng `CloudflareInterceptor`, `CloudflareChallengeCoordinator`, `VozClient`, `CloudflareWebViewDialog` và các lớp `VozException`. Viết Unit Test cho tầng mạng, chạy `./gradlew testDebugUnitTest assembleDebug` để đảm bảo build & test thành công rồi báo cáo danh sách file đã tạo.

### Prompt 2 — Tầng Parser Jsoup & Unit Test
> Dựa theo mục 4 và **Phase 2** trong `PLAN.md`, hãy xây dựng bộ parser Jsoup (`ForumListParser`, `ThreadListParser`, `ThreadDetailParser`, `BbCodeParser`) và trích xuất `_xfToken` / `Visitor`. Tạo các file HTML mẫu giả lập cấu trúc XenForo 2 trong `src/test/resources/fixtures/` và viết Unit Test đầy đủ cho từng parser. Chạy `./gradlew testDebugUnitTest` cho đến khi toàn bộ test đều pass.

### Prompt 3 — Giao diện MVP Chỉ đọc
> Thực hiện **Phase 3** trong `PLAN.md`: xây dựng Theme (Light, Dark, AMOLED Black) và các màn hình Compose gồm `HomeScreen` (Chuyên mục + Bài mới), `ForumScreen` (Danh sách thớt có phân trang), `ThreadScreen` (render bài viết, quote lồng nhau, spoiler, ảnh, thanh nhảy trang nhanh) và `GalleryScreen` (zoom/lưu ảnh). Kết nối với `ForumRepository` và kiểm tra build bằng `./gradlew testDebugUnitTest assembleDebug`.

### Prompt 4 — Đăng nhập & Tương tác XenForo
> Thực hiện **Phase 4** trong `PLAN.md`: xây dựng luồng đăng nhập qua WebView (hỗ trợ 2FA và đồng bộ cookie sang OkHttp), tính năng trả lời thớt (`/t/{id}/add-reply`) kèm multi-quote và `EmoticonPicker` load từ `assets/emoticons/` (fallback URL `voz.vn`), thả reaction (`/p/{id}/react`), xem thông báo (`/account/alerts`) và hộp thư (`/conversations/`). Kiểm tra lại build và unit test sau khi hoàn tất.

### Prompt 5 — Tính năng chuyên biệt VOZ & Tối ưu
> Thực hiện **Phase 5 và Phase 6** trong `PLAN.md`: bổ sung Room Database cho Bookmark, History và Ignore List; thêm bộ lọc chỉ xem bài chủ thớt (OP), màn hình Tìm kiếm, xử lý Deep Link `voz.vn`, bung album Imgur và tối ưu cache ảnh/GIF cho Coil. Cấu hình ProGuard/R8 cho bản release và chạy kiểm tra cuối cùng với `./gradlew testDebugUnitTest assembleDebug`.
