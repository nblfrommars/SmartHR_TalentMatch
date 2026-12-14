# Danh sách 30 tài khoản mẫu để Feed dữ liệu (12 HR + 18 User)

Bộ tài khoản được chia đều cho **6 lĩnh vực gốc** (`E, F, H, I, M, M`) theo danh mục `industries` trong hệ thống:
1. **E** — `Education` (`education`)
2. **F** — `Finance & Banking` (`finance`)
3. **H** — `Healthcare` (`healthcare`)
4. **I** — `Information Technology` (`it`)
5. **M** — `Manufacturing` (`manufacturing`)
6. **M** — `Marketing & Sales` (`marketing`)

> **Thông tin chung khi đăng ký trên `/register` hoặc `POST /api/v1/users/register`:**
> - **Đăng nhập bằng:** **Email** trong bảng + mật khẩu dùng chung `SmartHR@123` *(đáp ứng quy tắc Keycloak: 8–128 ký tự, có chữ và số, không trùng username/email)*.
> - **Lưu ý cho HR:** Sau khi đăng ký với vai trò `Tôi là nhà tuyển dụng` (`HR`), cần đăng nhập tài khoản **ADMIN** vào `/admin/users` bấm **Duyệt** thì các HR mới đăng tin được.
> - **Lưu ý Rate Limit:** API Gateway giới hạn đăng ký theo IP (~3–5 lượt/phút trên `/api/v1/users/register`). Nếu feed hàng loạt qua script, nên giãn cách mỗi request hoặc chạy qua script có delay.

---

## 1. Danh sách 12 tài khoản Nhà tuyển dụng (`role = HR`)

| STT | Lĩnh vực | Email | Mật khẩu | Họ và tên | Giới tính (`gender`) | Ngày sinh (`dob`) | Vai trò |
| :-: | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | Education | `hr_education1@smarthr.local` | `SmartHR@123` | Nguyễn Thị Minh Anh | Nữ (`FEMALE`) | `1991-03-14` | `HR` |
| 2 | Education | `hr_education2@smarthr.local` | `SmartHR@123` | Trần Đức Hoàng | Nam (`MALE`) | `1989-07-22` | `HR` |
| 3 | Finance & Banking | `hr_finance1@smarthr.local` | `SmartHR@123` | Lê Thu Hương | Nữ (`FEMALE`) | `1990-11-05` | `HR` |
| 4 | Finance & Banking | `hr_finance2@smarthr.local` | `SmartHR@123` | Phạm Quang Minh | Nam (`MALE`) | `1988-02-19` | `HR` |
| 5 | Healthcare | `hr_healthcare1@smarthr.local` | `SmartHR@123` | Vũ Ngọc Lan | Nữ (`FEMALE`) | `1992-05-28` | `HR` |
| 6 | Healthcare | `hr_healthcare2@smarthr.local` | `SmartHR@123` | Đặng Quốc Trung | Nam (`MALE`) | `1993-09-10` | `HR` |
| 7 | Information Technology | `hr_it1@smarthr.local` | `SmartHR@123` | Bùi Tuấn Kiệt | Nam (`MALE`) | `1991-12-03` | `HR` |
| 8 | Information Technology | `hr_it2@smarthr.local` | `SmartHR@123` | Hoàng Phương Thảo | Nữ (`FEMALE`) | `1994-04-17` | `HR` |
| 9 | Manufacturing | `hr_manufacturing1@smarthr.local` | `SmartHR@123` | Đỗ Văn Hùng | Nam (`MALE`) | `1987-08-25` | `HR` |
| 10 | Manufacturing | `hr_manufacturing2@smarthr.local` | `SmartHR@123` | Ngô Thanh Hà | Nữ (`FEMALE`) | `1992-01-30` | `HR` |
| 11 | Marketing & Sales | `hr_marketing1@smarthr.local` | `SmartHR@123` | Phan Khánh Linh | Nữ (`FEMALE`) | `1995-06-12` | `HR` |
| 12 | Marketing & Sales | `hr_marketing2@smarthr.local` | `SmartHR@123` | Trịnh Bảo Long | Nam (`MALE`) | `1993-10-08` | `HR` |

