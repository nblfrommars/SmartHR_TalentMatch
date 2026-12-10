# Event notification-service nhận

notification-service viết bằng Node nên **không dùng được `common-lib`**. Định dạng event dưới đây được viết lại
bằng tay trong `src/kafka/`. Ai đổi `EventEnvelope`, `JobRes` hoặc `JobApplicationEventData` thì báo người làm
notification-service, nếu không event sẽ rơi vào DLQ.

Mỗi topic một consumer group, để event chờ thử lại ở topic này không chặn topic kia:

| Topic | Consumer group |
|---|---|
| `job.events` | `notification-service` |
| `job.application.events` | `notification-service-applications` |

Trước đây một consumer đọc cả 2 topic tuần tự: `job_application.created` đến trước `job.created` thì handler chờ thử
lại (~36 giây) và chặn luôn `job.events`, tức chặn chính snapshot nó đang chờ, nên message chắc chắn vào DLQ.

Lần đầu chạy (`fromBeginning`), group mới chưa có offset thì chép offset group cũ đã commit cho
`job.application.events`, để đọc tiếp đúng chỗ thay vì đọc lại cả lịch sử. Thông báo không bị tạo trùng nhờ unique
theo eventId + người nhận.

## Envelope chung

Lấy từ `backend/common-lib/.../event/EventEnvelope.java`. Message value là JSON:

```json
{
  "eventId": "uuid",
  "type": "job.created",
  "version": 1,
  "occurredAt": "2026-11-24T09:00:00Z",
  "producer": "job-service",
  "correlationId": "…",
  "data": { }
}
```

| Trường | Bắt buộc | Dùng để |
|---|---|---|
| `eventId` | Có, UUID | Chống trùng: cùng `eventId` + người nhận chỉ tạo một thông báo |
| `type` | Có | Chọn handler; type không biết thì bỏ qua (không lỗi) |
| `data` | Có, object | Nội dung |
| `correlationId` | Không | Ghi vào log |
| `version`, `occurredAt`, `producer` | Không | Chưa dùng |

## Topic `job.events` (job-service)

`data` là `JobRes` (xem `backend/job-service/DATAFORAISERVICE.md`). Chỉ dùng các trường:

| Trường | Bắt buộc | Dùng để |
|---|---|---|
| `id` | Có, UUID | `job_snapshots.job_id` |
| `createdBy` | Có, UUID | HR nhận thông báo của job này |
| `title` | Có | Hiển thị trong thông báo |
| `version` | Có, số nguyên | Bỏ qua event cũ hơn bản đã lưu (so sánh `<=`) |
| `status` | Không | `DRAFT` / `OPEN` / `CLOSED` |
| `deadline` | Không | Đưa vào `data` của thông báo `JOB_EXPIRED` |

Không dùng `companyId`: hợp đồng dữ liệu của job-service không có trường này.

| `type` | Xử lý |
|---|---|
| `job.created`, `job.updated`, `job.closed` | Upsert `job_snapshots` |
| `job.expired` | Upsert `job_snapshots` và tạo thông báo `JOB_EXPIRED` cho `createdBy` |
| `job.deleted` | Upsert `job_snapshots` với `status = 'DELETED'` (giữ lại tên job cho thông báo về sau) |

## Topic `job.application.events` (user-cv)

Event `job_application.*` có `data` là `JobApplicationEventData`, giống nhau cho mọi type.

| `type` | Thông báo | Người nhận |
|---|---|---|
| `job_application.created` | `APPLICATION_RECEIVED` | HR đã đăng job (tra trong `job_snapshots`) |
| `job_application.withdrawn` | `APPLICATION_WITHDRAWN` | HR đã đăng job |
| `job_application.status_changed` | `APPLICATION_STATUS_CHANGED` | Ứng viên (`applicantId`) |
| `job_invitation.created` | `INVITATION_RECEIVED` | Ứng viên (`candidateId`) |
| `job_invitation.cancelled` | `INVITATION_CANCELLED` | Ứng viên (`candidateId`) |
| `job_invitation.declined` | `INVITATION_DECLINED` | HR (`hrId`) |

