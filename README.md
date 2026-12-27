# XPan × Leica Studio — Android Native Source (Kotlin + CameraX + Compose)

Bộ mã nguồn ứng dụng Android độc lập tích hợp sẵn **GitHub Actions tự động build file APK trên mây** (dùng được ngay trên điện thoại, không cần cài Android Studio).

## Cách 1: Tự động build APK ngay trên điện thoại bằng GitHub (Miễn phí)

1. Đăng nhập [github.com](https://github.com) trên trình duyệt điện thoại (nên bật **Trang web cho máy tính / Desktop site** cho dễ thao tác) và tạo một kho mới (**New repository**, đặt tên ví dụ `xpan-leica-studio`, chọn *Public* hoặc *Private* đều được).
2. Chọn **creating a new file** hoặc dùng **GitHub Codespaces** (bấm nút xanh `<> Code` → tab `Codespaces` → `Create codespace on main`) rồi kéo thả/tải file `XPanLeicaStudio-Android.zip` vào và giải nén bằng lệnh:
   ```bash
   unzip XPanLeicaStudio-Android.zip && mv XPanLeicaStudio-Android/* XPanLeicaStudio-Android/.github . && rm -rf XPanLeicaStudio-Android XPanLeicaStudio-Android.zip
   git add . && git commit -m "Initial XPan Leica Studio" && git push
   ```
3. Chuyển sang tab **Actions** trên GitHub → chọn mục **Build XPan x Leica APK** (chờ khoảng 2–4 phút cho tới khi hiện dấu tích xanh).
4. Cuộn xuống mục **Artifacts**, bấm vào **XPanLeicaStudio-APK** để tải file `app-debug.apk` về điện thoại và cài đặt.

## Cách 2: Build bằng Android Studio trên máy tính

1. Giải nén thư mục `XPanLeicaStudio-Android` và mở bằng **Android Studio** (bản Ladybug/Meerkat trở lên).
2. Đợi Gradle đồng bộ xong, chọn **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
3. File APK nằm tại `app/build/outputs/apk/debug/app-debug.apk`.

## Tính năng tích hợp sẵn
- **6 bộ màu Leica**: *Leica Authentic, Leica Vibrant, Leica Mono HC, Leica Brass, Leica Eternal, Leica Blue*
- **4 bộ màu Hasselblad / XPan**: *HNCS Natural, XPan 400TX, XPan Cine 800T, X2D Warm Earth*
- **5 tỷ lệ khung ngắm**: `65:24 XPAN`, `3:2 Leica M`, `4:3 X2D`, `1:1 6×6`, `16:9 Cine` kèm lưới bố cục
- **Âm thanh màn trập cơ khí tổng hợp (PCM)** + rung Haptic
- **Khung chữ ký cá nhân hóa** lưu ảnh thẳng vào `Pictures/XPanLeicaStudio/`
