# Kịch bản Demo Hoàn chỉnh — SmartHR TalentMatch (Ngành IT)

Tài liệu này chứa **dữ liệu đăng ký tài khoản**, **4 tin tuyển dụng mẫu (theo cấu trúc `job.pdf`)**, **hồ sơ CV ứng viên** (kèm file PDF tạo sẵn tại [`info/Nguyen_Bao_Linh_CV.pdf`](info/Nguyen_Bao_Linh_CV.pdf)), và **kịch bản quay video từng bước** để trình diễn trọn vẹn mọi tính năng của hệ thống.

> **Cơ chế AI Matching đã tính toán sẵn trong bộ dữ liệu này (điểm số phân tầng thực tế, không bị 100% giả tạo):**
> - **Job 1 (PASS #1 — Khớp cao nhất, ~80–88%):** Đủ toàn bộ kỹ năng **Bắt buộc (`MUST`)**, khớp phần lớn kỹ năng **Yêu cầu (`REQUIRED`)**, chỉ thiếu 1 kỹ năng phụ (`Redis`) nên điểm cao nhất nhưng vẫn thực tế.
> - **Job 2 (PASS #2 — Khớp khá, ~68–76%):** Đủ kỹ năng **Bắt buộc (`MUST`)** nhưng thiếu 2 kỹ năng **Yêu cầu (`REQUIRED`)** (`TypeScript`, `Unit Test`), tạo sự chênh lệch rõ ràng giữa Top 1 và Top 2.
> - **Job 3 & Job 4 (KHÔNG PASS):** Bị loại bởi luật cứng `MUST` skill & số năm kinh nghiệm — chứng minh bộ lọc thông minh của AI không gợi ý nhầm ứng viên trái chuyên môn.

---

## 1. Chuẩn bị trước khi bấm quay

1. **Khởi động toàn bộ hệ thống:**
   ```powershell
   docker compose --env-file .env up -d --build --remove-orphans
   ```
   Và chạy frontend ở terminal khác:
   ```powershell
   cd frontend
   npm install
   npm run dev -- --port 5173
   ```
2. **Mở sẵn 2 cửa sổ trình duyệt cạnh nhau:**
   - **Cửa sổ 1 (Chrome/Edge thường):** Dùng cho **Admin** (đoạn đầu) và **HR** (đoạn sau).
   - **Cửa sổ 2 (Ẩn danh / Profile khác):** Dùng cho **Ứng viên** — giúp quay trực tiếp cảnh **thông báo realtime (WebSocket)** nhảy chuông ngay lập tức ở cửa sổ còn lại.
3. **Tài khoản Admin có sẵn (từ `.env`):**
   - Email: `admin@smarthr.local`
   - Mật khẩu: giá trị `SMARTHR_ADMIN_PASSWORD` trong `.env`.

---

## 2. Dữ liệu đăng ký 2 tài khoản mới (IT)

*(Đã kiểm tra không trùng với các tài khoản trong [`info/seed_accounts.md`](info/seed_accounts.md), mật khẩu thỏa mãn chính sách Keycloak: 8–128 ký tự, gồm chữ và số).*

### 2.1. Tài khoản Nhà tuyển dụng (`HR`)
- **Chọn vai trò:** `Tôi là nhà tuyển dụng`
- **Tên đăng nhập (`userName`):** `hr_techdemo`
- **Email:** `hr_techdemo@smarthr.local`
- **Mật khẩu:** `SmartHR@123`
- **Họ và tên:** `Nguyễn Minh Tuấn`
- **Giới tính:** `Nam`
- **Ngày sinh:** `1992-05-18`

### 2.2. Tài khoản Ứng viên (`USER`)
- **Chọn vai trò:** `Tôi là ứng viên`
- **Tên đăng nhập (`userName`):** `user_itdemo`
- **Email:** `user_itdemo@smarthr.local`
- **Mật khẩu:** `SmartHR@123`
- **Họ và tên:** `Nguyễn Bảo Linh`
- **Giới tính:** `Nữ`
- **Ngày sinh:** `2001-08-22`

---

## 3. Dữ liệu 4 Job do HR `Nguyễn Minh Tuấn` tạo (theo mẫu `job.pdf`)

### Job 1 — PASS #1 (Khớp cao nhất ~80–88%: Backend Java / Spring Boot)
- **Tên công ty:** `VNG Cloud`
- **Tiêu đề:** `Lập trình viên Backend Java / Spring Boot (Junior)`
- **Cấp bậc:** `Junior` | **Loại hình:** `Toàn thời gian` | **Hình thức:** `Tại văn phòng`
- **Ngành nghề:** `Software Development` (thuộc `Information Technology`)
- **Địa điểm:** `Quận 7, Hồ Chí Minh` *(hoặc TP. Hồ Chí Minh)*
- **Mức lương (triệu):** `12` – `18` | **Kinh nghiệm tối thiểu:** `1` năm
- **Hạn nộp:** `2027-02-28 23:59`
- **Kỹ năng:**
  - `Java` — **Bắt buộc** (`MUST`) *(CV có)*
  - `Spring Boot` — **Bắt buộc** (`MUST`) *(CV có)*
  - `SQL` — **Yêu cầu** (`REQUIRED`) *(CV có)*
  - `Docker` — **Yêu cầu** (`REQUIRED`) *(CV có)*
  - `Redis` — **Yêu cầu** (`REQUIRED`) *(CV thiếu -> giúp điểm không bị 100%, hiển thị thiếu `Redis`)*
  - `Git` — **Điểm cộng** (`BONUS`) *(CV có)*
  - `Kafka` — **Điểm cộng** (`BONUS`) *(CV thiếu)*
- **Mô tả công việc (copy dán vào form):**
  ```text
  1. Mô tả công việc (Responsibilities)
  Tham gia thiết kế, phát triển và tối ưu các RESTful API và microservices cho nền tảng Cloud Portal bằng Java 21 / Spring Boot 3.
  Thiết kế cơ sở dữ liệu PostgreSQL, viết unit test (JUnit 5) và tham gia review code hằng ngày.
  Đóng gói và triển khai dịch vụ qua Docker container trong quy trình CI/CD.

  2. Yêu cầu ứng viên (Requirements)
  Có tối thiểu 1 năm kinh nghiệm làm việc với Java và Spring Boot.
  Nắm vững SQL, thiết kế RESTful API, Git và có kiến thức về Docker.
  Tư duy giải quyết vấn đề tốt, chủ động học hỏi công nghệ mới.

  3. Quyền lợi (Benefits)
  Thu nhập 12 - 18 triệu/tháng + thưởng hiệu suất và tháng lương thứ 13.
  Bảo hiểm sức khỏe cao cấp, hỗ trợ ăn trưa, gửi xe miễn phí.
  Môi trường kỹ thuật chuyên sâu, có cơ hội làm việc với hệ thống chịu tải cao.

  4. Thời gian và địa điểm làm việc
  Vị trí: Lập trình viên Backend Java / Spring Boot (Junior) tại VNG Cloud.
  Thời gian làm việc: Thứ 2 - Thứ 6 (08:30 - 17:30).
  Địa điểm: Quận 7, TP. Hồ Chí Minh.
  ```

---

### Job 2 — PASS #2 (Khớp khá ~68–76%: Thực tập sinh Phát triển Phần mềm — sát mẫu `job.pdf`)
- **Tên công ty:** `VNG Cloud`
- **Tiêu đề:** `Thực tập sinh Phát triển Phần mềm (Software Engineer Intern)`
- **Cấp bậc:** `Internship` | **Loại hình:** `Thực tập` | **Hình thức:** `Tại văn phòng`
- **Ngành nghề:** `Software Development`
- **Địa điểm:** `Quận 7, Hồ Chí Minh`
- **Mức lương (triệu):** `6` – `10` | **Kinh nghiệm tối thiểu:** `0` năm
- **Hạn nộp:** `2027-02-28 23:59`
- **Kỹ năng:**
  - `Java` — **Bắt buộc** (`MUST`) *(CV có)*
  - `React` — **Bắt buộc** (`MUST`) *(CV có)*
  - `SQL` — **Yêu cầu** (`REQUIRED`) *(CV có)*
  - `Git` — **Yêu cầu** (`REQUIRED`) *(CV có)*
  - `TypeScript` — **Yêu cầu** (`REQUIRED`) *(CV thiếu -> tạo độ chênh điểm rõ rệt với Job 1)*
  - `Unit Test` — **Yêu cầu** (`REQUIRED`) *(CV thiếu)*
  - `Docker` — **Điểm cộng** (`BONUS`) *(CV có)*
  - `CI/CD` — **Điểm cộng** (`BONUS`) *(CV thiếu)*
- **Mô tả công việc:**
  ```text
  1. Mô tả công việc (Responsibilities)
  Tham gia phát triển các tính năng thực tế trên nền tảng Cloud Portal dưới sự hướng dẫn của Senior Engineer.
  Viết code sạch, viết unit test và tham gia quy trình review code hàng ngày.
  Tìm hiểu kiến trúc Cloud, container và CI/CD.

  2. Yêu cầu ứng viên (Requirements)
  Sinh viên năm cuối hoặc mới tốt nghiệp ngành CNTT, Kỹ thuật Phần mềm.
  Nắm vững cấu trúc dữ liệu, giải thuật và ngôn ngữ lập trình Java, ReactJS.
  Ham học hỏi, tư duy logic tốt.

  3. Quyền lợi (Benefits)
  Trợ cấp thực tập 6 - 10 triệu/tháng + hỗ trợ ăn trưa, gửi xe.
  Cơ hội trở thành Fresher chính thức với mức lương hấp dẫn.
  Trải nghiệm văn hóa làm việc tại VNG Campus.

  4. Thời gian và địa điểm làm việc
  Vị trí: Thực tập sinh Phát triển Phần mềm (Software Engineer Intern) tại VNG Cloud.
  Thời gian làm việc: Thứ 2 - Thứ 6 (08:30 - 17:30).
  Địa điểm: Quận 7, TP. Hồ Chí Minh.
  ```

---

### Job 3 — KHÔNG PASS #1 (Trái mảng Mobile Flutter, yêu cầu 2 năm)
- **Tên công ty:** `VNG Cloud`
- **Tiêu đề:** `Lập trình viên Mobile Flutter (Middle)`
- **Cấp bậc:** `Middle` | **Loại hình:** `Toàn thời gian` | **Hình thức:** `Hybrid`
- **Ngành nghề:** `Software Development`
- **Địa điểm:** `Quận 7, Hồ Chí Minh`
- **Mức lương (triệu):** `22` – `32` | **Kinh nghiệm tối thiểu:** `2` năm
- **Hạn nộp:** `2027-02-28 23:59`
- **Kỹ năng:**
  - `Flutter` — **Bắt buộc** (`MUST`)
  - `Dart` — **Bắt buộc** (`MUST`)
  - `Firebase` — **Yêu cầu** (`REQUIRED`)
  - `Git` — **Yêu cầu** (`REQUIRED`)
- **Mô tả công việc:**
  ```text
  1. Mô tả công việc (Responsibilities)
  Phát triển và tối ưu ứng dụng di động đa nền tảng (iOS/Android) bằng Flutter & Dart.
  Tích hợp RESTful API, WebSocket và thông báo đẩy qua Firebase.
  Phối hợp với team UI/UX và Backend để đảm bảo hiệu năng ứng dụng mượt mà.

  2. Yêu cầu ứng viên (Requirements)
  Tối thiểu 2 năm kinh nghiệm phát triển ứng dụng Flutter/Dart.
  Hiểu rõ State Management (Bloc/Riverpod), tối ưu bộ nhớ và build release lên App Store / Google Play.

  3. Quyền lợi (Benefits)
  Lương 22 - 32 triệu/tháng, review lương 2 lần/năm.
  Chế độ làm việc Hybrid linh hoạt, cấp MacBook Pro làm việc.

  4. Thời gian và địa điểm làm việc
  Vị trí: Lập trình viên Mobile Flutter (Middle) tại VNG Cloud.
  Thời gian làm việc: Thứ 2 - Thứ 6 (08:30 - 17:30).
  Địa điểm: Quận 7, TP. Hồ Chí Minh.
  ```

---

### Job 4 — KHÔNG PASS #2 (Trái mảng DevOps Senior, yêu cầu 3 năm)
- **Tên công ty:** `VNG Cloud`
- **Tiêu đề:** `Kỹ sư DevOps / Cloud Infrastructure (Senior)`
- **Cấp bậc:** `Senior` | **Loại hình:** `Toàn thời gian` | **Hình thức:** `Từ xa`
- **Ngành nghề:** `Information Technology`
- **Địa điểm:** `Hà Nội` *(hoặc TP. Hồ Chí Minh)*
- **Mức lương (triệu):** `35` – `50` | **Kinh nghiệm tối thiểu:** `3` năm
- **Hạn nộp:** `2027-02-28 23:59`
- **Kỹ năng:**
  - `Kubernetes` — **Bắt buộc** (`MUST`)
  - `Terraform` — **Bắt buộc** (`MUST`)
  - `AWS` — **Yêu cầu** (`REQUIRED`)
  - `Python` — **Yêu cầu** (`REQUIRED`)
- **Mô tả công việc:**
  ```text
  1. Mô tả công việc (Responsibilities)
  Thiết kế, vận hành và tự động hóa hạ tầng Cloud trên AWS bằng Terraform và Kubernetes (EKS).
  Xây dựng pipeline CI/CD, hệ thống giám sát Prometheus/Grafana và đảm bảo SLA 99.95%.

  2. Yêu cầu ứng viên (Requirements)
  Tối thiểu 3 năm kinh nghiệm ở vị trí DevOps / SRE.
  Thành thạo Kubernetes, Terraform, AWS và viết script tự động hóa bằng Python/Bash.

  3. Quyền lợi (Benefits)
  Mức lương 35 - 50 triệu/tháng, làm việc Remote linh hoạt.
  Hỗ trợ chi phí thi các chứng chỉ AWS / CKA.

  4. Thời gian và địa điểm làm việc
  Vị trí: Kỹ sư DevOps / Cloud Infrastructure (Senior) tại VNG Cloud.
  Thời gian làm việc: Thứ 2 - Thứ 6 (08:30 - 17:30).
  Địa điểm: Làm việc từ xa (Remote).
  ```

---

## 4. Thông tin Hồ sơ CV của Ứng viên `Nguyễn Bảo Linh` (`/me/cv`)

File CV PDF đã tạo sẵn để upload: **[`info/Nguyen_Bao_Linh_CV.pdf`](info/Nguyen_Bao_Linh_CV.pdf)**

Điền vào form **Hồ sơ CV** tại `/me/cv`:
- **Vị trí mong muốn:** Chọn vị trí thuộc nhóm Software / Backend Developer (ví dụ `Backend Developer` hoặc `Software Engineer`)
- **Địa điểm làm việc:** `Quận 7, Hồ Chí Minh` *(chọn khớp với Job 1 & Job 2)*
- **Cho phép nhà tuyển dụng tìm thấy (`searchable`):** **BẬT (Tick chọn)** — *bắt buộc phải bật để HR thấy ở `/hr/jobs/:id/matches`*
- **Trình độ học vấn:** `Tốt nghiệp đại học`
- **Chi tiết học vấn:** `Cử nhân Kỹ thuật Phần mềm — Đại học Công nghệ Thông tin (UIT), ĐHQG TP.HCM (GPA: 3.45/4.0)`
- **Giới thiệu bản thân:**
  ```text
  Kỹ sư phần mềm với 1 năm kinh nghiệm thực tế phát triển ứng dụng web theo kiến trúc Backend Java (Spring Boot) và Frontend React. Nắm vững cấu trúc dữ liệu, giải thuật, thiết kế RESTful API, cơ sở dữ liệu SQL và đóng gói ứng dụng bằng Docker. Mong muốn tham gia phát triển các hệ thống Cloud và sản phẩm quy mô lớn tại môi trường chuyên nghiệp.
  ```
- **Kỹ năng & Số năm kinh nghiệm:**
  - `Java` — `1` năm
  - `Spring Boot` — `1` năm
  - `React` — `1` năm
  - `SQL` — `1` năm
  - `Docker` — `1` năm
  - `Git` — `1` năm
- **File CV đính kèm:** Upload file `info/Nguyen_Bao_Linh_CV.pdf`.

---

## 5. Kịch bản quay Video Demo chi tiết (Từng cảnh quay)

### Cảnh 1: Trải nghiệm Khách vãng lai & Đăng ký tài khoản (0:00 – 1:15)
1. Mở trang chủ `http://localhost:5173`, lướt qua giao diện và vào `/jobs`.
2. Demo **Tìm kiếm & Lọc**: gõ từ khóa, chọn bộ lọc ngành nghề / địa điểm / mức lương, thử đổi sắp xếp.
3. Vào `/register` (Cửa sổ 1): đăng ký tài khoản **HR** `hr_techdemo@smarthr.local` (Mục 2.1). Nhấn mạnh thông báo: *"Tài khoản nhà tuyển dụng cần quản trị viên duyệt trước khi đăng tin"*.
4. Sang Cửa sổ 2 (Ẩn danh), vào `/register`: đăng ký tài khoản **Ứng viên** `user_itdemo@smarthr.local` (Mục 2.2).

### Cảnh 2: Quản trị viên (`ADMIN`) duyệt HR & quản lý danh mục (1:15 – 2:15)
1. Tại Cửa sổ 1, đăng nhập `admin@smarthr.local`.
2. Vào `/admin/users`, demo tìm kiếm/lọc user, sau đó vào mục **"Nhà tuyển dụng chờ duyệt"** -> bấm **Duyệt** cho `hr_techdemo`.
3. Ghé nhanh `/admin/positions` để show tính năng thêm/sửa/xóa danh mục vị trí mong muốn.
4. Đăng xuất Admin.

### Cảnh 3: Nhà tuyển dụng (`HR`) đăng 4 Job (2:15 – 3:45)
1. Tại Cửa sổ 1, đăng nhập HR `hr_techdemo@smarthr.local` / `SmartHR@123`.
2. Vào `/hr/jobs/new`, tạo lần lượt **4 Job** ở Mục 3 (có thể cắt ghép nhanh đoạn nhập liệu Job 2, 3, 4 để video gọn).
3. Mở trang `/hr/jobs` cho thấy đủ 4 tin đang ở trạng thái **Đang tuyển** (`OPEN`).
   *(Ghi chú: 4 event `job.events` đã tự động đẩy qua Kafka để `ai-matching` vector hóa và lưu vào Qdrant).*

### Cảnh 4: Ứng viên (`USER`) tạo CV, Upload PDF & Xem AI Gợi ý việc làm (3:45 – 5:15)
1. Tại Cửa sổ 2, đăng nhập `user_itdemo@smarthr.local` / `SmartHR@123`.
2. Vào `/me` (Dashboard) show trạng thái ban đầu (0 đơn, độ hoàn thiện hồ sơ thấp).
3. Vào `/me/cv`: điền đầy đủ thông tin ở Mục 4, **upload file `info/Nguyen_Bao_Linh_CV.pdf`**, và **BẬT "Cho phép nhà tuyển dụng tìm thấy"** -> bấm Lưu.
4. Quay lại `/me` cho thấy chỉ số **Độ hoàn thiện hồ sơ** đã được cập nhật đầy đủ.
5. Đợi ~3–5 giây để Kafka -> `ai-matching` index CV vào Qdrant, sau đó vào `/me/recommendations`:
   - **Điểm nhấn AI:** Chỉ ra rằng hệ thống gợi ý đúng **Job 1 (Backend Java/Spring Boot — điểm cao nhất, ~80–88%, chỉ thiếu `Redis`)** và **Job 2 (Software Engineer Intern — điểm thấp hơn, ~68–76%, thiếu `TypeScript`, `Unit Test`)**, trong khi **Job 3 (Flutter)** và **Job 4 (DevOps)** không bị gợi ý nhầm!

### Cảnh 5: HR dùng AI Reverse Matching & Mời ứng tuyển Realtime (5:15 – 6:30)
1. Quay lại Cửa sổ 1 (HR), vào `/hr/jobs`:
   - Mở **"Ứng viên phù hợp"** (`/hr/jobs/:id/matches`) của **Job 1**: thấy **Nguyễn Bảo Linh** xuất hiện ở top đầu với điểm match cao và giải thích chi tiết từ AI.
   - Mở thử **"Ứng viên phù hợp"** của **Job 3 (Flutter)** hoặc **Job 4 (DevOps)**: không thấy Nguyễn Bảo Linh (do bị lọc bởi kỹ năng `MUST`).
2. Quay lại `/hr/jobs/:id/matches` của **Job 1**, bấm **Mời ứng tuyển** cho Nguyễn Bảo Linh, nhập lời nhắn: *"Chào Linh, hồ sơ Java/Spring Boot của bạn rất phù hợp với team Cloud Portal. Mời bạn ứng tuyển để trao đổi thêm!"* -> Bấm gửi.
3. **Quay cận cảnh Cửa sổ 2 (Ứng viên):** Chuông thông báo WebSocket nhảy số ngay lập tức!

### Cảnh 6: Tương tác 2 chiều, Rút/Nộp lại đơn & HR Xử lý hồ sơ (6:30 – 8:00)
1. Tại Cửa sổ 2 (Ứng viên):
   - Bấm chuông thông báo -> vào `/me/invitations` -> bấm **Đồng ý ứng tuyển** cho **Job 1** (hệ thống tự tạo đơn ứng tuyển bằng file `Nguyen_Bao_Linh_CV.pdf`).
   - Vào `/jobs`, tìm **Job 2 (Software Engineer Intern)** -> bấm **Ứng tuyển** trực tiếp.
   - Vào `/me/applications` -> thử bấm **Rút đơn** Job 2, sau đó bấm **Nộp lại** để demo đầy đủ luồng trạng thái.
   - **Chỉ ra chuông thông báo nhảy realtime bên Cửa sổ 1 (HR)** mỗi khi có đơn mới / rút đơn.
2. Tại Cửa sổ 1 (HR):
   - Bấm chuông thông báo hoặc vào `/hr/jobs/:id/applicants` của **Job 1**.
   - Lọc theo trạng thái, bấm **Xem CV** (mở file PDF từ MinIO qua presigned URL).
   - Đổi trạng thái đơn của Nguyễn Bảo Linh sang **Đang xem xét** / **Phù hợp**.
   - **Chỉ ra chuông thông báo nhảy realtime bên Cửa sổ 2 (Ứng viên)** báo trạng thái đơn đã thay đổi.
3. Mở `/notifications` demo nút **Đánh dấu đã đọc tất cả**.

### Cảnh 7 (Tùy chọn — 30s cuối): Show kiến trúc Microservices hậu trường
- Lướt nhanh **Kafka UI** (`http://localhost:8090`), **MinIO Console** (`http://localhost:9001` — bucket `cv-files`), và **Swagger AI Matching** (`http://localhost:8083/docs`) để chốt video ấn tượng.
