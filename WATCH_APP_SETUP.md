# Hướng dẫn cài bản Watch App cá nhân (100% miễn phí, giống G Navigation)

Dự án trong thư mục `watch-app/` là ứng dụng HarmonyOS **Lite Wearable** chạy trực tiếp trên **Huawei Watch Fit 4 Pro**, tự động **giữ sáng màn hình** khi đang dẫn đường, rung khi sắp rẽ và hiển thị mũi tên lớn + mét đếm ngược nhận qua **Huawei Wear Engine P2P** từ app `NavWatch Bridge` trên điện thoại.

> Vì Watch Fit 4 Pro không thể cài trực tiếp `.apk` và Huawei bắt buộc ký số theo **UDID của từng đồng hồ**, phần `watch-app` cần được ký debug cá nhân 1 lần bằng **DevEco Studio** (miễn phí).

---

## Phần 1: Đăng ký tài khoản Huawei Developer cá nhân & bật Wear Engine (Miễn phí)
1. Truy cập https://developer.huawei.com/ và đăng ký/đăng nhập bằng **Huawei ID** (tài khoản cá nhân miễn phí).
2. Vào **Console → AppGallery Connect → My Projects → Add Project**.
3. Tạo 1 Android App với package name trùng app điện thoại (`com.navwatch.bridge` — hoặc nếu cài bản debug thì `com.navwatch.bridge.debug`).
   - Dán chuỗi **SHA-256 APK** (lấy trực tiếp từ nút **Copy SHA** trong app `NavWatch Bridge` trên điện thoại) vào mục **SHA-256 certificate fingerprint** trong AppGallery Connect.
4. Vào **Huawei Developer Console → Health & Fitness / Wear Engine → Apply for Wear Engine** cho App ID vừa tạo (chọn quyền *Device Management* & *P2P*).

---

## Phần 2: Bật chế độ nhà phát triển trên Watch Fit 4 Pro & lấy UDID
1. Trên **Watch Fit 4 Pro**: vào **Cài đặt (Settings) → Giới thiệu (About)** → chạm liên tiếp 5–6 lần vào **Phiên bản phần mềm (Software Version)** để bật *Developer Options*.
2. Vào **Cài đặt → Hệ thống / Tùy chọn nhà phát triển (Developer Options)**:
   - Bật **HDC Debugging**
   - Bật **Debug via Wi-Fi** (cho đồng hồ và máy tính kết nối cùng một mạng Wi-Fi hoặc phát hotspot từ điện thoại/máy tính).
   - Ghi lại **IP:Port** hiển thị trên đồng hồ (ví dụ `192.168.1.50:5555`).
3. Trên máy tính đã cài **DevEco Studio**, mở Terminal trong thư mục `sdk/default/openharmony/toolchains/` và chạy:
   ```bash
   hdc tconn <IP_DONG_HO>:<PORT>
   hdc shell bm get --udid
   ```
   Copy chuỗi **UDID** vừa hiện ra.

---

## Phần 3: Ký & cài `watch-app` lên Watch Fit 4 Pro
1. Vào **AppGallery Connect → Users and Permissions → HarmonyOS Provisioning (Certificates, Profiles & Devices)**:
   - **Devices → Add Device**: dán **UDID** của Watch Fit 4 Pro.
   - Trong **DevEco Studio**: mở thư mục `watch-app/` (chọn template Lite Wearable nếu tạo mới và copy code từ `watch-app/entry/src/main/`).
   - Tải **Wear Engine Lite Wearable JS SDK** từ Huawei Developer và chép file `wearengine.js` chính thức đè vào:
     `watch-app/entry/src/main/js/MainAbility/common/wearengine.js`
   - Mở `watch-app/entry/src/main/js/MainAbility/common/constant.js` và dán chuỗi **SHA-256 APK** từ điện thoại vào `PHONE_SHA256_FINGERPRINT`.
2. Tạo chứng chỉ `.p12 / .csr` trong DevEco Studio (**Build → Generate Key and CSR**), tải `.cer` + `.p7b` debug profile từ AppGallery Connect và cấu hình trong **Project Structure → Signing Configs**.
3. Cài thẳng lên Watch Fit 4 Pro qua nút **Run** trong DevEco Studio hoặc bằng lệnh:
   ```bash
   hdc install entry-default-signed.hap
   ```
4. Cuối cùng, mở app **NavWatch Bridge** trên điện thoại Oppo → mục **2. Chế độ Watch App (Wear Engine P2P)** → dán **SHA-256 của Watch App** vừa ký → bấm **"Lưu & Kiểm tra kết nối Watch App"**.

Khi kết nối thành công (`code 205`), chỉ cần mở **Google Maps** bắt đầu dẫn đường và mở **NavWatch** trên Watch Fit 4 Pro — màn hình đồng hồ sẽ **luôn sáng** và hiển thị mũi tên chỉ đường như G Navigation mà không mất phí!
