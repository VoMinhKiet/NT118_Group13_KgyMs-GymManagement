# Ảnh nội dung Member

`assets.json` đối chiếu 47 thực phẩm, 31 món ăn, 26 động tác và 4 hero. Hai catalog production đã có **78 mục Nutrition và 26 mục Exercise** theo báo cáo readback của đợt migration. Báo cáo CDN đã kiểm tra 104 ảnh gốc cùng bốn kích thước dẫn xuất cho mỗi ảnh. Cả 520 kiểm tra đều đạt.

APK giữ 104 ảnh fallback 320 × 240, cùng tên drawable và đúng nội dung ảnh gốc. `assets.json` lưu kích thước, dung lượng và SHA-256 của ảnh gốc cho mỗi URL Cloudinary. Trường `fallback` lưu các thông số riêng của ảnh đóng gói. `originalRevision` trỏ tới commit Git có đủ ảnh gốc. Bốn ảnh hero hiện hữu và các tài nguyên UI dùng tài nguyên đóng gói riêng.

| Nội dung | Firebase RTDB | Khóa | Cloudinary public ID |
| --- | --- | --- | --- |
| Thực phẩm | `nutritionImageCatalog` | `fdc:171477` | `nutrition/fdc_171477` |
| Món ăn | `nutritionImageCatalog` | `meal:bf_oats` | `nutrition/meal_bf_oats` |
| Động tác | `exerciseImageCatalog` | `squat` | `exercise-images/squat` |

Mỗi bản ghi gồm `url` HTTPS chuẩn của Cloudinary, `publicId`, `sha256`, `width`, `height`, `bytes` và `updatedAt` theo epoch milliseconds. ID ảnh bài tập dùng cùng ID với `exerciseVideos`. Hai node độc lập. Ứng dụng đọc metadata một lần cho mỗi catalog trong phiên Member, xác minh UID trước và sau khi đọc và dùng bản metadata hợp lệ đã lưu theo UID khi mở lại. Chỉ các ID có trong catalog và URL khớp chính xác cloud, đường dẫn và ID được chấp nhận.

Ảnh được yêu cầu khi ô ảnh có kích thước hiển thị. CDN phục vụ các dải chiều rộng 160, 320, 640, 800 px. URL có version và kích thước là khóa cache. Bitmap giữ tối đa 8 MiB trong RAM, ảnh đã mã hóa giữ tối đa 24 MiB trên đĩa. Các yêu cầu đồng thời cho cùng một URL đợi lượt đang xử lý và kiểm tra lại RAM trước khi tải. Tối đa ba lượt xử lý chạy cùng lúc. Việc rời composable sẽ hủy coroutine của lượt đó, các ảnh đã cache vẫn dùng được. Drawable 320 × 240 giữ vai trò ảnh chờ và fallback khi catalog thiếu URL, Firebase đọc lỗi hoặc CDN không truy cập được. Cache đĩa có thể cung cấp ảnh đã tải khi mở lại app offline và metadata cùng UID đã có sẵn.

## Cấu hình build

Debug và Release bật remote cho cả hai catalog. Dùng `-PmemberRemotePhotos=false` để kiểm tra hành vi chỉ dùng ảnh đóng gói. Thuộc tính riêng `-PnutritionRemotePhotos=true` hoặc `false` ghi đè chế độ Nutrition nếu cần kiểm thử từng catalog. Hai biến thể emulator cô lập luôn tắt remote. Tag `MemberMedia` trong build debug cho thấy cấu hình runtime, kết quả đọc catalog và nguồn ảnh.

## Khôi phục ảnh gốc và quản lý Cloudinary

Chạy trong Windows PowerShell 5.1 từ `KgyMs-next`. Dry-run khôi phục và xác minh ảnh nguồn từ revision bất biến, đồng thời xác minh bốn hero đang đóng gói. Nếu dùng clone nông, fetch `originalRevision` trước. Lệnh export dưới đây tạo ZIP và thư mục ảnh nguồn ngoài repo để lưu trữ hoặc bàn giao. Có thể truyền lại thư mục `files` đã export bằng `-OriginalsDirectory` để tái sử dụng. Các lệnh ở khối này chỉ đọc dữ liệu local.

