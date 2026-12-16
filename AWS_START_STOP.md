# SmartHR: Tắt/bật máy chủ AWS và SSH vào EC2

Tài liệu cho team. **Không ghi secret ở đây** (không dán nội dung `.pem`, mật khẩu, access key).

## 0. Thông tin cần biết

| Mục                      | Giá trị                                                              |
| ------------------------ | -------------------------------------------------------------------- |
| Region                   | `ap-southeast-2` (Sydney)                                            |
| Instance                 | `smarthr-server` (`i-02035bdad53b04774`), Ubuntu 24.04               |
| Elastic IP               | `13.211.56.245` (giữ nguyên khi tắt/bật)                             |
| User SSH                 | `ubuntu`                                                             |
| Thư mục project trên EC2 | `~/smarthr`                                                          |
| Security group           | `launch-wizard-2` (`sg-0941dc7235b692b0c`)                           |
| Web                      | `https://linhnguyen.io.vn`, Keycloak `https://auth.linhnguyen.io.vn` |

> Chỉ chọn **Stop**. **Không bấm Terminate**: ổ đĩa đặt "Delete on termination = Yes", terminate là mất toàn bộ dữ liệu (Postgres, MinIO, Keycloak).

---

## 1. SSH vào EC2

### 1.1 Lệnh SSH (Git Bash trên Windows)

```bash
ssh -i ~/.ssh/smarthr-key.pem ubuntu@13.211.56.245
```

Mỗi dev trong team dùng SSH key riêng, xem `SmartHR_SSH_Tunnel_Guide.md`.

### 1.2 Nếu báo `Connection timed out`

Cổng 22 chỉ mở cho IP nhà mạng của bạn, mà IP này **đổi thường xuyên**. Cách xử lý:

1. Lấy IP hiện tại:
    ```bash
    curl -4 ifconfig.me
    ```
2. AWS Console (Sydney) → EC2 → Security Groups → `launch-wizard-2` → **Edit inbound rules**.
3. Ở rule SSH (port 22) chọn Source = **My IP** (hoặc `<IP>/32`) → Save rules.
4. Xóa các rule SSH IP cũ thừa. **Không mở `0.0.0.0/0` cho cổng 22.**
5. Thử SSH lại.

### 1.3 Nếu báo `Permission denied (publickey)`

- Kiểm tra đúng file key và đúng user `ubuntu`.
- Trên Git Bash, quyền key phải chặt: `chmod 600 ~/.ssh/smarthr-key.pem`.

### 1.4 Truy cập dịch vụ nội bộ qua SSH tunnel

Các cổng dịch vụ chỉ bind `127.0.0.1` trên EC2. Mở tunnel khi cần:

```bash
# MinIO Console -> http://localhost:19001
ssh -i ~/.ssh/smarthr-key.pem -L 19001:localhost:9001 ubuntu@13.211.56.245

# Postgres (DBeaver) -> localhost:5432
ssh -i ~/.ssh/smarthr-key.pem -L 5432:localhost:5432 ubuntu@13.211.56.245

# Kafka: phải dùng CÙNG số cổng 9095 ở hai đầu (broker quảng bá localhost:9095)
ssh -i ~/.ssh/smarthr-key.pem -L 9095:localhost:9095 ubuntu@13.211.56.245
```

Nên tắt Docker Desktop khi dùng tunnel để tránh trùng cổng local.

### 1.5 Lệnh docker compose trên EC2

Chạy trong phiên SSH (chỉ có tác dụng trong phiên đó):

```bash
cd ~/smarthr
export COMPOSE_FILE=docker-compose.aws.yml:docker-compose.apps.yml
export COMPOSE_ENV_FILES=.env.aws
```

Thiếu `.env.aws` thì compose báo `required variable ... is missing a value`.

---

## 2. Tắt máy chủ (khi không phát triển)

