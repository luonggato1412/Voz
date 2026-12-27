# Kế hoạch phát triển & Hướng dẫn triển khai App VOZ cho Google Antigravity

Tài liệu này vừa là **đặc tả kỹ thuật (SPEC)** vừa là **bộ hướng dẫn thực thi (Agent Playbook)** để bạn đặt vào thư mục gốc của dự án (ví dụ: `PLAN.md`) và giao cho **Google Antigravity** triển khai từng bước.

---

## 1. Tổng quan sản phẩm

- **Mục tiêu:** Xây dựng ứng dụng **Android Native** đọc và tương tác với diễn đàn **voz.vn** (nền tảng XenForo 2).
- **Tiêu chí cốt lõi:** Nhẹ, không quảng cáo/SDK tracking, cuộn mượt, hỗ trợ Dark Mode/AMOLED, tự động vượt Cloudflare Turnstile qua WebView nội bộ, và tách biệt hoàn toàn tầng parse HTML để dễ bảo trì khi diễn đàn đổi giao diện.
- **Đối tượng sử dụng ban đầu:** Cá nhân hóa trên điện thoại Android (Android 10+ / API 29+, targetSdk 35).

---

## 2. Quy tắc bắt buộc cho Antigravity (Agent Guidelines)

Khi thực hiện các tác vụ trong dự án này, Antigravity phải tuân thủ nghiêm ngặt các quy tắc sau:

1. **Tech Stack cố định:**
   - **Ngôn ngữ & UI:** Kotlin, Jetpack Compose (Material 3), Navigation Compose.
   - **DI & Bất đồng bộ:** Hilt, Kotlin Coroutines & StateFlow.
   - **Mạng & DNS:** OkHttp 4, `okhttp-dnsoverhttps` (DoH mặc định qua Cloudflare `1.1.1.1` / Google `8.8.8.8`), Persistent CookieJar đồng bộ với `android.webkit.CookieManager`.
   - **Parse dữ liệu:** Jsoup (HTML) + Kotlinx Serialization / Gson (JSON XenForo & Imgur).
   - **Ảnh & GIF:** Coil 3 (`coil-compose`, `coil-gif`, `coil-network-okhttp`).
   - **Lưu trữ cục bộ:** Room Database + Jetpack DataStore (Preferences).
   - **Không thêm:** AdMob, Facebook Audience Network, Firebase Analytics/Crashlytics hoặc bất kỳ SDK quảng cáo/theo dõi nào.
2. **Kiến trúc bắt buộc (Clean Architecture + MVVM):**
   - Toàn bộ CSS selector của XenForo chỉ được phép nằm trong package `data.parser` (tuyệt đối không để logic parse HTML lọt vào ViewModel hoặc Composable).
   - Mọi request mạng phải dùng chung một `User-Agent` di động nhất quán giữa `OkHttpClient` và `WebView`.
3. **Kỷ luật kiểm thử & build:**
   - Mỗi hàm parse mới phải có Unit Test chạy trên file HTML mẫu đặt trong `app/src/test/resources/fixtures/`.
   - Sau mỗi Phase, phải chạy thành công `./gradlew testDebugUnitTest` và `./gradlew assembleDebug` trước khi báo hoàn thành.
4. **Cơ chế làm việc theo từng Phase:**
   - Không viết gộp nhiều Phase cùng lúc. Chỉ triển khai đúng phạm vi của Phase được yêu cầu, giải thích ngắn gọn các file đã tạo/sửa và lỗi (nếu có).

---

## 3. Cấu trúc thư mục dự án

