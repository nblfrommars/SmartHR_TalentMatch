# SmartHR - Hướng dẫn chạy local

Tài liệu này hướng dẫn chạy toàn bộ project trên một máy bằng Docker Compose và frontend Vite.

## 1. Yêu cầu

- Docker Desktop đang chạy.
- Git.
- Node.js 20 trở lên.
- Đang ở branch `user-service` sau khi merge `main`.

Kiểm tra branch:

```bash
git switch user-service
```

## 2. Cấu hình môi trường

Tạo file `.env` từ file mẫu:

```bash
cp .env.example .env
```

Các biến quan trọng:

```env
POSTGRES_USER=postgres
POSTGRES_PASSWORD=change-me
POSTGRES_PORT=5432

# Bắt buộc: compose báo lỗi nếu thiếu (không còn giá trị mặc định trong repo)
MINIO_ROOT_USER=minioadmin
MINIO_ROOT_PASSWORD=change-me-minio
REDIS_PASSWORD=change-me-redis          # chỉ dùng chữ, số, - và _
QDRANT_API_KEY=change-me-qdrant         # chỉ dùng chữ, số, - và _
KEYCLOAK_ADMIN_PASSWORD=change-me-keycloak
KEYCLOAK_ADMIN_CLIENT_SECRET=change-me-client-secret
SMARTHR_ADMIN_PASSWORD=ChangeMe123

# Cổng gateway / Keycloak / MinIO chỉ mở cho máy mình. Demo qua LAN: HOST_BIND=0.0.0.0
HOST_BIND=127.0.0.1
```

Đặt giá trị riêng cho từng biến, không dùng lại giá trị ví dụ. Không commit file `.env` lên Git.

> **Máy đã chạy project trước đây (đã có realm `smarthr` trong Keycloak):** realm chỉ được import ở lần đầu,
> nên `KEYCLOAK_ADMIN_CLIENT_SECRET` phải trùng secret đang có trong Keycloak (bản cũ là `smarthr-admin-secret`).
> Muốn đổi secret thì vào Keycloak > realm smarthr > Clients > `smarthr-admin-service` > Credentials > Regenerate,
> rồi chép secret mới vào `.env`. Mật khẩu admin@smarthr.local cũng giữ như cũ cho tới khi bạn đổi trên Keycloak.
>
> **Qdrant được nâng từ 1.12 lên 1.20:** dữ liệu cũ không nâng thẳng được. Xóa volume Qdrant và để ai-matching
> dựng lại từ Kafka:
> ```bash
> docker compose --env-file .env stop ai-matching qdrant
> docker compose --env-file .env rm -f qdrant
> docker volume rm smarthr_talentmatch_smarthr_qdrantdata   # tên volume xem bằng: docker volume ls | grep qdrant
> docker compose --env-file .env up -d qdrant
> docker compose --env-file .env exec kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server kafka:9092 \
>   --group ai-matching --reset-offsets --to-earliest --all-topics --execute
> docker compose --env-file .env up -d ai-matching
> ```

## 3. Chạy backend và hạ tầng

Tại thư mục root của project:

```bash
docker compose --env-file .env up -d --build --remove-orphans
```

Compose sẽ chạy:

```text
postgres       PostgreSQL dùng chung
job-service    Job API
user-service   User/CV API
kafka          Message broker (job.events, cv.profile.events, job.application.events)
kafka-ui       Kafka UI
redis          Redis (có mật khẩu)
qdrant         Qdrant (có API key)
minio          File storage cho user-service
keycloak       Authentication/authorization
api-gateway    Cổng vào duy nhất cho frontend (:8080)
ai-matching    Gợi ý việc làm, tìm ứng viên
notification-service  Thông báo realtime
```

Mọi cổng chỉ mở trên `127.0.0.1`. Các service tự kiểm tra access token, nên gọi thẳng cổng của service
(8081-8084) mà không có token hợp lệ sẽ bị 401.

Kiểm tra trạng thái:

```bash
docker compose ps
```

Xem log:

```bash
docker compose logs -f user-service
docker compose logs -f job-service
docker compose logs -f keycloak
```

## 4. Chạy frontend

Mở terminal khác:

```bash
cd frontend
npm install
npm run dev -- --port 5173
```

Mở ứng dụng tại:

```text
http://localhost:5173
```

## 5. Các địa chỉ local

```text
Frontend:       http://localhost:5173 (hoặc 5174)
api-gateway:    http://localhost:8080
user-service:   http://localhost:8081
job-service:    http://localhost:8082 (Swagger: /swagger-ui.html)
ai-matching:    http://localhost:8083 (Swagger: /docs)
notification:   http://localhost:8084
Keycloak:       http://localhost:8180
MinIO API:      http://localhost:9000
MinIO Console:  http://localhost:9001
Kafka UI:       http://localhost:8090
Kafka external: localhost:9095
PostgreSQL:     localhost:5432
```

## 6. Keycloak

Realm mặc định:

```text
smarthr
```

Master admin:

```text
Username: admin
Password: giá trị KEYCLOAK_ADMIN_PASSWORD trong .env
```