1. (Không bắt buộc) Dừng container thủ công cho gọn:
    ```bash
    cd ~/smarthr
    export COMPOSE_FILE=docker-compose.aws.yml:docker-compose.apps.yml
    export COMPOSE_ENV_FILES=.env.aws
    docker compose stop
    ```
    > **Lưu ý:** container đã bị `docker compose stop` thì `restart: unless-stopped` **không** tự bật lại sau khi máy boot, bạn phải chạy `docker compose up -d` (mục 3). Nếu **bỏ bước này** và chỉ Stop instance, Docker tự dừng container êm khi máy tắt và các container **tự lên khi bật máy**. Cách này tiện hơn.
2. (Khuyên làm trước khi tắt dài ngày) Tạo snapshot thủ công: AWS Console → EC2 → Volumes → chọn ổ của `smarthr-server` → Actions → **Create snapshot**.
3. AWS Console (Sydney) → EC2 → Instances → chọn `smarthr-server` → Instance state → **Stop instance** → xác nhận.
4. Đợi trạng thái chuyển thành `Stopped`.

### Khi máy đang tắt

- Web, đăng nhập, API đều không truy cập được. Cả team không dùng chung được.
- Dữ liệu và chứng chỉ HTTPS vẫn còn trên ổ EBS.
- Elastic IP vẫn gắn với máy, **DNS không phải đổi**.
- Vẫn bị tính phí ổ EBS và Elastic IP (nhỏ hơn nhiều so với tiền chạy máy; xem Billing để biết số chính xác).
- **Đừng push lên nhánh `deploying`** khi máy tắt: bước SSM của workflow sẽ lỗi vì máy offline (image vẫn lên ECR). Cần deploy thì bật máy trước.

---

## 3. Bật lại máy chủ

1. AWS Console (Sydney) → EC2 → Instances → chọn `smarthr-server` → Instance state → **Start instance**.
2. Đợi vài phút (Keycloak và các service Java khởi động chậm, thường 3 đến 5 phút).
3. SSH vào (mục 1; nếu timeout thì cập nhật IP trong security group theo 1.2).
    - Nếu lúc tắt bạn **đã chạy `docker compose stop`**, container **không** tự lên, phải bật tay:
        ```bash
        cd ~/smarthr
        export COMPOSE_FILE=docker-compose.aws.yml:docker-compose.apps.yml
        export COMPOSE_ENV_FILES=.env.aws
        docker compose up -d
        ```
    - Nếu lúc tắt bạn **chỉ Stop instance** (không chạy `docker compose stop`), container tự lên nhờ `restart: unless-stopped`, bước này chỉ cần kiểm tra.
4. Kiểm tra:
    ```bash
    cd ~/smarthr
    export COMPOSE_FILE=docker-compose.aws.yml:docker-compose.apps.yml
    export COMPOSE_ENV_FILES=.env.aws
    docker compose ps
    free -h
    curl -I https://linhnguyen.io.vn
    ```
5. Đạt khi:
    - các container ở trạng thái `Up` (ai-matching, notification-service, frontend có `healthy`),
    - `curl` trả `HTTP/2 200`,
    - `free -h` vẫn thấy swap 4 GiB. Nếu swap bằng 0, cần thiết lập lại swap tự gắn sau reboot.
6. Mở `https://linhnguyen.io.vn` trong trình duyệt, đăng nhập thử.

### Nếu có container không lên

```bash
docker compose ps -a
docker compose logs --tail=50 <tên-service>
```

Nếu `caddy` ở trạng thái `Restarting`, đọc log trước (`docker compose logs --tail=60 caddy`), đừng restart liên tục vì Let's Encrypt giới hạn số lần xin chứng chỉ lỗi.

---

## 4. Deploy lại code mới (nhắc nhanh)

Chỉ làm khi máy đang **bật** và SSM Online.

```bash
git checkout deploying
git pull origin deploying
git fetch origin
git merge origin/main
git push origin deploying
```

Push lên `deploying` kích hoạt workflow GitHub Actions: build image, đẩy ECR, chạy deploy trên EC2 qua SSM. Theo dõi ở tab Actions.
