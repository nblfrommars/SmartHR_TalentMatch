# Danh sách 54 tài khoản mẫu để Feed dữ liệu (36 HR + 18 User)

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

## 1. Danh sách 36 tài khoản Nhà tuyển dụng (`role = HR`)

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
| 13 | Education | `hr_education3@smarthr.local` | `SmartHR@123` | Đinh Thị Thu Trang | Nữ (`FEMALE`) | `1990-06-18` | `HR` |
| 14 | Education | `hr_education4@smarthr.local` | `SmartHR@123` | Cao Mạnh Cường | Nam (`MALE`) | `1988-11-23` | `HR` |
| 15 | Education | `hr_education5@smarthr.local` | `SmartHR@123` | Lưu Ngọc Hân | Nữ (`FEMALE`) | `1993-02-14` | `HR` |
| 16 | Education | `hr_education6@smarthr.local` | `SmartHR@123` | Tạ Quang Vinh | Nam (`MALE`) | `1991-09-05` | `HR` |
| 17 | Finance & Banking | `hr_finance3@smarthr.local` | `SmartHR@123` | Huỳnh Thị Bích Phương | Nữ (`FEMALE`) | `1989-04-12` | `HR` |
| 18 | Finance & Banking | `hr_finance4@smarthr.local` | `SmartHR@123` | Đoàn Hải Đăng | Nam (`MALE`) | `1992-08-27` | `HR` |
| 19 | Finance & Banking | `hr_finance5@smarthr.local` | `SmartHR@123` | Mai Thị Thanh Tâm | Nữ (`FEMALE`) | `1994-01-16` | `HR` |
| 20 | Finance & Banking | `hr_finance6@smarthr.local` | `SmartHR@123` | Lương Minh Tuấn | Nam (`MALE`) | `1987-10-30` | `HR` |
| 21 | Healthcare | `hr_healthcare3@smarthr.local` | `SmartHR@123` | Kiều Thị Kim Oanh | Nữ (`FEMALE`) | `1991-07-09` | `HR` |
| 22 | Healthcare | `hr_healthcare4@smarthr.local` | `SmartHR@123` | Chu Văn Thắng | Nam (`MALE`) | `1988-03-21` | `HR` |
| 23 | Healthcare | `hr_healthcare5@smarthr.local` | `SmartHR@123` | Hà Thị Hồng Nhung | Nữ (`FEMALE`) | `1993-12-04` | `HR` |
| 24 | Healthcare | `hr_healthcare6@smarthr.local` | `SmartHR@123` | Thái Hoàng Nam | Nam (`MALE`) | `1990-05-15` | `HR` |
| 25 | Information Technology | `hr_it3@smarthr.local` | `SmartHR@123` | Vương Đình Khang | Nam (`MALE`) | `1992-10-11` | `HR` |
| 26 | Information Technology | `hr_it4@smarthr.local` | `SmartHR@123` | Tô Thị Mỹ Linh | Nữ (`FEMALE`) | `1995-03-28` | `HR` |
| 27 | Information Technology | `hr_it5@smarthr.local` | `SmartHR@123` | Quách Gia Bảo | Nam (`MALE`) | `1989-07-19` | `HR` |
| 28 | Information Technology | `hr_it6@smarthr.local` | `SmartHR@123` | Diệp Bảo Ngọc | Nữ (`FEMALE`) | `1994-09-02` | `HR` |
| 29 | Manufacturing | `hr_manufacturing3@smarthr.local` | `SmartHR@123` | Phùng Văn Tiến | Nam (`MALE`) | `1986-12-14` | `HR` |
| 30 | Manufacturing | `hr_manufacturing4@smarthr.local` | `SmartHR@123` | Nghiêm Thị Thu Thủy | Nữ (`FEMALE`) | `1991-04-26` | `HR` |
| 31 | Manufacturing | `hr_manufacturing5@smarthr.local` | `SmartHR@123` | Tăng Quốc Huy | Nam (`MALE`) | `1990-08-07` | `HR` |
| 32 | Manufacturing | `hr_manufacturing6@smarthr.local` | `SmartHR@123` | Lâm Thị Ngọc Ánh | Nữ (`FEMALE`) | `1993-06-22` | `HR` |
| 33 | Marketing & Sales | `hr_marketing3@smarthr.local` | `SmartHR@123` | Khổng Minh Đức | Nam (`MALE`) | `1992-02-09` | `HR` |
| 34 | Marketing & Sales | `hr_marketing4@smarthr.local` | `SmartHR@123` | Châu Thị Thanh Vân | Nữ (`FEMALE`) | `1994-11-17` | `HR` |
| 35 | Marketing & Sales | `hr_marketing5@smarthr.local` | `SmartHR@123` | Bạch Xuân Trường | Nam (`MALE`) | `1990-01-25` | `HR` |
| 36 | Marketing & Sales | `hr_marketing6@smarthr.local` | `SmartHR@123` | Tống Khánh Huyền | Nữ (`FEMALE`) | `1995-08-13` | `HR` |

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
  { "userName": "hr_education3", "email": "hr_education3@smarthr.local", "password": "SmartHR@123", "fullName": "Đinh Thị Thu Trang", "gender": "FEMALE", "dob": "1990-06-18", "role": "HR" },
  { "userName": "hr_education4", "email": "hr_education4@smarthr.local", "password": "SmartHR@123", "fullName": "Cao Mạnh Cường", "gender": "MALE", "dob": "1988-11-23", "role": "HR" },
  { "userName": "hr_education5", "email": "hr_education5@smarthr.local", "password": "SmartHR@123", "fullName": "Lưu Ngọc Hân", "gender": "FEMALE", "dob": "1993-02-14", "role": "HR" },
  { "userName": "hr_education6", "email": "hr_education6@smarthr.local", "password": "SmartHR@123", "fullName": "Tạ Quang Vinh", "gender": "MALE", "dob": "1991-09-05", "role": "HR" },
  { "userName": "hr_finance3", "email": "hr_finance3@smarthr.local", "password": "SmartHR@123", "fullName": "Huỳnh Thị Bích Phương", "gender": "FEMALE", "dob": "1989-04-12", "role": "HR" },
  { "userName": "hr_finance4", "email": "hr_finance4@smarthr.local", "password": "SmartHR@123", "fullName": "Đoàn Hải Đăng", "gender": "MALE", "dob": "1992-08-27", "role": "HR" },
  { "userName": "hr_finance5", "email": "hr_finance5@smarthr.local", "password": "SmartHR@123", "fullName": "Mai Thị Thanh Tâm", "gender": "FEMALE", "dob": "1994-01-16", "role": "HR" },
  { "userName": "hr_finance6", "email": "hr_finance6@smarthr.local", "password": "SmartHR@123", "fullName": "Lương Minh Tuấn", "gender": "MALE", "dob": "1987-10-30", "role": "HR" },
  { "userName": "hr_healthcare3", "email": "hr_healthcare3@smarthr.local", "password": "SmartHR@123", "fullName": "Kiều Thị Kim Oanh", "gender": "FEMALE", "dob": "1991-07-09", "role": "HR" },
  { "userName": "hr_healthcare4", "email": "hr_healthcare4@smarthr.local", "password": "SmartHR@123", "fullName": "Chu Văn Thắng", "gender": "MALE", "dob": "1988-03-21", "role": "HR" },
  { "userName": "hr_healthcare5", "email": "hr_healthcare5@smarthr.local", "password": "SmartHR@123", "fullName": "Hà Thị Hồng Nhung", "gender": "FEMALE", "dob": "1993-12-04", "role": "HR" },
  { "userName": "hr_healthcare6", "email": "hr_healthcare6@smarthr.local", "password": "SmartHR@123", "fullName": "Thái Hoàng Nam", "gender": "MALE", "dob": "1990-05-15", "role": "HR" },
  { "userName": "hr_it3", "email": "hr_it3@smarthr.local", "password": "SmartHR@123", "fullName": "Vương Đình Khang", "gender": "MALE", "dob": "1992-10-11", "role": "HR" },
  { "userName": "hr_it4", "email": "hr_it4@smarthr.local", "password": "SmartHR@123", "fullName": "Tô Thị Mỹ Linh", "gender": "FEMALE", "dob": "1995-03-28", "role": "HR" },
  { "userName": "hr_it5", "email": "hr_it5@smarthr.local", "password": "SmartHR@123", "fullName": "Quách Gia Bảo", "gender": "MALE", "dob": "1989-07-19", "role": "HR" },
  { "userName": "hr_it6", "email": "hr_it6@smarthr.local", "password": "SmartHR@123", "fullName": "Diệp Bảo Ngọc", "gender": "FEMALE", "dob": "1994-09-02", "role": "HR" },
  { "userName": "hr_manufacturing3", "email": "hr_manufacturing3@smarthr.local", "password": "SmartHR@123", "fullName": "Phùng Văn Tiến", "gender": "MALE", "dob": "1986-12-14", "role": "HR" },
  { "userName": "hr_manufacturing4", "email": "hr_manufacturing4@smarthr.local", "password": "SmartHR@123", "fullName": "Nghiêm Thị Thu Thủy", "gender": "FEMALE", "dob": "1991-04-26", "role": "HR" },
  { "userName": "hr_manufacturing5", "email": "hr_manufacturing5@smarthr.local", "password": "SmartHR@123", "fullName": "Tăng Quốc Huy", "gender": "MALE", "dob": "1990-08-07", "role": "HR" },
  { "userName": "hr_manufacturing6", "email": "hr_manufacturing6@smarthr.local", "password": "SmartHR@123", "fullName": "Lâm Thị Ngọc Ánh", "gender": "FEMALE", "dob": "1993-06-22", "role": "HR" },
  { "userName": "hr_marketing3", "email": "hr_marketing3@smarthr.local", "password": "SmartHR@123", "fullName": "Khổng Minh Đức", "gender": "MALE", "dob": "1992-02-09", "role": "HR" },
  { "userName": "hr_marketing4", "email": "hr_marketing4@smarthr.local", "password": "SmartHR@123", "fullName": "Châu Thị Thanh Vân", "gender": "FEMALE", "dob": "1994-11-17", "role": "HR" },
  { "userName": "hr_marketing5", "email": "hr_marketing5@smarthr.local", "password": "SmartHR@123", "fullName": "Bạch Xuân Trường", "gender": "MALE", "dob": "1990-01-25", "role": "HR" },
  { "userName": "hr_marketing6", "email": "hr_marketing6@smarthr.local", "password": "SmartHR@123", "fullName": "Tống Khánh Huyền", "gender": "FEMALE", "dob": "1995-08-13", "role": "HR" },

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
| Đinh Thị Thu Trang | Education | Giảng viên Khoa học Dữ liệu (Data Science Lecturer) — *Đại học RMIT Việt Nam* | Chuyên viên Phát triển Chương trình Mầm non — *Hệ thống Mầm non Quốc tế Sakura Montessori* | Giáo viên Toán Tư duy Song ngữ — *VUS (Anh Văn Hội Việt Mỹ)* |
| Cao Mạnh Cường | Education | Chuyên viên Tư vấn Du học (Study Abroad Counselor) — *IDP Education Vietnam* | Kỹ sư Công nghệ Giáo dục (EdTech Product Specialist) — *Marathon Education* | Giáo viên Luyện thi SAT / ACT — *Summit Education Services* |
| Lưu Ngọc Hân | Education | Chuyên viên Đào tạo Nội bộ (L&D Specialist) — *FPT Software Academy* | Giáo viên Ngữ văn Trung học Phổ thông — *Trường Quốc tế Á Châu (Asian School)* | Trợ lý Nghiên cứu Giáo dục STEM — *KDI Education* |
| Tạ Quang Vinh | Education | Quản lý Vận hành Cơ sở Đào tạo (Center Manager) — *Apollo English* | Chuyên viên Kiểm định Chất lượng Đào tạo (Academic QA) — *Đại học VinUni* | Thực tập sinh Thiết kế Học liệu E-Learning — *Topica Edtech Group* |
| Huỳnh Thị Bích Phương | Finance & Banking | Chuyên viên Quản trị Rủi ro Thị trường (Market Risk Analyst) — *Vietcombank* | Chuyên viên Tư vấn Thuế Doanh nghiệp (Tax Consultant) — *PwC Vietnam* | Kế toán Trưởng (Chief Accountant) — *Masan Group* |
| Đoàn Hải Đăng | Finance & Banking | Chuyên viên Quan hệ Khách hàng Doanh nghiệp (Corporate RM) — *ACB (Ngân hàng Á Châu)* | Chuyên viên Phân tích Dữ liệu Tài chính (Financial Data Analyst) — *VNDirect Securities* | Chuyên viên Thẩm định Giá Tài sản — *EY Vietnam* |
| Mai Thị Thanh Tâm | Finance & Banking | Chuyên viên Thanh toán Quốc tế & Tài trợ Thương mại — *BIDV* | Chuyên viên Kiểm soát Nội bộ (Internal Control Specialist) — *VPBank* | Chuyên viên Tư vấn Tài chính Cá nhân (Wealth Management) — *Manulife Vietnam* |
| Lương Minh Tuấn | Finance & Banking | Chuyên viên M&A và Tài chính Doanh nghiệp (Investment Banking Analyst) — *VinaCapital* | Kế toán Công nợ & Thuế (AP/AR Accountant) — *KPMG Vietnam* | Chuyên viên Phát triển Sản phẩm Ngân hàng Số (Digital Banking) — *TPBank* |
| Kiều Thị Kim Oanh | Healthcare | Bác sĩ Răng Hàm Mặt (General Dentist) — *Hệ thống Nha khoa Kim* | Điều dưỡng Trưởng Khoa Nội — *Bệnh viện FV (FV Hospital)* | Chuyên viên Đăng ký Thuốc (Regulatory Affairs Specialist) — *Sanofi Vietnam* |
| Chu Văn Thắng | Healthcare | Kỹ thuật viên Chẩn đoán Hình ảnh (X-Ray / MRI) — *Bệnh viện Đa khoa Tâm Anh* | Trình dược viên Kênh Bệnh viện (ETC Medical Representative) — *AstraZeneca Vietnam* | Chuyên viên Nghiên cứu Lâm sàng (Clinical Research Associate) — *GSK Vietnam* |
| Hà Thị Hồng Nhung | Healthcare | Chuyên viên Dinh dưỡng Lâm sàng (Clinical Dietitian) — *Nutifood Vietnam* | Dược sĩ Quản lý Nhà thuốc (Pharmacy Manager) — *An Khang Pharmacy* | Kỹ thuật viên Vật lý Trị liệu & Phục hồi Chức năng — *Bệnh viện Hoàn Mỹ* |
| Thái Hoàng Nam | Healthcare | Chuyên viên Kinh doanh Thiết bị Y tế (Medical Device Sales) — *GE HealthCare Vietnam* | Bác sĩ Nhi khoa (Pediatrician) — *Phòng khám Quốc tế CarePlus* | Chuyên viên Kiểm nghiệm Dược phẩm (QC Chemist) — *Dược Hậu Giang (DHG Pharma)* |
| Vương Đình Khang | Information Technology | Mobile Developer (Flutter / React Native) — *Grab Vietnam* | Cybersecurity Engineer (SOC / Penetration Testing) — *VNPT Cyber Immunity* | Site Reliability Engineer (Kubernetes / Prometheus) — *Zalopay* |
| Tô Thị Mỹ Linh | Information Technology | Product Owner / Business Analyst (Fintech) — *NAB Innovation Centre Vietnam* | Fullstack Engineer (TypeScript / Node.js / PostgreSQL) — *Axon Active Vietnam* | UI/UX Designer (Design System & Mobile App) — *Teko Vietnam* |
| Quách Gia Bảo | Information Technology | Solutions Architect (Microservices / Cloud Native) — *FPT Software* | Embedded Software Engineer (C/C++ / RTOS) — *Bosch Global Software Technologies Vietnam* | Database Administrator (PostgreSQL / Oracle) — *ACB Digital* |
| Diệp Bảo Ngọc | Information Technology | Scrum Master / Agile Coach — *Nashtech Vietnam* | Computer Vision Engineer (PyTorch / OpenCV) — *Viettel AI* | Thực tập sinh Phát triển Phần mềm (Software Engineer Intern) — *VNG Cloud* |
| Phùng Văn Tiến | Manufacturing | Kỹ sư Thiết kế Khuôn mẫu (CAD/CAM Mold Engineer) — *Canon Vietnam* | Giám sát Ca Sản xuất (Production Shift Supervisor) — *Intel Products Vietnam* | Kỹ sư Kiểm soát Chất lượng Đầu vào (IQC Engineer) — *Jabil Vietnam* |
| Nghiêm Thị Thu Thủy | Manufacturing | Chuyên viên Thu mua Nguyên vật liệu (Procurement Specialist) — *Nestlé Vietnam* | Kỹ sư R&D Vật liệu & Bao bì — *Tetra Pak Vietnam* | Chuyên viên Quản lý Kho vận & Logistics Nhà máy — *Heineken Vietnam* |
| Tăng Quốc Huy | Manufacturing | Kỹ sư Điện Công nghiệp & Bảo trì Hệ thống — *Schneider Electric Vietnam* | Kỹ sư Công nghệ Hàn & Lắp ráp (Welding Engineer) — *Hyundai Thành Công* | Chuyên viên Đánh giá Nhà cung cấp (Supplier Quality Engineer) — *Panasonic Vietnam* |
| Lâm Thị Ngọc Ánh | Manufacturing | Quản đốc Phân xưởng Sản xuất (Factory Workshop Manager) — *Hòa Phát Group* | Kỹ sư Vận hành Hệ thống Xử lý Nước thải Công nghiệp — *Ajinomoto Vietnam* | Kỹ sư Lập trình CNC (CNC Manufacturing Engineer) — *Nidec Vietnam* |
| Khổng Minh Đức | Marketing & Sales | Trade Marketing Executive (Kênh GT / MT) — *Coca-Cola Vietnam* | Key Account Manager (FMCG Modern Trade) — *Procter & Gamble (P&G) Vietnam* | Growth Marketing Manager (User Acquisition & Retention) — *Be Group* |
| Châu Thị Thanh Vân | Marketing & Sales | PR & Corporate Communications Specialist — *Grab Financial Group* | Brand Manager (Quản lý Nhãn hàng) — *Suntory PepsiCo Vietnam* | Influencer & KOL Booking Executive — *TikTok Shop Vietnam* |
| Bạch Xuân Trường | Marketing & Sales | Sales Operations & CRM Analyst — *KiotViet* | Business Development Manager (B2B Enterprise) — *MISA JSC* | E-commerce Operations Executive (Sàn TMĐT) — *L'Oréal Vietnam* |
| Tống Khánh Huyền | Marketing & Sales | Digital Media Planner (Omnichannel) — *Dentsu Vietnam* | Event & Activation Coordinator — *Ogilvy Vietnam* | Telesales & Tư vấn Giải pháp Khách hàng — *Sapo Technology* |