SmartHR admin đã được import từ `keycloak/import/smarthr-realm.json`:

```text
Username: admin@smarthr.local
Password: giá trị SMARTHR_ADMIN_PASSWORD trong .env
Role: ADMIN
```

Tài khoản SmartHR admin dùng để gọi API của application. Tài khoản `admin` (master realm) chỉ dùng quản trị Keycloak.

Realm có sẵn:
- Chính sách mật khẩu: 8-128 ký tự, có chữ và số, không trùng username / email.
- Chống dò mật khẩu: sai 5 lần thì khóa tạm, thời gian khóa tăng dần (tối đa 15 phút).

**Nhà tuyển dụng (HR) tự đăng ký cần ADMIN duyệt:** sau khi đăng ký, tài khoản HR chưa có quyền HR.
ADMIN vào trang **Người dùng** (`/admin/users`), mục "Nhà tuyển dụng chờ duyệt", bấm **Duyệt**.
HR đăng xuất rồi đăng nhập lại là đăng tin được.

## 7. PostgreSQL

Một PostgreSQL container được dùng chung, nhưng các service dùng database riêng:

```text
job-service  -> job_db
user-service -> user_db
Keycloak     -> keycloak_db
```

Kết nối từ máy host:

```text
Host:     localhost
Port:     5432
Username: postgres
Password: giá trị POSTGRES_PASSWORD trong .env
```

Kết nối từ container:

```text
Host: postgres
Port: 5432
```

Kiểm tra database:

```bash
docker exec -it postgres-db psql -U postgres -d postgres -c "\\l"
```

Vào database user-service:

```bash
docker exec -it postgres-db psql -U postgres -d user_db
```

## 8. MinIO

Đăng nhập MinIO Console tại:

```text
http://localhost:9001
```

Thông tin đăng nhập lấy từ `.env`:

```text
Username: MINIO_ROOT_USER
Password: MINIO_ROOT_PASSWORD
```

Bucket dùng cho CV/attachment:

```text
cv-files
```

Upload attachment:

```http
POST http://localhost:8081/api/attachments
Authorization: Bearer <access-token>
Content-Type: multipart/form-data
```

Field upload:

```text
file: <file cần upload>
```

## 9. Một số API kiểm tra nhanh

Lấy danh sách position:

```bash
curl http://localhost:8080/api/v1/positions        # qua api-gateway; cần Bearer token
```

Lấy danh sách location:

```bash
curl http://localhost:8080/api/v1/locations        # qua api-gateway; cần Bearer token
curl http://localhost:8080/api/v1/jobs/locations   # địa điểm của job-service (công khai)
curl http://localhost:8080/api/v1/jobs/industries  # ngành nghề của job-service (công khai)
```

Lấy danh sách user, cần token có role `ADMIN`:

```bash
curl --location 'http://localhost:8080/api/v1/users' \
  --header 'Authorization: Bearer <access-token>'
```

Tạo job cần token có role `HR` (job-service tự verify JWT của Keycloak, không dùng header `X-User-*`):

```http
POST http://localhost:8080/api/v1/jobs
Authorization: Bearer <access-token của tài khoản HR>
```

## 10. Dừng project

```bash
docker compose down
```

Lệnh trên dừng và xóa container/network của Compose nhưng giữ lại volume dữ liệu.

Không dùng `-v` nếu chưa muốn xóa database và file MinIO.

## 11. Lỗi thường gặp

### Trùng port Kafka

SmartHR dùng port host `9095` cho Kafka để tránh trùng với Kafka khác đang chạy ở `9092`.

### Trùng tên container

Nếu có container cũ của project khác, dùng:

```bash
docker compose --env-file .env up -d --build --remove-orphans
```

Không xóa container của project khác nếu chưa kiểm tra tên/project.

### Thiếu password trong `.env`

Kiểm tra:

```bash
docker compose --env-file .env config --quiet
```

Nếu lỗi biến môi trường, so `.env` với `.env.example`: các biến bắt buộc gồm `POSTGRES_PASSWORD`,
`MINIO_ROOT_USER`, `MINIO_ROOT_PASSWORD`, `REDIS_PASSWORD`, `QDRANT_API_KEY`, `KEYCLOAK_ADMIN_PASSWORD`,
`KEYCLOAK_ADMIN_CLIENT_SECRET`, `SMARTHR_ADMIN_PASSWORD`.

### Database chưa được tạo

File `docker/postgres/init_databases.sql` chỉ chạy khi PostgreSQL volume được tạo lần đầu. Máy đã có volume
từ trước khi có notification-service thì notification-service không khởi động được vì thiếu `notification_db`.
Tạo bổ sung:

```bash
docker exec -it postgres-db psql -U postgres -c "CREATE DATABASE notification_db;"
docker compose --env-file .env restart notification-service
```

Kiểm tra danh sách database bằng `\l` trong `psql`.

### Kiểm tra user-service đã chạy

```bash
curl http://localhost:8081/actuator/health
```

Kết quả mong đợi: `{"status":"UP",...}`.