```text
VozReader/
├── PLAN.md
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── assets/
│   │   │   │   └── emoticons/          # 5 bộ icon: Official, Islam, Namek, ShadesOfVozer, Bow
│   │   │   └── java/com/vozreader/
│   │   │       ├── VozApp.kt
│   │   │       ├── MainActivity.kt
│   │   │       ├── di/                 # NetworkModule, DatabaseModule, ParserModule
│   │   │       ├── data/
│   │   │       │   ├── network/        # VozClient, CookieSyncJar, DohConfig, CloudflareInterceptor
│   │   │       │   ├── parser/         # VozHtmlParser, ForumParser, ThreadParser, BbCodeParser
│   │   │       │   ├── model/          # XenForoResponse, ImgurAlbumResponse
│   │   │       │   ├── local/          # VozDatabase, DAO & Entities (Account, Bookmark, History, Ignore)
│   │   │       │   └── repository/     # ForumRepository, AuthRepository, UserRepository
│   │   │       ├── domain/
│   │   │       │   ├── model/          # Forum, ThreadItem, Post, User, Alert, Conversation
│   │   │       │   └── error/          # VozException (Cloudflare, Captcha, TwoStep, Forum, Parse)
│   │   │       └── ui/
│   │   │           ├── theme/          # Light, Dark, AMOLED Black theme
│   │   │           ├── navigation/     # AppNavHost, DeepLinkHandler (voz.vn)
│   │   │           ├── components/     # PostCard, QuoteBox, SpoilerBox, EmoticonPicker, CloudflareWebViewDialog
│   │   │           └── screen/
│   │   │               ├── home/       # Danh sách chuyên mục & Bài mới
│   │   │               ├── forum/      # Danh sách thớt theo box
│   │   │               ├── thread/     # Chi tiết thớt, phân trang, lọc OP, trả lời nhanh
│   │   │               ├── auth/       # Đăng nhập, 2FA, WebView auth
│   │   │               ├── search/     # Tìm kiếm cơ bản & nâng cao
│   │   │               ├── inbox/      # Thông báo (Alerts) & Hộp thư (Conversations)
│   │   │               ├── gallery/    # Xem ảnh toàn màn hình (zoom/save)
│   │   │               └── settings/   # Giao diện, cỡ chữ, DoH, danh sách chặn
│   │   └── test/
│   │       ├── java/com/vozreader/parser/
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
| Bung album Imgur | GET | `https://api.imgur.com/post/v1/albums/{albumId}?include=media` | Hiển thị trọn bộ ảnh trong album Imgur |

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

### 4.4. Cơ chế vượt Cloudflare & Đồng bộ Cookie

1. `CloudflareInterceptor` trong OkHttp kiểm tra response: nếu gặp HTTP `403` / `503` kèm header `Server: cloudflare` hoặc nội dung chứa challenge (`cf-turnstile`, `Just a moment...`), ném ra `CloudflareChallengeException(url)`.
2. Lớp UI lắng nghe sự kiện này và mở `CloudflareWebViewDialog` tải đúng `url` với **cùng `User-Agent`** của OkHttp.
3. Ngay khi `WebView` vượt challenge thành công (cookie chứa `cf_clearance` và tiêu đề trang không còn là "Just a moment..."), trích xuất chuỗi cookie từ `CookieManager.getInstance().getCookie("https://voz.vn")`, lưu vào `PersistentCookieJar`, đóng hộp thoại và tự động retry request vừa thất bại.

### 4.5. Cơ sở dữ liệu Room & Tài nguyên Offline

- **Room Entities:**
  - `AccountEntity`: Lưu metadata tài khoản đang đăng nhập (tên, userId, avatarUrl — cookie nhạy cảm mã hóa riêng hoặc qua `EncryptedSharedPreferences`).
  - `BookmarkEntity`: Lưu `threadId`, `title`, `lastPage`, `lastPostId`, `updatedAt`.
  - `HistoryEntity`: Lịch sử thớt đã xem (tự động dọn cũ hơn 30 ngày).
  - `IgnoreEntity`: Danh sách `userId` hoặc từ khóa bị ẩn ở tầng client.
