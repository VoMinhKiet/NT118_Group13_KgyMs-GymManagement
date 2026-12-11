# Ảnh nội dung Member

`assets.json` đối chiếu 47 thực phẩm, 31 món ăn, 26 động tác và 4 hero. Mỗi ảnh có SHA-256 của tệp nguồn. Bốn hero và các tài nguyên UI tiếp tục dùng ảnh đóng gói. 104 ảnh nội dung cũng vẫn có trong APK để phục vụ fallback ngoại tuyến.

| Nội dung | Firebase RTDB | Khóa | Cloudinary public ID |
| --- | --- | --- | --- |
| Thực phẩm | `nutritionImageCatalog` | `fdc:171477` | `nutrition/fdc_171477` |
| Món ăn | `nutritionImageCatalog` | `meal:bf_oats` | `nutrition/meal_bf_oats` |
| Động tác | `exerciseImageCatalog` | `squat` | `exercise-images/squat` |

Mỗi bản ghi gồm `url` HTTPS chuẩn của Cloudinary, `publicId`, `sha256`, `width`, `height`, `bytes` và `updatedAt` theo epoch milliseconds. ID ảnh bài tập dùng cùng ID với `exerciseVideos`. Hai node độc lập. Ứng dụng chỉ đọc catalog cùng UID hiện tại, chọn đúng ảnh theo ID và tải từng ảnh khi ô đó cần hiển thị. CDN phục vụ các dải chiều rộng 160, 320, 640, 800 px. Ảnh được lưu tối đa 8 MiB trong bộ nhớ, 24 MiB trên đĩa, với tối đa ba lượt xử lý đồng thời. Khi thiếu URL, tải thất bại hoặc cache trống lúc offline, ảnh đóng gói vẫn hiển thị.

## Kiểm tra và upload Cloudinary

Chạy trong Windows PowerShell 5.1 từ `KgyMs-next`. Dry-run đọc và xác minh toàn bộ ảnh, kích thước, ID, SHA-256, ảnh trùng và bốn hero. Lệnh này chỉ dùng tệp local.

```powershell
Set-Location 'C:\Users\ADMIN\Desktop\KgyMs-next'
node --test .\firebase-tests\test\member-media-merge.test.mjs
.\KgyMs\tools\member-media\Publish-CloudinaryMedia.ps1 -DryRun
```

Nếu PowerShell báo execution policy `Restricted`, có thể dùng `powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\KgyMs\tools\member-media\Publish-CloudinaryMedia.ps1 -DryRun` cho phiên chạy riêng sau khi đã xem script local. Giữ nguyên chính sách do Windows quản lý nếu máy áp dụng Group Policy.

Sau khi nhóm xác nhận upload, mở [Cloudinary Dashboard](https://console.cloudinary.com/), chọn Product Environment `lmt9bi0c`, vào **Settings → API Keys** và dùng key được phép upload và đọc metadata tài nguyên hiện có. Script hỏi key ở terminal và nhập secret ẩn. Giữ hai giá trị này ngoài tệp, lịch sử lệnh, biến Gradle và Firebase. Script ký request và dùng `overwrite=false`. Khi public ID đã tồn tại, script chỉ chấp nhận khi metadata phía Cloudinary xác nhận cùng SHA-256. Public ID trùng với tài nguyên có fingerprint khác sẽ được báo lỗi và giữ nguyên. [Cloudinary Upload API](https://cloudinary.com/documentation/image_upload_api_reference)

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

## Phát hành sau khi được nhóm xác nhận

1. Sau khi test emulator đạt, mở lại Rules ở Firebase Console và đối chiếu với `rules-baseline.json`. Tạo lại bản hợp nhất từ export mới nếu có cập nhật đồng thời. Chỉ publish hai thay đổi đã review. Nếu hai nhánh media đã có Rules khác, đối chiếu và hợp nhất từng nhánh với người phụ trách.
2. Mở PowerShell 5.1 mới với Firebase CLI đã đăng nhập bằng tài khoản quản trị được nhóm cho phép. Sao lưu hai node ảnh và đối chiếu những key sẽ cập nhật. Với key đã tồn tại, chỉ cập nhật sau khi xác nhận đúng nội dung, public ID và fingerprint. Chạy `database:update` riêng cho mỗi node dưới đây. CLI hiển thị URL đích để xác nhận. Chọn đúng thư mục manifest của lần chạy pilot hoặc đầy đủ. Bỏ qua lệnh cho node có manifest rỗng.

```powershell
$cli = (Resolve-Path .\firebase-tests\node_modules\firebase-tools\lib\bin\firebase.js).Path
$run = 'C:\path\to\approved-run'
node $cli database:get /nutritionImageCatalog --project kgyms-72c74 --instance kgyms-72c74-default-rtdb --output "$run\nutrition-before.json"
node $cli database:get /exerciseImageCatalog --project kgyms-72c74 --instance kgyms-72c74-default-rtdb --output "$run\exercise-before.json"
node $cli database:update /nutritionImageCatalog "$run\nutritionImageCatalog.json" --project kgyms-72c74 --instance kgyms-72c74-default-rtdb
node $cli database:update /exerciseImageCatalog "$run\exerciseImageCatalog.json" --project kgyms-72c74 --instance kgyms-72c74-default-rtdb
```

3. Kiểm thử trên thiết bị được duyệt bằng tài khoản test và thao tác xem ảnh. Mở thực phẩm, món ăn và bài tập pilot. Xác nhận Network Inspector có request Cloudinary thành công cho đúng ID và dải chiều rộng, vì ảnh fallback trông giống ảnh đã upload. Cuộn danh sách, mở chi tiết, tắt mạng, mở lại app và kiểm tra ảnh đã cache cùng fallback. Sau khi kiểm đủ 104 URL và luồng offline, mới xem xét bật remote mặc định.

```powershell
Set-Location 'C:\Users\ADMIN\Desktop\KgyMs-next\KgyMs'
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug -PmemberRemotePhotos=true --no-configuration-cache
$adb = 'C:\Users\ADMIN\AppData\Local\Android\Sdk\platform-tools\adb.exe'
& $adb devices -l
& $adb -s emulator-5554 install -r .\app\build\outputs\apk\debug\app-debug.apk
```

`-PnutritionRemotePhotos=true` vẫn có thể bật thử riêng Nutrition. Cả hai biến thể emulator cô lập giữ remote tắt. APK mặc định tiếp tục dùng drawable. Khi cần rollback, dùng build với cờ mặc định, đối chiếu metadata trước/sau để khôi phục đúng các ID vừa nhập và nếu cần thì đảo riêng hai nhánh media trên bản Rules đang hoạt động. Chỉ xử lý ảnh Cloudinary do đợt migration tạo sau khi đã kiểm tra các nơi tham chiếu.
