# Đồng bộ thực đơn theo ngày

Nutrition Dashboard, Trang chủ và Thực đơn của tôi đọc cùng một lịch đã định ngày. Mỗi ngày địa phương và bữa có tối đa một món đã lên kế hoạch. Nhật ký có thể chứa nhiều món đã ăn trong cùng bữa, còn mục tiêu kcal có bản ghi riêng. Ghi nhận món đã lên lịch tạo snapshot của công thức tại thời điểm bấm, với ngày, mã bữa và mã món. Sửa thực đơn về sau giữ nguyên bản ghi nhật ký.

## Lưu trữ và migration

- Thiết bị lưu lịch, revision đã xác nhận, hàng đợi chưa gửi và xung đột cùng lần commit SharedPreferences vào `kgyms_nutrition_calendar_<accountKey>`. Các phiên repository trong cùng tiến trình so với phiên bản đang lưu trước khi ghi và từ chối bản cũ. Trạng thái được đưa lên UI sau khi commit local.
- Kho lịch tuần `memberNutritionPlans/{uid}` và cache của nó vẫn dùng phiên bản cũ. Thiết bị đã có lịch theo ngày giữ nguyên ngày neo, ngoại lệ và món. Nếu đã có ngày neo từ trước khi bật remote, mẫu tuần đến muộn chỉ có thể được nhập cho tuần đã neo, sau khi giải quyết xung đột lịch cũ và nếu ô tương ứng chưa có dữ liệu mới hoặc dấu xóa đã biết.
- Lịch theo ngày đã lưu phiên bản 1 trở thành các thao tác tạo đúng ngày và bữa đã ghi trước đó. Nếu server đã có cùng giá trị, xác nhận bản có sẵn. Nếu khác, hiển thị bản server và giữ lựa chọn local để người dùng quyết định. Dữ liệu phiên bản 1 chỉ lưu các món hiện có và ngoại lệ cho tuần neo, nên không thể dựng lại đầy đủ lịch sử xóa cũ.
- Thiết bị cài mới trong pilot đọc các ngày đã đồng bộ. Mẫu lịch tuần cũ vẫn được bảo toàn trong kho cũ. Vì mẫu không có ngày tuyệt đối, ngày cài app không được dùng để sinh thêm một tuần ở mỗi thiết bị.
- Đồng bộ mặc định tắt cho cả lịch theo ngày và Mốc 4. Pilot được build với `-PnutritionCalendarSync=true -PnutritionIntakeSync=true`. Dữ liệu cục bộ có thể tiếp tục dùng lại khi thoát tài khoản rồi vào lại cùng UID. Nếu xóa ứng dụng trước khi gửi outbox, thiết bị khác chỉ thấy dữ liệu đã được server xác nhận.

## Đọc, sửa và xóa

Cloud lưu tại `memberNutritionCalendar/{uid}/days/{YYYY-MM-DD}/{BREAKFAST|LUNCH|DINNER|SNACK}`. Bản ghi có `schemaVersion`, `revision`, `writeId`, `deleted`. Một món còn hiệu lực có thêm `mealId`, `goal`, `activity`, `diet`. Giá trị tham chiếu danh mục, còn snapshot nhật ký giữ nguyên trong Mốc 4. UI tạo bản xem trước trong bộ nhớ và chỉ ghi vào lịch khi xác nhận.

Repository chỉ theo dõi một tuần khi app ở foreground. Màn thực đơn hoặc Dashboard chọn tuần. Mặc định là tuần hiện tại. Listener kết thúc khi đổi tuần, background, mất kết nối hoặc rời phiên. Dữ liệu đã đọc được giữ local để tra lại khi offline. Xóa khoảng ngày online đọc đúng các tuần liên quan trước khi gửi dấu xóa. Khi offline, thao tác chỉ tác động đến các món đã có trên thiết bị, có lưu ý trong dialog xác nhận.

Mỗi ghi REST dùng ETag và revision kỳ vọng. Gửi lại cùng writeId xác nhận thao tác đã được ghi khi ACK bị mất. Khi hai thiết bị sửa cùng ô, bản đến trước được giữ trên server. Bản local đến sau được giữ riêng cùng thông tin món để chọn giữ hoặc bỏ. Dấu xóa là một revision được lưu lâu dài. Ghi cũ không làm sống lại ô đã xóa. Nếu người dùng chủ động thêm lại sau khi biết dấu xóa, thao tác mới dựa trên revision của dấu xóa. Các bữa và ngày khác có revision độc lập. Một lượt lưu nhiều ngày nguyên tử trên thiết bị và được gửi theo từng ô trên Firebase, vì vậy tiến trình đồng bộ có thể dừng giữa chừng và tiếp tục từ outbox.

