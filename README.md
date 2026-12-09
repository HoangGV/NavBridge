# Phần 1: Tạo APK
## 1. Bật quyền tạo Release cho GitHub Actions:
- Mở trang GitHub repository → **Settings** → **Actions** → **General**.
- Kéo xuống mục **Workflow permissions**, chọn **Read and write permissions**, rồi bấm **Save**.

## 2. Chạy tạo bản Release thủ công:
- Chọn tab **Actions** trên thanh menu GitHub.
- Ở cột bên trái, bấm vào **Build & Publish Release APK (Manual)**.
- Bấm nút **Run workflow**.
- Ở ô **Nhập phiên bản Release**, gõ mã phiên bản bạn muốn (ví dụ: `v1.0.0`) và ghi chú nếu cần → bấm nút xanh **Run workflow**.

## 3. Tải file APK về cài điện thoại:
- Chờ khoảng 2–4 phút cho đến khi hiện dấu tích xanh.
- Quay lại trang chính repository → **Releases** → bấm vào bản **NavBridge v1.0.0** → tải file **NavBridge-v1.0.0.apk** về điện thoại Android để cài đặt.

---

# Phần 2: Nạp code cho ESP32
## 1. Cài phần mềm Arduino IDE
- Trên máy tính, cài gói board esp32 (by Espressif Systems).
- Vào mục **Library Manager** tìm cài đúng 1 thư viện duy nhất: `LiquidCrystal I2C` (by Frank de Brabander).

## 2. Nối dây LCD 16x2 I2C với ESP32
- Lưu ý: luôn cấp nguồn 5V cho chân VCC của LCD để đèn nền sáng mạnh nhất ngoài trời.
- ESP32 DevKitC:
  - Mở file `esp32/esp32-devkitc-code-v1.0.0.ino`, chọn board `ESP32 Dev Module`)
  - Mạch: `VCC → 5V`, `GND → GND`, `SDA → GPIO 21`, `SCL → GPIO 22`

- ESP32-C3 SuperMini:
  - Mở file `esp32/esp32-c3-supermini-code-v1.0.0.ino`, chọn board `ESP32C3 Dev Module`)
  - Mạch: `VCC → 5V`, `GND → GND`, `SDA → GPIO 6`, `SCL → GPIO 7`

## 3. Nạp code & chỉnh tương phản
- Bấm nút Upload (→) để nạp vào ESP32. Firmware tự động nhận địa chỉ I2C (0x27 hoặc 0x3F), nạp sẵn 6 mũi tên 5×8 khớp với app, và đặt đèn nền mặc định ở mức 100% ngoài trời nắng.
- Mẹo chỉnh tương phản ngoài trời: Khi màn hình sáng chữ NAVI-LCD v1.0.0, dùng tua-vít nhỏ vặn nhẹ biến trở màu xanh dương ở mặt sau module I2C cho đến khi chữ trắng sáng sắc nét nhất và các ô vuông nền mờ vừa biến mất.
- (Tùy chọn) Nếu muốn bấm nút đổi 3 mức sáng (NẮNG 100% / RÂM 75% / ĐÊM 35%), rút jumper 2 chân LED ở mặt sau module I2C và nối vào chân PIN_BL_PWM (GPIO 16 trên DevKitC hoặc GPIO 4 trên C3 SuperMini) như hướng dẫn chi tiết ở đầu file .ino.

## 4. Nạp code nhanh qua NDH ESP32
- Truy cập [NDH ESP](https://esp.ndh.io.vn) → NavBridge (bản mới nhất).
- Kết nối USB với ESP32 với **máy tính**.
- Nhấn **Nạp code** để nạp chương trình vào ESP32 của bạn