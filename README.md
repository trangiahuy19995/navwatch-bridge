# NavWatch Bridge — Google Maps → Huawei Watch Fit 4 Pro

Ứng dụng Android (APK) giúp đọc dữ liệu dẫn đường trực tiếp từ **Google Maps** trên điện thoại và trình chiếu thông báo chỉ đường tối ưu (mũi tên hướng rẽ, khoảng cách, tên đường, ETA) sang màn hình **Huawei Watch Fit 4 Pro** thông qua **Huawei Health**.

## Vì sao cần app cầu nối này?
Huawei Watch Fit 4 Pro chạy **HarmonyOS** (không chạy Google Wear OS) nên không cài trực tiếp Google Maps lên đồng hồ. Thông báo mặc định của Google Maps trên Android dùng dạng *Ongoing Notification* nên thường bị Huawei Health bỏ qua hoặc cập nhật không đồng bộ.

**NavWatch Bridge** giải quyết bằng cách:
- Lắng nghe thông báo dẫn đường của Google Maps (`com.google.android.apps.maps`).
- Phân tích hướng rẽ (`↱`, `↰`, `⟳`, `↺`, `🏁`), khoảng cách (`150 m`, `1,2 km`), tên đường và thời gian còn lại.
- Lọc thông minh theo mốc (`500m → 200m → 100m → 50m`) hoặc theo chu kỳ giây để đồng hồ không bị rung liên tục.
- Phát thông báo chuẩn tương thích **Huawei Health**, tự đánh thức màn hình Watch Fit 4 Pro mỗi khi có chỉ dẫn mới.

---

## Cách tạo file `.apk` tự động (qua GitHub Actions)

Vì máy hiện tại chưa cài JDK/Android SDK, dự án đã cấu hình sẵn workflow tại `.github/workflows/build-apk.yml`:

1. Tạo một repository mới trên GitHub và push thư mục `huawei-maps-bridge` lên nhánh `main` (hoặc `master`):
   ```bash
   cd /Users/tran.giah.uy/huawei-maps-bridge
   git init
   git add .
   git commit -m "Initial NavWatch Bridge Android app"
   git branch -M main
   git remote add origin <URL_REPO_GITHUB_CUA_BAN>
   git push -u origin main
   ```
2. Mở tab **Actions** trên GitHub → chọn workflow **Build NavWatch Bridge APK**.
3. Sau khi build xong (~2–3 phút), tải về artifact **`NavWatch-Bridge-APKs`** chứa:
   - `app-debug.apk`
   - `app-release.apk` (đã ký sẵn để cài trực tiếp lên Android).

*(Nếu muốn tự build trên máy Mac sau này: cài JDK 17 + Android Studio / Android SDK, rồi chạy `gradle assembleRelease`.)*

---

## Cách cài đặt & sử dụng với Huawei Watch Fit 4 Pro

1. Cài file `.apk` vừa tải lên điện thoại Android (cho phép *Cài đặt ứng dụng không rõ nguồn gốc*).
2. Mở **NavWatch Bridge** và cấp đủ 3 mục:
   - **Đọc thông báo Google Maps** (Notification Access)
   - **Gửi thông báo** (Android 13+)
   - **Tắt tối ưu pin** để app không bị tắt khi khóa màn hình lúc chạy xe.
3. Mở ứng dụng **Huawei Health** trên điện thoại:
   - Vào **Thiết bị** → chọn **Watch Fit 4 Pro** → **Thông báo (Notifications)**
   - **BẬT** thông báo cho **NavWatch Bridge**
   - *(Khuyên dùng)* **TẮT** thông báo của **Google Maps** để tránh nhận trùng.
4. Quay lại **NavWatch Bridge**, bấm **"Gửi thử 1 tin"** hoặc **"Mô phỏng lộ trình"** để kiểm tra đồng hồ rung và hiện mũi tên chỉ đường ngay lập tức.
5. Khi di chuyển thực tế: chỉ cần mở **Google Maps** và bấm **Bắt đầu (Start)**, khóa màn hình điện thoại bỏ túi — đồng hồ sẽ tự báo khi tới các mốc rẽ!