---

## 2. Danh sách 18 tài khoản Ứng viên (`role = USER`)

| STT | Lĩnh vực | Email | Mật khẩu | Họ và tên | Giới tính (`gender`) | Ngày sinh (`dob`) | Vai trò |
| :-: | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | Education | `user_education1@smarthr.local` | `SmartHR@123` | Nguyễn Hải Yến | Nữ (`FEMALE`) | `1998-04-11` | `USER` |
| 2 | Education | `user_education2@smarthr.local` | `SmartHR@123` | Lê Thành Đạt | Nam (`MALE`) | `1997-09-19` | `USER` |
| 3 | Education | `user_education3@smarthr.local` | `SmartHR@123` | Trần Mai Chi | Nữ (`FEMALE`) | `2000-01-24` | `USER` |
| 4 | Finance & Banking | `user_finance1@smarthr.local` | `SmartHR@123` | Phạm Gia Huy | Nam (`MALE`) | `1996-05-07` | `USER` |
| 5 | Finance & Banking | `user_finance2@smarthr.local` | `SmartHR@123` | Vũ Quỳnh Trang | Nữ (`FEMALE`) | `1999-12-15` | `USER` |
| 6 | Finance & Banking | `user_finance3@smarthr.local` | `SmartHR@123` | Đặng Nhật Nam | Nam (`MALE`) | `2001-03-29` | `USER` |
| 7 | Healthcare | `user_healthcare1@smarthr.local` | `SmartHR@123` | Hoàng Bích Ngọc | Nữ (`FEMALE`) | `1995-07-04` | `USER` |
| 8 | Healthcare | `user_healthcare2@smarthr.local` | `SmartHR@123` | Bùi Hữu Phước | Nam (`MALE`) | `1998-10-16` | `USER` |
| 9 | Healthcare | `user_healthcare3@smarthr.local` | `SmartHR@123` | Ngô Bảo Trâm | Nữ (`FEMALE`) | `2002-02-08` | `USER` |
| 10 | Information Technology | `user_it1@smarthr.local` | `SmartHR@123` | Trần Quốc Bảo | Nam (`MALE`) | `1997-06-21` | `USER` |
| 11 | Information Technology | `user_it2@smarthr.local` | `SmartHR@123` | Nguyễn Ngọc Mai | Nữ (`FEMALE`) | `2000-08-13` | `USER` |
| 12 | Information Technology | `user_it3@smarthr.local` | `SmartHR@123` | Đỗ Minh Khôi | Nam (`MALE`) | `1999-11-27` | `USER` |
| 13 | Manufacturing | `user_manufacturing1@smarthr.local` | `SmartHR@123` | Lý Văn Toàn | Nam (`MALE`) | `1996-01-18` | `USER` |
| 14 | Manufacturing | `user_manufacturing2@smarthr.local` | `SmartHR@123` | Trương Mỹ Duyên | Nữ (`FEMALE`) | `1998-05-30` | `USER` |
| 15 | Manufacturing | `user_manufacturing3@smarthr.local` | `SmartHR@123` | Võ Tấn Phát | Nam (`MALE`) | `2001-09-02` | `USER` |
| 16 | Marketing & Sales | `user_marketing1@smarthr.local` | `SmartHR@123` | Phan Thùy Dương | Nữ (`FEMALE`) | `1999-03-14` | `USER` |
| 17 | Marketing & Sales | `user_marketing2@smarthr.local` | `SmartHR@123` | Trịnh Hoàng Việt | Nam (`MALE`) | `1997-12-09` | `USER` |
| 18 | Marketing & Sales | `user_marketing3@smarthr.local` | `SmartHR@123` | Dương Thảo Vy | Nữ (`FEMALE`) | `2002-07-23` | `USER` |