## Một đợt phát hành có kiểm soát

1. Commit bản ổn định trên nhánh riêng. Trong Windows PowerShell 5.1 đã đăng nhập Firebase CLI của nhóm, chạy dưới đây. Lệnh đọc Rules đang chạy, tạo baseline, SHA-256, diff một nhánh, ứng viên Rules, log Emulator và APK pilot. Dùng `-RulesExport <file>` cho kiểm thử với bản xuất offline. Bản cũ chỉ là fixture, không dùng để publish.

   ```powershell
   Set-Location 'C:\Users\ADMIN\Desktop\KgyMs-next'
   & .\KgyMs\tools\nutrition\Test-NutritionIntakeRelease.ps1 -Calendar -Build
   ```

   Cần dependencies Firebase CLI đã ghim trong `firebase-tests`. Nếu dừng sau các build chính do Release/pilot, dùng `-ResumeDirectory <Reports>`; tool kiểm tra lại hash Rules, hai suite và các đầu vào build trước khi tái sử dụng. Cần 8/8 test Rules đã chạy thật. Xem `rules-review/nutrition-intake.rules.diff` và xác nhận các nhánh khác giống 100% baseline.
2. Hẹn một cửa sổ với nhóm, dừng chỉnh đồng thời Rules. Sau khi xem diff và hash, chạy `Publish-NutritionIntakeRules.ps1 -Mode Preview -InputDirectory <Reports>` để đọc live lần cuối. Nếu live khác baseline, tạo ứng viên và test lại. Chỉ chuyển sang publish sau khi được duyệt. Chế độ `Publish` yêu cầu ETag thực và kiểm tra điều kiện trước khi ghi. Nếu thiếu ETag, giữ cơ chế chặn. Theo quy trình Console đã dùng ở Mốc 4, chỉ publish đúng file `rules-review/nutrition-intake.rules.json` trong cửa sổ đã thống nhất, ngay sau Preview khớp. Chạy `-Mode Verify` sau đó. Rollback chỉ thay Rules khi live vẫn khớp đúng bản vừa phát hành, dùng baseline đã lưu và áp dụng cùng nguyên tắc phối hợp/Preview nếu thực hiện qua Console. Giữ dữ liệu đã phát sinh, tắt pilot khi dừng nghiệm thu.
3. Dùng `app-nutrition-calendar-pilot.apk` trên hai thiết bị với tài khoản thử nghiệm có seed hoặc thức ăn/lịch thử được phê duyệt. Giữ app thường tắt sync trong khi nghiệm thu. Dùng cùng một UID để kiểm tra restore và một UID khác để kiểm tra cách ly. Gộp checklist dưới đây trong một lượt.

| Kịch bản | Điều cần xác minh |
|---|---|
| Lịch theo ngày | Lịch local cũ được gửi chỉ cho đúng ngày. Máy mới mở tuần khác không tạo lịch lặp. Tạo vài ngày không liền, để ngày trống, đổi món, xóa từng bữa hoặc khoảng. Điều hướng và Home/Dashboard đọc đúng ngày. |
| Lịch tranh chấp | Hai máy sửa cùng ô, giữ lại hai lựa chọn. Chọn bản local sau khi so sánh. Ngắt mạng, gửi lại, khởi động lại và xóa khi máy kia còn offline. Không sống lại do thao tác cũ. |
| Nhật ký và mục tiêu | Ghi một món từ lịch đồng thời trên hai máy chỉ tạo một bản ghi, sửa lượng/đổi mục tiêu, xóa, thử ghi lại sau khi thấy xóa. Đổi món trong lịch giữ nguyên snapshot. Thử mở lại app khi outbox còn chờ. |
| Phiên và offline | Chuyển UID, đăng xuất/re-login, thử tải lại khi mất mạng. Phân biệt dữ liệu đã gửi với dữ liệu chỉ còn trên máy đầu. Kiểm tra lỗi quyền và trạng thái không đồng bộ. |
| Media Mốc 3 | Cold load, disk cache sau khi thoát app offline, fallback đúng nội dung, cuộn danh sách. Các số đo khung hình và bộ nhớ lấy trên thiết bị. |

Chỉ cân nhắc bật mặc định sau khi nghiệm thu và readback Rules đạt. Mốc sửa này giữ các catalog media và hai nhánh M4 hiện tại nguyên trạng.
