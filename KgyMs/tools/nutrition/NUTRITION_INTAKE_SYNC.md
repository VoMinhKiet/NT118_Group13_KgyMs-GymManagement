# Đồng bộ nhật ký và mục tiêu dinh dưỡng

Nhật ký đã ăn dùng **`memberNutritionIntakes/{uid}/days/{yyyy-MM-dd}/{entryId}`**. Mục tiêu kcal dùng **`memberNutritionGoals/{uid}`**. Thực đơn gợi ý vẫn dùng `memberNutritionPlans`. Catalog và cả hai nhánh Media giữ đường dẫn hiện có.

## Từ màn hình đến Firebase

1. `MemberNutritionTab` gọi `NutritionIntakeRepository`. Repository ghi trạng thái cục bộ và outbox chung một lần bằng Android `AtomicFile`. Compose nhận `StateFlow` sau khi ghi bền vững. Ghi local chạy trên `Dispatchers.IO` và độc lập với tải mạng.
2. `LocalNutritionIntakeStore` phân vùng theo SHA-256 của UID trong `noBackupFilesDir`. Lần đầu mở, app chuyển dữ liệu v1 sang journal v2, cấp `writeId` một lần cho mỗi mục cũ và giữ nguyên tệp v1. Lần mở sau dùng journal v2. Revision cục bộ phát hiện hai phiên repo chồng nhau. Phiên cũ nạp lại bản đã lưu khi gặp xung đột trên đĩa.
3. SDK theo dõi `.info/connected`, một ngày được chọn trên tab và một goal trong phiên Member. Chuyển ngày, rời tab hoặc đổi tài khoản hủy listener tương ứng. Outbox chỉ đọc chính ID đang gửi. Journal local theo tài khoản được nạp để khôi phục thao tác pending.
4. `NutritionIntakeFirebase` dùng lại kiểm tra UID, project, token và tín hiệu kết nối của Member. Mỗi thao tác gửi REST `GET` có ETag, sau đó `PUT` với `If-Match` tại đúng ID. Rules xác minh owner đang hoạt động, schema, giới hạn, revision kế tiếp và snapshot bất biến. Snapshot gồm tên, phần ăn và lượng vi chất đã biết tại lúc ghi. Dữ liệu thiếu tiếp tục thiếu. [Điều kiện ghi bằng ETag](https://firebase.google.com/docs/database/rest/save-data)

## Retry, xung đột và rollback

- Kết nối trở lại khi phiên Member đang chạy sẽ xử lý outbox. Thao tác pending còn trên đĩa nếu tiến trình dừng. Retry nhận ra `writeId` đã được server lưu khi máy mất ACK.
- Hai thiết bị sửa cùng revision thì bản server đã commit trước thắng. Thay đổi cục bộ xung đột được giữ trong journal để đối chiếu. Xóa tạo tombstone chỉ chứa schema, revision, `writeId` và dấu xóa. Một sửa từ bản cũ không ghi đè tombstone. Xóa chủ động có thể cập nhật tiếp theo revision của một bản sửa vừa thắng.
- Migration chỉ tạo record chưa tồn tại. Khi đã có record ở cùng ID, đồng bộ giữ bản server và giữ thay đổi local xung đột. Hai ID khác nhau được coi là hai lần ăn, kể cả khi món và ngày giống nhau.
- Bản goal đã xóa giữ cờ `cleared`. Các goal được đặt lại qua revision tiếp theo. Nhật ký ngày chưa đọc trước đó cần mạng để tải từ thiết bị khác. Offline hiển thị dữ liệu đã lưu trên máy và thao tác pending. Tombstone được giữ lại để bảo vệ retry của thiết bị lâu ngày chưa mở.
- Tắt cloud bằng cách bỏ cờ build hoặc dùng `-PnutritionIntakeSync=false`. Journal v2, snapshot và outbox local tiếp tục hoạt động. APK cũ trước Mốc 4 chỉ hiểu tệp v1. Khi rollback client, dùng build Mốc 4 đã tắt cloud để giữ dữ liệu mới.

## Một lượt chuẩn bị phát hành

Sau khi commit, chạy trên Windows PowerShell 5.1 bằng tài khoản Firebase CLI được phép đọc Rules. Script lấy Rules đang hoạt động của `kgyms-72c74`, hoặc nhận bản export JSON mới bằng `-RulesExport`. Script backup, tạo bản hợp nhất và diff, chỉ chạy Firebase Emulator trên `127.0.0.1:9016` với project `demo-kgyms-nutrition-intake`, rồi chạy các build khi thêm `-Build`. Báo cáo và APK pilot nằm ngoài repo. [Firebase Local Emulator Suite](https://firebase.google.com/docs/emulator-suite/install_and_configure)

```powershell
Set-Location 'C:\Users\ADMIN\Desktop\KgyMs-next'
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\KgyMs\tools\nutrition\Test-NutritionIntakeRelease.ps1 -Build
```

Sau khi kiểm thử đạt và có xác nhận phát hành, mở **Realtime Database → Rules** của instance `kgyms-72c74-default-rtdb`. Đối chiếu lại bản đang hoạt động với `rules-baseline.json`. Nếu có cập nhật của đồng đội, tạo lại diff từ bản mới rồi chạy lại Emulator. Publish `nutrition-intake.rules.json` đã duyệt. Dữ liệu tạo từ journal của từng hội viên khi app bắt đầu sync. Không cần nhập JSON nhật ký tại Console. [Firebase Console](https://console.firebase.google.com/project/kgyms-72c74/overview)

## Nghiệm thu thiết bị chung với Mốc 3

Cài `app-nutrition-intake-pilot.apk` trong thư mục báo cáo bằng `adb install -r`. Dùng hai thiết bị hoặc hai emulator đã được duyệt và tài khoản test. Kiểm tra chung trong một lượt:

- Trên thiết bị A, thêm món và đặt kcal. Thiết bị B cùng UID mở đúng ngày để thấy nhật ký và mục tiêu.
- Trên thiết bị A, tắt mạng rồi sửa khẩu phần. Mở lại app vẫn thấy giá trị local. Thực hiện một sửa khác hoặc xóa trên B trước khi A kết nối lại. Xác nhận kết quả khớp quy tắc xung đột và xóa.
- Trên A, đăng xuất và đăng nhập UID test khác. Kiểm tra nhật ký cũ không xuất hiện.
- Dùng ảnh ngoài pilot Mốc 3 để ghi `MemberMedia NETWORK phase=READY`. Sau khi có `DISK_CACHE phase=STORED`, mở lại app offline và kiểm tra `DISK_CACHE phase=HIT` cùng fallback với một ảnh chưa cache. Cuộn trên APK tối ưu và ghi nhận nếu có giật hoặc ảnh sai. [Hướng dẫn media](../member-media/README.md)