Ứng viên đồng ý lời mời thì user-cv phát `job_application.created` có thêm `invitationId`: HR nhận `APPLICATION_RECEIVED`
với tiêu đề "Ứng viên nhận lời mời" (`data.invitationId` có giá trị).

Event `job_invitation.*` có `data` là `JobInvitationEventData`: `invitationId`, `jobId`, `hrId`, `candidateId` (bắt buộc, UUID),
`jobTitle`, `message` (lời nhắn của HR, chỉ đưa vào thông báo `INVITATION_RECEIVED`), `status`, `invitedAt`. Event đã có
`jobTitle` và `hrId` nên không cần `job_snapshots`. Thông báo có `entityType = 'INVITATION'`, `entityId = invitationId`.

`status_changed` có hai nguồn: HR đổi trạng thái đơn (`PATCH /api/v1/applications/{id}/status` của user-cv), hoặc
HR xóa job, khi đó user-cv chuyển các đơn còn đang xét sang `JOB_REMOVED`.

| Trường | Bắt buộc | Dùng để |
|---|---|---|
| `applicationId` | Có, UUID | `entityId` của thông báo |
| `jobId` | Có, UUID | Tìm HR và tên job trong `job_snapshots` |
| `applicantId` | Có, UUID | Người nhận của `status_changed`; đưa vào `data` |
| `applicantName` | Không | Thông báo ghi tên ứng viên, không có thì ghi "Một ứng viên" |
| `status` | Có với `status_changed` | `APPLIED`, `REVIEWING`, `SHORTLISTED`, `REJECTED`, `HIRED`, `WITHDRAWN`, `JOB_REMOVED`. Giá trị khác đi thẳng vào DLQ |
| `previousStatus` | Không | Đưa vào `data` |
| `appliedAt` | Không | Đưa vào `data` |
| `cvAttachmentId`, `coverLetter`, `updatedAt` | Không | Không dùng |

## Khi xử lý lỗi

| Tình huống | Hành vi |
|---|---|
| JSON hỏng, thiếu `eventId` / `type` / `data`, thiếu trường bắt buộc | Đẩy thẳng vào DLQ, không thử lại |
| Lỗi tạm thời (DB lỗi, apply mà chưa có snapshot job vì `job.events` chưa tới) | Thử lại sau `KAFKA_RETRY_BACKOFF_MS` (mặc định 1s, 5s, 30s), hết lượt thì vào DLQ |
| Type không liên quan | Bỏ qua |

DLQ là topic `<topic gốc>.DLQ` (`job.events.DLQ`, `job.application.events.DLQ`). Message giữ nguyên key, value,
header gốc, thêm header:

| Header | Nội dung |
|---|---|
| `x-dlq-error` | Thông báo lỗi (tối đa 1000 ký tự) |
| `x-dlq-original-offset` | Offset ở topic gốc |

Đẩy lại message từ DLQ sau khi sửa lỗi: `npm run dlq:replay -- --topic <topic gốc>` (xem README, mục Vận hành).

**Vì sao thử lại ngay trong consumer mà không dùng topic retry riêng:** trong lúc thử lại (tối đa ~36 giây) partition
đó bị chặn. Đổi lại, các event cùng key (cùng job / cùng đơn) luôn được xử lý đúng thứ tự, và không phải tạo, theo dõi
thêm topic. Lỗi tạm thời ở đây hiếm (DB chập chờn, event apply tới trước `job.events`) và lượng message nhỏ, nên chưa
cần topic retry. Cân nhắc lại khi `notification_kafka_consumer_lag` thường xuyên tăng vì thử lại.

## Kênh Postgres `LISTEN` / `NOTIFY` (nội bộ, trong `notification_db`)

| Kênh | Ai phát | Payload |
|---|---|---|
| `notification_created` | Trigger `trg_notifications_created` khi INSERT `notifications` | `row_to_json` của dòng mới |
| `notification_read` | Ứng dụng khi đánh dấu đã đọc | `{"recipientId","ids":[...]}` hoặc `{"recipientId","all":true,"readAt"}` |

Mọi instance đều `LISTEN` cả hai kênh và chỉ đẩy tới socket đang kết nối với mình. NOTIFY chỉ phát khi transaction
commit. Payload NOTIFY tối đa 8000 byte, vì vậy `notifications.body` bị giới hạn 1000 ký tự.
