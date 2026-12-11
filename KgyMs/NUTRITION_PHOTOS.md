# Ảnh thực phẩm từ xa

APK luôn đóng gói ảnh hiện có để Dinh dưỡng, thực đơn và gợi ý Home dùng được ngoại tuyến. Khi cần thay ảnh từ xa, APK có thể bật `-PnutritionRemotePhotos=true` sau khi nhóm cấu hình nguồn ảnh và quyền đọc. Cờ mặc định tắt và luôn tắt ở hai biến thể emulator.

- Tệp ảnh công khai thuộc tài khoản Cloudinary hiện có của nhóm, trong thư mục `nutrition/`. Dùng bản JPG, PNG hoặc WebP có đường dẫn version như ví dụ.
- Firebase Realtime Database chỉ giữ URL theo ID catalog. Dùng đúng ID `fdc:<mã>` cho nguyên liệu và `meal:<id>` cho món.
- App đọc danh mục một lần cho mỗi phiên Member khi bật cờ. Nó chỉ nhận ID có trong catalog và URL Cloudinary HTTPS của đúng thư mục. Khi thiếu ảnh, tải ảnh lỗi hoặc mất mạng, app dùng ảnh trong APK.
- Nhóm phụ trách Firebase cấp quyền đọc phù hợp cho dữ liệu mẫu hoặc môi trường đã duyệt. App không ghi node này. Không lưu thông tin cá nhân, token hoặc API secret vào danh mục.

Ví dụ nội dung node `nutritionImageCatalog`. Đây là mẫu minh họa cấu trúc, không phải URL ảnh đã xuất bản.

```json
{
  "fdc:171477": {
    "url": "https://res.cloudinary.com/lmt9bi0c/image/upload/v123/nutrition/fdc_171477.jpg"
  },
  "meal:lu_chicken": {
    "url": "https://res.cloudinary.com/lmt9bi0c/image/upload/v124/nutrition/meal_lu_chicken.jpg"
  }
}
```

Kiểm thử tích hợp cần bản ghi thật của môi trường được phép kiểm thử. Sau đó kiểm tra ảnh từ xa, mất mạng, URL không hợp lệ và đổi UID. Unit test bao phủ ID catalog, dạng URL, CDN transformation và lựa chọn fallback khi không có liên kết hợp lệ.