---

## 3. Payload JSON chuẩn cho API `POST /api/v1/users/register` (dùng feed tự động)

```json
[
  { "userName": "hr_education1", "email": "hr_education1@smarthr.local", "password": "SmartHR@123", "fullName": "Nguyễn Thị Minh Anh", "gender": "FEMALE", "dob": "1991-03-14", "role": "HR" },
  { "userName": "hr_education2", "email": "hr_education2@smarthr.local", "password": "SmartHR@123", "fullName": "Trần Đức Hoàng", "gender": "MALE", "dob": "1989-07-22", "role": "HR" },
  { "userName": "hr_finance1", "email": "hr_finance1@smarthr.local", "password": "SmartHR@123", "fullName": "Lê Thu Hương", "gender": "FEMALE", "dob": "1990-11-05", "role": "HR" },
  { "userName": "hr_finance2", "email": "hr_finance2@smarthr.local", "password": "SmartHR@123", "fullName": "Phạm Quang Minh", "gender": "MALE", "dob": "1988-02-19", "role": "HR" },
  { "userName": "hr_healthcare1", "email": "hr_healthcare1@smarthr.local", "password": "SmartHR@123", "fullName": "Vũ Ngọc Lan", "gender": "FEMALE", "dob": "1992-05-28", "role": "HR" },
  { "userName": "hr_healthcare2", "email": "hr_healthcare2@smarthr.local", "password": "SmartHR@123", "fullName": "Đặng Quốc Trung", "gender": "MALE", "dob": "1993-09-10", "role": "HR" },
  { "userName": "hr_it1", "email": "hr_it1@smarthr.local", "password": "SmartHR@123", "fullName": "Bùi Tuấn Kiệt", "gender": "MALE", "dob": "1991-12-03", "role": "HR" },
  { "userName": "hr_it2", "email": "hr_it2@smarthr.local", "password": "SmartHR@123", "fullName": "Hoàng Phương Thảo", "gender": "FEMALE", "dob": "1994-04-17", "role": "HR" },
  { "userName": "hr_manufacturing1", "email": "hr_manufacturing1@smarthr.local", "password": "SmartHR@123", "fullName": "Đỗ Văn Hùng", "gender": "MALE", "dob": "1987-08-25", "role": "HR" },
  { "userName": "hr_manufacturing2", "email": "hr_manufacturing2@smarthr.local", "password": "SmartHR@123", "fullName": "Ngô Thanh Hà", "gender": "FEMALE", "dob": "1992-01-30", "role": "HR" },
  { "userName": "hr_marketing1", "email": "hr_marketing1@smarthr.local", "password": "SmartHR@123", "fullName": "Phan Khánh Linh", "gender": "FEMALE", "dob": "1995-06-12", "role": "HR" },
  { "userName": "hr_marketing2", "email": "hr_marketing2@smarthr.local", "password": "SmartHR@123", "fullName": "Trịnh Bảo Long", "gender": "MALE", "dob": "1993-10-08", "role": "HR" },

  { "userName": "user_education1", "email": "user_education1@smarthr.local", "password": "SmartHR@123", "fullName": "Nguyễn Hải Yến", "gender": "FEMALE", "dob": "1998-04-11", "role": "USER" },
  { "userName": "user_education2", "email": "user_education2@smarthr.local", "password": "SmartHR@123", "fullName": "Lê Thành Đạt", "gender": "MALE", "dob": "1997-09-19", "role": "USER" },
  { "userName": "user_education3", "email": "user_education3@smarthr.local", "password": "SmartHR@123", "fullName": "Trần Mai Chi", "gender": "FEMALE", "dob": "2000-01-24", "role": "USER" },
  { "userName": "user_finance1", "email": "user_finance1@smarthr.local", "password": "SmartHR@123", "fullName": "Phạm Gia Huy", "gender": "MALE", "dob": "1996-05-07", "role": "USER" },
  { "userName": "user_finance2", "email": "user_finance2@smarthr.local", "password": "SmartHR@123", "fullName": "Vũ Quỳnh Trang", "gender": "FEMALE", "dob": "1999-12-15", "role": "USER" },
  { "userName": "user_finance3", "email": "user_finance3@smarthr.local", "password": "SmartHR@123", "fullName": "Đặng Nhật Nam", "gender": "MALE", "dob": "2001-03-29", "role": "USER" },
  { "userName": "user_healthcare1", "email": "user_healthcare1@smarthr.local", "password": "SmartHR@123", "fullName": "Hoàng Bích Ngọc", "gender": "FEMALE", "dob": "1995-07-04", "role": "USER" },
  { "userName": "user_healthcare2", "email": "user_healthcare2@smarthr.local", "password": "SmartHR@123", "fullName": "Bùi Hữu Phước", "gender": "MALE", "dob": "1998-10-16", "role": "USER" },
  { "userName": "user_healthcare3", "email": "user_healthcare3@smarthr.local", "password": "SmartHR@123", "fullName": "Ngô Bảo Trâm", "gender": "FEMALE", "dob": "2002-02-08", "role": "USER" },
  { "userName": "user_it1", "email": "user_it1@smarthr.local", "password": "SmartHR@123", "fullName": "Trần Quốc Bảo", "gender": "MALE", "dob": "1997-06-21", "role": "USER" },
  { "userName": "user_it2", "email": "user_it2@smarthr.local", "password": "SmartHR@123", "fullName": "Nguyễn Ngọc Mai", "gender": "FEMALE", "dob": "2000-08-13", "role": "USER" },
  { "userName": "user_it3", "email": "user_it3@smarthr.local", "password": "SmartHR@123", "fullName": "Đỗ Minh Khôi", "gender": "MALE", "dob": "1999-11-27", "role": "USER" },
  { "userName": "user_manufacturing1", "email": "user_manufacturing1@smarthr.local", "password": "SmartHR@123", "fullName": "Lý Văn Toàn", "gender": "MALE", "dob": "1996-01-18", "role": "USER" },
  { "userName": "user_manufacturing2", "email": "user_manufacturing2@smarthr.local", "password": "SmartHR@123", "fullName": "Trương Mỹ Duyên", "gender": "FEMALE", "dob": "1998-05-30", "role": "USER" },
  { "userName": "user_manufacturing3", "email": "user_manufacturing3@smarthr.local", "password": "SmartHR@123", "fullName": "Võ Tấn Phát", "gender": "MALE", "dob": "2001-09-02", "role": "USER" },
  { "userName": "user_marketing1", "email": "user_marketing1@smarthr.local", "password": "SmartHR@123", "fullName": "Phan Thùy Dương", "gender": "FEMALE", "dob": "1999-03-14", "role": "USER" },
  { "userName": "user_marketing2", "email": "user_marketing2@smarthr.local", "password": "SmartHR@123", "fullName": "Trịnh Hoàng Việt", "gender": "MALE", "dob": "1997-12-09", "role": "USER" },
  { "userName": "user_marketing3", "email": "user_marketing3@smarthr.local", "password": "SmartHR@123", "fullName": "Dương Thảo Vy", "gender": "FEMALE", "dob": "2002-07-23", "role": "USER" }
]
```