```powershell
Set-Location 'C:\Users\ADMIN\Desktop\KgyMs-next'
node --test .\firebase-tests\test\member-media-merge.test.mjs
$originals = .\KgyMs\tools\member-media\Export-MemberMediaOriginals.ps1
.\KgyMs\tools\member-media\Publish-CloudinaryMedia.ps1 -DryRun -OriginalsDirectory $originals
```

Nếu PowerShell báo execution policy `Restricted`, có thể dùng `powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\KgyMs\tools\member-media\Publish-CloudinaryMedia.ps1 -DryRun` cho phiên chạy riêng sau khi đã xem script local. Giữ nguyên chính sách do Windows quản lý nếu máy áp dụng Group Policy.

Khi bổ sung media được nhóm duyệt, mở Cloudinary Dashboard, chọn Product Environment `lmt9bi0c`, vào **Settings → API Keys** và dùng key được phép upload và đọc metadata tài nguyên hiện có. Script hỏi key ở terminal và nhập secret ẩn. Giữ hai giá trị này ngoài tệp, lịch sử lệnh, biến Gradle và Firebase. Script ký request và dùng `overwrite=false`. Khi public ID đã tồn tại, script chỉ chấp nhận khi metadata phía Cloudinary xác nhận cùng SHA-256. Public ID trùng với tài nguyên có fingerprint khác sẽ được báo lỗi và giữ nguyên. [Cloudinary Dashboard](https://console.cloudinary.com/) · [Cloudinary Upload API](https://cloudinary.com/documentation/image_upload_api_reference)

Kiểm tra chế độ thư mục của Product Environment. Nếu dùng Dynamic Folders, thêm `-DynamicFolders` vào cả hai lệnh upload để ảnh xuất hiện trong `nutrition` và `exercise-images` ở Media Library. Chế độ Fixed Folders tự tổ chức theo public ID đã định. [Cloudinary Folder Modes](https://cloudinary.com/documentation/folder_modes)

```powershell
# Pilot sau khi được duyệt
.\KgyMs\tools\member-media\Publish-CloudinaryMedia.ps1 -Upload -OnlyId 'fdc:171477','meal:bf_oats','exercise:squat'
# Chạy đủ 104 ảnh sau khi kiểm tra pilot
.\KgyMs\tools\member-media\Publish-CloudinaryMedia.ps1 -Upload
```

Mỗi lần chạy tạo thư mục mới tại `%TEMP%\KgyMs-member-media\run-*`. `upload-results.json` phân biệt `created`, `verified-existing` và `failed`. Hai tệp JSON catalog chỉ chứa bản ghi đã xác minh. Retry dùng lại public ID. Chỉ dùng manifest đầy đủ khi có 78 mục Nutrition và 26 mục bài tập, với mọi mục ở trạng thái `created` hoặc `verified-existing`.

## Tạo và thử Rules cô lập

Mở [Firebase Console của nhóm](https://console.firebase.google.com/u/3/project/kgyms-72c74/overview) → **Realtime Database → Rules** trong instance `kgyms-72c74-default-rtdb` vùng `asia-southeast1`. Sao lưu Rules đang hoạt động. Bản merge phải được tạo từ bản export mới nhất tại thời điểm duyệt. Builder giữ nguyên các nhánh hiện hữu, dừng khi một trong hai nhánh ảnh đã tồn tại hoặc Rules cấp root có quyền kế thừa cần xem lại. File `member-media.rules.additions.json` chứa hai nhánh cần review và `rules-baseline.json` là bản gốc để đối chiếu. Người dùng đã xác thực được đọc từng catalog. Admin `active` được ghi tại từng ID. Tác vụ backend qua Admin SDK phải được kiểm soát bằng IAM vì quyền quản trị Firebase có thể bỏ qua Rules. [Firebase Realtime Database Security Rules](https://firebase.google.com/docs/database/security/core-syntax)

```powershell
$rulesExport = 'C:\Users\ADMIN\Desktop\KgyMs-References\KgyMs-current-database.rules.json'
$review = Join-Path $env:TEMP ('KgyMs-media-rules-' + [guid]::NewGuid().ToString('n'))
node .\firebase-tests\scripts\build-member-media-rules.mjs $rulesExport $review
git diff --no-index -- "$review\rules-baseline.json" "$review\member-media.rules.json"

$cli = (Resolve-Path .\firebase-tests\node_modules\firebase-tools\lib\bin\firebase.js).Path
$suite = 'node --test "' + (Resolve-Path .\firebase-tests\test\member-media-rules.test.mjs).Path + '"'
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$env:FIREBASE_DATABASE_EMULATOR_HOST = '127.0.0.1:9015'
$env:FIREBASE_EMULATORS_PATH = (Resolve-Path .\firebase-tests\.emulator-cache).Path
$env:XDG_CONFIG_HOME = Join-Path $review 'cli-config'
Push-Location $review
try {
    node $cli --project demo-kgyms-member-media --config firebase.json --non-interactive emulators:exec --only database $suite
} finally {
    Pop-Location
    Remove-Item Env:FIREBASE_DATABASE_EMULATOR_HOST, Env:XDG_CONFIG_HOME
}
```

## Cập nhật metadata sau khi được nhóm xác nhận

1. Sau khi test emulator đạt, mở lại Rules ở Firebase Console và đối chiếu với `rules-baseline.json`. Tạo lại bản hợp nhất từ export mới nếu có cập nhật đồng thời. Chỉ publish hai thay đổi đã review. Nếu hai nhánh media đã có Rules khác, đối chiếu và hợp nhất từng nhánh với người phụ trách.
2. Mở PowerShell 5.1 mới với Firebase CLI đã đăng nhập bằng tài khoản quản trị được nhóm cho phép. Sao lưu hai node ảnh và đối chiếu những key sẽ cập nhật. Khi thêm hàng loạt, ưu tiên PUT REST theo từng ID mới với `If-Match: null_etag` để bảo vệ dữ liệu có sẵn khi có người cập nhật đồng thời. Với thao tác cập nhật có chủ đích, chuẩn bị JSON chỉ gồm các key đã được duyệt và dùng `database:update` cho node tương ứng. CLI hiển thị URL đích để xác nhận. [Firebase conditional requests](https://firebase.google.com/docs/reference/rest/database/#conditional-requests)

```powershell
$cli = (Resolve-Path .\firebase-tests\node_modules\firebase-tools\lib\bin\firebase.js).Path
$run = 'C:\path\to\approved-run'
node $cli database:get /nutritionImageCatalog --project kgyms-72c74 --instance kgyms-72c74-default-rtdb --output "$run\nutrition-before.json"
node $cli database:get /exerciseImageCatalog --project kgyms-72c74 --instance kgyms-72c74-default-rtdb --output "$run\exercise-before.json"
node $cli database:update /nutritionImageCatalog "$run\nutritionImageCatalog.json" --project kgyms-72c74 --instance kgyms-72c74-default-rtdb
node $cli database:update /exerciseImageCatalog "$run\exerciseImageCatalog.json" --project kgyms-72c74 --instance kgyms-72c74-default-rtdb
```

3. Nghiệm thu trên thiết bị được duyệt bằng tài khoản test và thao tác xem ảnh. Chọn một ảnh ngoài ba ảnh pilot, mở chi tiết và xem `NETWORK phase=READY` khi tải lần đầu. Sau khi thấy `DISK_CACHE phase=STORED`, tắt mạng, dừng và mở lại app để tìm `DISK_CACHE phase=HIT` với đúng ID và chiều rộng. Mở một ảnh khác chưa cache để quan sát fallback. Đường cache trên thiết bị cho ba ảnh pilot đã được xác nhận trong đợt rollout. Cold load, khởi động lại offline và kiểm tra cuộn trên APK tối ưu cần nghiệm thu trên thiết bị.

```powershell
Set-Location 'C:\Users\ADMIN\Desktop\KgyMs-next\KgyMs'
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug --no-configuration-cache
$adb = 'C:\Users\ADMIN\AppData\Local\Android\Sdk\platform-tools\adb.exe'
& $adb devices -l
$serial = Read-Host 'Nhap serial thiet bi test'
& $adb -s $serial install -r .\app\build\outputs\apk\debug\app-debug.apk
& $adb -s $serial logcat -T 1 -v threadtime 'MemberMedia:D' '*:S'
```

Khi cần rollback client, tạo APK bằng `-PmemberRemotePhotos=false` để dùng fallback đóng gói. Khi cần rollback metadata, đối chiếu snapshot trước và sau, chỉ xử lý các ID của đợt thay đổi và kiểm tra các cập nhật đến sau trước khi sửa. Dùng bản Rules hiện đang hoạt động làm nền nếu cần sửa hai nhánh catalog. Giữ nguyên các tài nguyên Cloudinary đang được tham chiếu.