- **Emoticon Offline:** Copy thư mục `assets/emoticons/` (gồm 5 gói *Official*, *Islam*, *Namek*, *ShadesOfVozer*, *Bow*) vào `app/src/main/assets/emoticons/` và tạo file `emoticon_map.json` ánh xạ mã emoticon (ví dụ `:adore:`, `:brick:`) sang đường dẫn `file:///android_asset/emoticons/...` để render nhanh bằng Coil.

---

## 5. Lộ trình triển khai 6 Phase

### Phase 1: Khởi tạo dự án & Hạ tầng Mạng
- [ ] Tạo dự án Android (Kotlin, Compose, Hilt, Gradle Version Catalog `libs.versions.toml`).
- [ ] Cấu hình `OkHttpClient` với `User-Agent` di động thống nhất, `okhttp-dnsoverhttps` (bật/tắt được qua DataStore) và `PersistentCookieJar`.
- [ ] Xây dựng `CloudflareInterceptor`, `CookieSyncManager` và `CloudflareWebViewDialog`.
- [ ] Định nghĩa hệ thống ngoại lệ `VozException` (`CloudflareChallengeException`, `CaptchaError`, `TwoStepAuthenticationError`, `ForumError`, `ParseError`).

### Phase 2: Tầng Parser Jsoup & Unit Tests
- [ ] Xây dựng `VozHtmlParser` tách nhỏ theo từng module: `ForumListParser`, `ThreadListParser`, `ThreadDetailParser`, `BbCodeParser` (xử lý Quote lồng nhau, Spoiler, Code block, Video/YouTube, Ảnh, Link Imgur).
- [ ] Parse `csrfToken` (`_xfToken`) và thông tin `Visitor` (tên, avatar, badge thông báo/inbox) từ mọi trang tải về.
- [ ] Viết Unit Test kiểm chứng parser với các file HTML mẫu trong `src/test/resources/fixtures/`.

### Phase 3: Giao diện MVP Chỉ đọc
- [ ] Thiết lập Material 3 Theme (Light, Dark, AMOLED Black) và điều chỉnh cỡ chữ động.
- [ ] Màn hình **Home / Forums**: Danh sách chuyên mục, tab *Bài mới* (`/whats-new/posts/`).
- [ ] Màn hình **ForumThreads**: Danh sách thớt có phân trang (Paging 3 hoặc load-more mượt), phân biệt thớt ghim/khóa.
- [ ] Màn hình **ThreadDetail**: Hiển thị bài viết đầy đủ BBCode, thanh chuyển trang nhanh (chọn số trang / đầu / cuối), xem ảnh toàn màn hình (`GalleryScreen` hỗ trợ zoom & lưu ảnh).

### Phase 4: Đăng nhập, 2FA & Tương tác
- [ ] Luồng đăng nhập qua form native hoặc WebView nội bộ (hỗ trợ 2FA `/login/two-step`), đồng bộ phiên đăng nhập.
- [ ] Trả lời bài viết (`/t/{id}/add-reply`) hỗ trợ quote đơn, multi-quote và chèn Emoticon từ `EmoticonPicker`.
- [ ] Thả reaction (`/p/{id}/react`), tạo thớt mới (`/f/{id}/post-thread`), sửa/xóa bài của mình.
- [ ] Màn hình **Alerts** (thông báo) và **Conversations** (đọc & trả lời inbox).

### Phase 5: Tính năng chuyên biệt cho người dùng VOZ
- [ ] Chế độ **Chỉ xem bài chủ thớt (OP filter)** trong `ThreadDetail`.
- [ ] **Bookmark & Lịch sử đọc** lưu trong Room DB (nhớ chính xác trang đang đọc dở).
- [ ] **Tìm kiếm** cơ bản và nâng cao (lọc theo thành viên/chuyên mục).
- [ ] **Ignore List** (ẩn bài theo user hoặc từ khóa) và **Deep Link** bắt link `https://voz.vn/t/...` mở thẳng vào app.
- [ ] Tự động bung album Imgur qua Imgur API khi gặp link album trong bài.