---

## Bảng danh sách Job đã tạo theo từng tài khoản HR

| Họ và tên | Lĩnh vực | Job 1 | Job 2 | Job 3 |
| --- | --- | --- | --- | --- |
| Nguyễn Thị Minh Anh | Education | Giáo viên Tiếng Anh IELTS (Academic) — *Vinschool Education System* | Instructional Designer (Thiết kế bài giảng số) — *ELSA Corp Vietnam* | Trợ giảng Lập trình Thiếu nhi (STEM Tutor) — *MindX Technology School* |
| Trần Đức Hoàng | Education | Chuyên viên Tư vấn Tuyển sinh Đại học — *Đại học FPT* | Quản lý Học vụ Trung tâm (Academic Coordinator) — *ILA Vietnam* | Chuyên viên Biên soạn Đề thi & Tài liệu TOEIC — *Prep.vn* |
| Lê Thu Hương | Finance & Banking | Chuyên viên Phân tích Tín dụng Doanh nghiệp — *Techcombank* | Trợ lý Kiểm toán (Audit Associate) — *Deloitte Vietnam* | Chuyên viên Định phí Bảo hiểm (Actuarial Analyst) — *Prudential Vietnam* |
| Phạm Quang Minh | Finance & Banking | Chuyên viên Phân tích Đầu tư Cổ phiếu (Equity Research) — *SSI Securities* | Kế toán Tổng hợp (General Accountant) — *VNG Corporation* | Thực tập sinh Phân tích Tài chính (FP&A Intern) — *MoMo (M_Service)* |
| Vũ Ngọc Lan | Healthcare | Dược sĩ Lâm sàng (Clinical Pharmacist) — *Bệnh viện Đa khoa Quốc tế Vinmec* | Điều dưỡng Chăm sóc Khách hàng & Tiêm chủng — *Hệ thống Nhà thuốc Pharmacity* | Kỹ thuật viên Xét nghiệm Y học — *Medlatec Group* |
| Đặng Quốc Trung | Healthcare | Bác sĩ Đa khoa Khám từ xa & Tại nhà — *Jio Health Vietnam* | Chuyên viên Quản lý Chất lượng Dược (QA Pharma) — *FPT Long Châu* | Chuyên viên Phát triển Đối tác Y tế (Medical Liaison) — *Diag Laboratories* |
| Bùi Tuấn Kiệt | Information Technology | Senior Backend Engineer (Java / Spring Boot) — *Viettel Digital* | AI / Machine Learning Engineer (NLP & LLM) — *VinAI* | QA Automation Engineer (Playwright / Selenium) — *KMS Technology* |
| Hoàng Phương Thảo | Information Technology | Frontend Engineer (React / Next.js) — *Tiki Corporation* | Cloud DevOps Lead (AWS / Terraform) — *Rikkeisoft* | Data Engineer (Spark / Airflow) — *Shopee Vietnam* |
| Đỗ Văn Hùng | Manufacturing | Kỹ sư Quản lý Chất lượng Sản xuất (PQC Engineer) — *Samsung Electronics Vietnam* | Kỹ sư Tự động hóa Dây chuyền (PLC / Robotics) — *VinFast Manufacturing* | Thực tập sinh Kỹ thuật Bảo trì Cơ khí — *Thaco Auto* |
| Ngô Thanh Hà | Manufacturing | Chuyên viên Kế hoạch Sản xuất & Cung ứng (Planner) — *Foxconn Vietnam* | Quản lý An toàn Sức khỏe Môi trường (HSE Manager) — *Unilever Vietnam* | Kỹ sư Cải tiến Quy trình (Lean Manufacturing IE) — *LG Display Vietnam* |
| Phan Khánh Linh | Marketing & Sales | Performance Marketing Specialist (Meta / Google Ads) — *ShopeeFood Vietnam* | Content Marketing & Social Media Executive — *VCCorp (Admicro)* | Chuyên viên Kinh doanh B2B SaaS (Account Executive) — *Base.vn* |
| Trịnh Bảo Long | Marketing & Sales | Brand Partnership & Campaign Manager — *Lazada Vietnam* | SEO Specialist (Tối ưu hóa Công cụ Tìm kiếm) — *Haravan* | Cộng tác viên Truyền thông Sự kiện & Cộng đồng — *Garena Vietnam* |
