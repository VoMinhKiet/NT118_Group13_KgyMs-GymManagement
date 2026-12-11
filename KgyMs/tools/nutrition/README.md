# Dữ liệu USDA của KgyMs

`foods.json` chỉ lưu danh sách nguyên liệu đã chọn. Công cụ lấy nhãn gốc, ID, năng lượng, macro và vi chất trực tiếp từ `food.csv`, `food_nutrient.csv` và `nutrient.csv`. Tệp được đóng gói trong APK là `UsdaNutritionFoods.kt`.

## Tái lập dữ liệu

Từ thư mục `KgyMs` chạy Node với thư mục mẹ chứa `Foundation-2026` và `SR-Legacy-2018`. Các thư mục dữ liệu nằm ngoài Git.

```cmd
node tools/nutrition/import-usda.mjs "C:\Users\ADMIN\Desktop\KgyMs-Nutrition-Data" --check
node --test tools/nutrition/import-usda.test.mjs
```

Dùng `--write` thay cho `--check` khi cần tạo lại source. Nguồn là bản CSV **Foundation Foods 10/2026** và **SR Legacy 04/2018**. Các bản ghi SR Legacy trong FDC mang ngày công bố 2019-04-01. [USDA FoodData Central Downloads](https://fdc.nal.usda.gov/download-datasets/)

## Cách chọn và tính

- Mỗi dòng dùng duy nhất một ID USDA, một trạng thái chế biến và dữ liệu trên 100 g phần ăn được. Ứng dụng ưu tiên năng lượng FDC 1008 nếu có, sau đó đến Atwater theo thực phẩm 2048 và Atwater tổng quát 2047.
- Chuối chín dùng bản ghi Foundation 1105314. ID danh mục cũ `fdc:173944` được giữ để ảnh và mục nhật ký đã ghi vẫn tham chiếu đúng nội dung. Mã nguồn thực tế đi cùng giá trị USDA trong model.
- Chọn bản ghi SR Legacy khi Foundation khác giống hoặc trạng thái chế biến, thiếu macro, hoặc thiếu chất xơ, đường hay natri mà bản ghi SR Legacy tương ứng có sẵn. Ví dụ sữa chua Foundation 2259793 thiếu chất xơ, xà lách lá xanh Foundation 2346391 thiếu đường và chất xơ.
- Giá trị một khẩu phần là tổng các số liệu nguyên liệu nhân theo khối lượng, chia cho số khẩu phần. Công thức là ước tính theo nguyên liệu mẫu. Lượng nước nấu không được dùng để quy đổi thành 100 g thành phẩm. Hướng dẫn nhiệt độ nấu theo bảng an toàn thực phẩm. [FoodSafety.gov](https://www.foodsafety.gov/food-safety-charts/safe-minimum-internal-temperatures)
- Ô trống được giữ là thiếu dữ liệu. Một vi chất của cả món chỉ có tổng khi mọi nguyên liệu định lượng đều có số liệu đó. Snapshot nhật ký giữ nguyên các giá trị đã ghi.
- Có 59 nguyên liệu được trích xuất. Thư viện hiển thị 47 nguyên liệu có nhóm và ảnh, cùng 31 món ăn. Các nguyên liệu chỉ dùng cho công thức vẫn có FDC ID trong source, chưa xuất hiện trong thư viện.
- 25 ảnh mới do ImageGen tạo được đóng gói dưới dạng JPEG 640 × 480 để dùng khi ngoại tuyến. `m2-photo-manifest.json` định danh ảnh theo ID catalog, chỉ rõ file đã tối ưu và public ID dự kiến tại thư mục `nutrition/` của Cloudinary. Các đường dẫn file tương đối so với gốc repository. Tệp này chuẩn bị cho lượt upload có kiểm soát ở mốc 3.