### Phase 6: Tối ưu hiệu năng & Đóng gói
- [ ] Tối ưu bộ nhớ Coil cho thớt nhiều ảnh/GIF (memory cache limit, pause GIF khi cuộn nhanh).
- [ ] Bật R8/ProGuard với bộ rule giữ nguyên model Serialization & Jsoup.
- [ ] Build APK release ký nội bộ để cài và kiểm thử thực tế trên thiết bị Android.

---

## 6. Bộ Prompt mẫu để điều khiển Google Antigravity

Bạn chỉ cần đặt file `PLAN.md` này vào thư mục gốc dự án rồi gửi lần lượt từng prompt dưới đây cho Antigravity:

### Prompt 1 — Khởi tạo & Tầng Mạng / Cloudflare
> Đọc kỹ file `PLAN.md` ở thư mục gốc. Hãy thực hiện **Phase 1**: khởi tạo dự án Android Kotlin (Jetpack Compose, Material 3, Hilt, `libs.versions.toml`), cấu hình `OkHttpClient` với DoH và `PersistentCookieJar` đồng bộ với `CookieManager`, xây dựng `CloudflareInterceptor` cùng `CloudflareWebViewDialog` và các lớp `VozException`. Chạy `./gradlew assembleDebug` để đảm bảo build thành công rồi báo cáo danh sách file đã tạo.

### Prompt 2 — Tầng Parser Jsoup & Unit Test
> Dựa theo mục 4 và **Phase 2** trong `PLAN.md`, hãy xây dựng bộ parser Jsoup (`ForumListParser`, `ThreadListParser`, `ThreadDetailParser`, `BbCodeParser`) và trích xuất `_xfToken` / `Visitor`. Tạo các file HTML mẫu giả lập cấu trúc XenForo 2 trong `src/test/resources/fixtures/` và viết Unit Test đầy đủ cho từng parser. Chạy `./gradlew testDebugUnitTest` cho đến khi toàn bộ test đều pass.

### Prompt 3 — Giao diện MVP Chỉ đọc
> Thực hiện **Phase 3** trong `PLAN.md`: xây dựng Theme (Light, Dark, AMOLED Black) và các màn hình Compose gồm `HomeScreen` (Chuyên mục + Bài mới), `ForumScreen` (Danh sách thớt có phân trang), `ThreadScreen` (render bài viết, quote lồng nhau, spoiler, ảnh, thanh nhảy trang nhanh) và `GalleryScreen` (zoom/lưu ảnh). Kết nối với `ForumRepository` và kiểm tra build bằng `./gradlew assembleDebug`.

### Prompt 4 — Đăng nhập & Tương tác XenForo
> Thực hiện **Phase 4** trong `PLAN.md`: xây dựng luồng đăng nhập qua WebView (hỗ trợ 2FA và đồng bộ cookie sang OkHttp), tính năng trả lời thớt (`/t/{id}/add-reply`) kèm multi-quote và `EmoticonPicker` load từ `assets/emoticons/`, thả reaction (`/p/{id}/react`), xem thông báo (`/account/alerts`) và hộp thư (`/conversations/`). Kiểm tra lại build và unit test sau khi hoàn tất.

### Prompt 5 — Tính năng chuyên biệt VOZ & Tối ưu
> Thực hiện **Phase 5 và Phase 6** trong `PLAN.md`: bổ sung Room Database cho Bookmark, History và Ignore List; thêm bộ lọc chỉ xem bài chủ thớt (OP), màn hình Tìm kiếm, xử lý Deep Link `voz.vn`, bung album Imgur và tối ưu cache ảnh/GIF cho Coil. Cấu hình ProGuard/R8 cho bản release và chạy kiểm tra cuối cùng với `./gradlew testDebugUnitTest assembleDebug`.
