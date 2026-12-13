# Nghiệm thu Member bằng hai AVD hiện có

`Test-MemberAcceptance.ps1` dùng APK pilot và bằng chứng của `cd5e561`. Chạy trên Windows PowerShell 5.1 từ tài khoản có quyền dùng SDK. Script in thư mục `%TEMP%\KgyMs-Member-Acceptance-<id>`. File tổng hợp là `acceptance.json`. Dùng lại lệnh đã chạy với `-ResumeDirectory '<thư mục đã in>'` khi gián đoạn. Dùng `-EvidenceOnly` để chỉ kiểm tra artifact.

- Chuẩn bị Pixel 8, Medium Phone và hai tài khoản thử nghiệm được nhóm cho phép. Trước khi cài pilot, app hiện tại trên cả hai AVD phải đăng xuất hoặc chỉ giữ phiên test được phép. Nếu A có fixture local thuộc tài khoản thử, giữ nguyên dữ liệu đó. Nhập mật khẩu trong app. Người chạy xác nhận UID thử, script không mở kho xác thực của ứng dụng.
- Medium Phone chạy APK `com.kgyms.app.memberintegrationemu` với Firebase Auth/DB demo. Script tạm ngắt mạng ngoài và dùng loopback của runner hiện có, rồi khôi phục thiết lập. APK pilot `com.kgyms.app` được cài với `adb install -r`. Nếu chữ ký hoặc phiên bản không tương thích, dừng và giữ app đang cài. Nếu tiến trình bị tắt giữa lúc offline, chạy lại bằng ResumeDirectory để khôi phục thiết lập từ checkpoint.
- Nếu APK instrumentation cũ, script chỉ đóng gói lại APK test Member Integration Emulator. Suite này chạy trên một AVD với backend demo. Nó không xác nhận Calendar hoặc Intake sync của APK pilot. Unit test, build và Rules Emulator đã đạt được dùng lại.

## Một lượt pilot

Chọn một ngày thử có nhật ký trống để script đọc đúng một ngày của lịch và nhật ký, cộng với mục tiêu kcal của UID được xác nhận. Firebase CLI cần quyền đọc các path đó. Để chạy ca chống trùng, tạo đúng một món có thể ghi từ thực đơn rồi ghi cùng món ở hai AVD. Giữ mục đó đến khi script chụp mốc online. Mục tiêu thử là **2197 kcal**. Migration có thể cần đối chiếu ngày khác. Báo cáo dùng dấu vân tay để so sánh bản ghi giữa các mốc trong cùng lần chạy. UID, writeId gốc, tên món và nội dung nhật ký không được lưu.

| Nhóm | Quan sát cần ghi nhận |
|---|---|
| Migration | Xác nhận có fixture Calendar cũ và file intake cũ trên A trước khi thử. Mở đúng tuần hoặc ngày trên B để đối chiếu. Nếu thiếu fixture, ghi **NOT RUN** riêng cho từng loại. Kiểm tra lịch tuần cũ không xuất hiện lặp sang ngày mới. |
| Lịch thực đơn | Tạo hai đợt khác nhu cầu, để ngày trống giữa chúng, thử giữ và thay phần trùng. Thêm, đổi, xóa món và khoảng ngày trên A rồi mở đúng tuần trên B. Hai máy sửa cùng bữa, kiểm tra phiên bản đã đồng bộ và lựa chọn local. Xóa một món, sau đó gửi sửa cũ từ máy còn offline để kiểm tra tombstone. |
| Nhật ký | Đối chiếu ca hai máy ghi cùng món với `pilot-single-planned-intake`. Chỉnh khẩu phần, thêm hai món cùng bữa, dùng dấu cộng bữa sáng/trưa/tối/phụ và quan sát kcal/macro. Đổi món trong thực đơn và so snapshot cũ. Sau mốc online, xóa mục đã ghi, xem gợi ý xuất hiện, ghi lại rồi kiểm tra bản cũ giữ tombstone. |
| Offline và UID | Tại nhắc lệnh offline của từng AVD, thêm hoặc sửa mục thử rồi force-stop theo script. Kiểm tra mục còn khi mở lại. Nối mạng và so sánh máy kia. Đổi sang UID thử thứ hai khi một thao tác chờ gửi thuộc UID đầu. Xác nhận dữ liệu và thao tác chờ không hiện trên UID thứ hai. Đăng nhập lại UID đầu để kiểm tra phục hồi. |
| Media | Cuộn thư viện thực phẩm, món và bài tập. Mở asset chưa cache, rồi mở lại trong cùng phiên. Khi script khởi động lại offline, mở đúng ảnh cũ rồi thử ảnh chưa tải. Các mốc log phân biệt network ready, memory hit, offline disk hit và offline disk miss có fallback. |
| Member | Dùng hai UID thử để kiểm tra hồ sơ và lịch đang áp dụng. Làm một buổi tập thử, xem hướng dẫn set/rep, draft trước/sau mở lại, kết thúc và đối chiếu lịch sử/tiến độ. Kiểm tra draft trên máy tạo và lần hoàn thành đã gửi trên máy kia. |

Script lấy mẫu PSS/RSS, frame và jank tích lũy, log framestats, khoảng NETWORK START → RECEIVED ứng với asset/width, và sự kiện crash/ANR trong cửa sổ. Thời gian HTTP chưa bao gồm mọi chi phí giải mã hoặc hiển thị. So sánh các mẫu cùng AVD và cùng thao tác. Kết quả chỉ mô tả môi trường Emulator.

Các ca guided còn thiếu đối chiếu, lịch sử trên production, kiểm tra listener trên backend và migration không có fixture được ghi **NOT RUN** cho tới khi có bằng chứng riêng. Giữ sync tắt mặc định đến khi các ca bắt buộc đạt.
