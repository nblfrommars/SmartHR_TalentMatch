# AI Matching: Encode, Qdrant, gợi ý và parse CV

> Branch: `Dung_Branch` · Ngày: 2026-11-22
> Phạm vi: các phần **không phải chờ nhóm khác** của Phase 4 và Phase 5 trong [`ARCHITECTURE.md`](../../ARCHITECTURE.md).
> Kết quả: 156 test pass, ruff sạch, đã chạy thử trên server uvicorn thật (Qdrant chạy trong RAM).

---

## 1. Tóm tắt

| # | Tính năng | Commit | Trạng thái |
|---|-----------|--------|-----------|
| 1 | Encode: dense (OpenAI / hashing), sparse BM25, cache embedding (RAM / Redis) | `6c3b50a` | ✅ |
| 2 | Qdrant store, indexer, xử lý `job.events` / `cv.events` (idempotent) | `07be6d1` | ✅ (chưa nối Kafka) |
| 3 | Hybrid search + re-scoring + API gợi ý job / tìm ứng viên | `c84148a` | ✅ |
| 4 | Parse CV từ PDF: `POST /ai/cv/parse` | `70cb9f4` | ✅ (chưa OCR, chưa chạy OpenAI thật) |

---

## 2. Kiến trúc trong ai-matching

```mermaid
flowchart TB
    subgraph IN[Đầu vào]
        EV[job.events / cv.events<br/>Kafka: chưa nối<br/>HTTP nội bộ: /ai/internal/events/*]
        PDF[PDF CV<br/>POST /ai/cv/parse]
    end

    EV --> H[ingestion/events.py<br/>EventHandler, idempotent]
    H --> IDX[ingestion/indexer.py<br/>Indexer]
    IDX --> DOC[documents/<br/>dense text · sparse text · payload]
    IDX --> EMB[embedding/<br/>dense + BM25 + cache]
    IDX --> ST[vectorstore/qdrant.py<br/>QdrantStore]
    ST --> QD[(Qdrant<br/>jobs · candidates)]

    API1[GET /ai/recommendations/jobs] --> REC[retrieval/service.py<br/>Recommender]
    API2[GET /ai/search/candidates] --> REC
    REC --> FL[retrieval/filters.py]
    REC --> SC[retrieval/scoring.py<br/>+ weights.yaml]
    REC --> EX[explain/template.py]
    REC --> ST

    PDF --> PS[parsing/service.py<br/>CvParser]
    PS --> PX[parsing/pdf.py<br/>pdfplumber]
    PS --> LLM[parsing/extractor.py<br/>gpt-4o-mini]
```

Mọi thành phần được khởi tạo một lần trong `core/container.py` (lúc FastAPI khởi động) và dùng chung.

---

## 3. Tính năng 1: Encode (`app/embedding/`)

| File | Việc |
|------|------|
| `sparse.py` | `Bm25Encoder`: tính phần TF của BM25 (k1=1.2, b=0.75), IDF do Qdrant tự tính (`modifier=IDF`). Token → chỉ số bằng hash `blake2b` ổn định |
| `dense.py` | `OpenAIEmbedder` (text-embedding-3-small, gửi theo lô 128, giữ đúng thứ tự); `HashingEmbedder` cho dev/test không cần key; `CachedDenseEmbedder` chỉ embed văn bản chưa có trong cache |
| `cache.py` | Cache theo `sha256(text)`: `InMemoryEmbeddingCache` (LRU) hoặc `RedisEmbeddingCache` (float32 nhị phân, TTL 30 ngày) |
| `factory.py` | Chọn embedder và cache theo cấu hình |

**Vì sao tự viết BM25 thay vì `fastembed`** (khác với bản đầu của ARCHITECTURE.md, đã cập nhật):
- `fastembed` kéo theo `onnxruntime` (>100MB) và phải tải model từ HuggingFace lúc chạy.
- Tokenizer của nó stem tiếng Anh lên cả token tiếng Việt.
- Văn bản của ta đã được tách từ sẵn ở `documents/`, nên chỉ còn bước tính trọng số (khoảng 40 dòng).

**`HashingEmbedder` chỉ dùng cho dev/test:** nó không hiểu ngữ nghĩa ("Backend Engineer" không gần "Java Developer"). Chạy thật phải dùng `AI_EMBEDDING_PROVIDER=openai`.

---

## 4. Tính năng 2: Qdrant và xử lý event

### `vectorstore/qdrant.py`: `QdrantStore`
- `ensure_collections()`: tạo collection `jobs` và `candidates` (vector `dense` cosine + `sparse` IDF) cùng payload index theo bảng ở ARCHITECTURE.md mục 3.4. Chạy lúc khởi động, chạy lại nhiều lần vẫn an toàn.
- `upsert`, `delete`, `get` (đọc lại cả vector).
- `set_payload` lọc theo id nghiệp vụ (`job_id` / `cv_id`) thay vì point id, nên **không lỗi** khi point chưa tồn tại.
- `point_id()`: Qdrant chỉ nhận UUID hoặc số; id dạng khác được băm `uuid5` cố định.

### `ingestion/indexer.py`: `Indexer`
Snapshot → `build_*_document` → embed (theo lô) → upsert.
Khi job chỉ sửa metadata (lương, hạn nộp), văn bản không đổi nên cache trả lại vector cũ, **không gọi OpenAI lại** (đúng yêu cầu mục 3.4, có test kiểm chứng).

### Hợp đồng với job-service (`schemas/events.py`)

Message trên topic `job.events` (key = jobId) đúng như job-service gửi, xem `backend/job-service/DATAFORAISERVICE.md`:

```json
{
  "eventId": "uuid", "type": "job.created", "version": 1, "occurredAt": "...",
  "producer": "job-service", "correlationId": "...",
  "data": {
    "id": "uuid", "companyId": "uuid", "companyName": "FPT Software",
    "title": "...", "description": "...", "level": "JUNIOR", "jobType": "INTERNSHIP",
    "workMode": "HYBRID", "salaryMin": 15000000, "salaryMax": null, "minYearsExp": 0,
    "location": {"id": "uuid", "name": "Cầu Giấy", "parentId": "uuid-Hà-Nội"},
    "industry": {"id": "uuid", "name": "Công nghệ thông tin", "parentId": null},
    "deadline": "...", "status": "OPEN", "version": 3, "publishedAt": "...",
    "skills": [{"skill": "Java", "mustHave": true, "required": true}]
  }
}
```

- `EventEnvelope` khớp `EventEnvelope.java` (common-lib); `JobRes`, `LocationRes`, `IndustryRes`, `JobSkillRes` khớp DTO `dto/res` của job-service. Trường thừa (`createdBy`, `createdAt`...) bị bỏ qua.
- `JobRes.to_snapshot()` chuyển sang `JobSnapshot` (mô hình nội bộ). Phân loại skill: `mustHave=true` → must_have; `required=true` (hoặc null) → bắt buộc; còn lại → nice-to-have.
- `JobType` có đủ `INTERNSHIP`, `FREELANCE` như job-service.
- Payload Qdrant có thêm cho FE: `company_name`, `location_name`, `industry_name` (dạng gốc để hiển thị), `location_ids` / `industry_ids` (id của nó + id cấp cha), `version`.
- Message sai (ví dụ `salaryMin > salaryMax`, `type` lạ) bị từ chối ngay lúc parse (422), không lọt xuống bước index.

### Hợp đồng với user-cv (`schemas/events.py`)

Message trên topic `cv.profile.events` (key = userId), khớp `CVProfileEventData.java`:

```json
{
  "eventId": "uuid", "type": "cv_profile.created", "version": 1, "occurredAt": "...",
  "producer": "user-service", "correlationId": "...",
  "data": {
    "userId": "uuid", "positionId": 12, "positionCode": "MIDDLE", "positionName": "Middle",
    "workLocationId": 1, "locationId": "uuid địa điểm của job-service", "locationName": "Cầu Giấy",
    "locationParentId": "uuid tỉnh/thành chứa locationId", "searchable": true,
    "cvAttachmentId": "uuid",
    "summary": "...", "eduLevel": 6, "education": "ĐH Bách khoa - CNTT",
    "skills": [{"skill": "Java", "yearsOfExperience": 1}]
  }
}
```

- Một User có đúng một CV profile nên **`cvId` = `userId`** (FE gọi gợi ý bằng `cvId=<userId>`).
- `eduLevel` là **số** 0–7 (Jackson `@JsonValue`), map sang `EduLevel`; `6` (Sinh viên) → level `INTERN`. Các giá trị khác không suy ra level (điểm level trung tính).
- Số năm của **từng** skill được giữ trong payload (`skill_years`) để chấm điểm skill; kinh nghiệm tính theo các skill liên quan tới job. `years_experience` (năm lớn nhất) chỉ còn để lọc HR theo số năm tối thiểu.
- `positionCode` trùng Level (INTERN … MANAGER) nên dùng làm cấp bậc.
- `summary` vào dense và sparse (đã loại PII); `education` vào phần học vấn (được tách từ vào sparse).
- `locationId` dùng chung danh mục địa điểm với job-service, nên so được địa điểm CV với địa điểm job. `locationParentId` (user-cv lấy từ `GET /api/v1/jobs/locations`) cho biết tỉnh/thành, để cùng tỉnh khác quận vẫn được điểm gần.
- `searchable` do ứng viên bật trong trang Hồ sơ CV. Event cũ không có trường này thì lấy `AI_CV_SEARCHABLE_DEFAULT` (mặc định `false`).
- Event không còn link MinIO ký sẵn (trước đây là `cvAttachmentUrl`).
- `cv_profile.deleted` (`data = {"userId": ...}`): xóa CV khỏi Qdrant.

### `ingestion/events.py`: `EventHandler`

| Event | Hành động |
|-------|-----------|
| `job.created`, `job.updated`, `job.closed` | Index lại toàn bộ từ `JobRes` trong `data` (closed giữ point cho thống kê, `status = CLOSED`) |
| `job.expired` | Như trên, ép `status = CLOSED` |
| `job.deleted` | Xóa point |
| `cv_profile.created`, `cv_profile.updated` | Index lại toàn bộ CV |
| `cv_profile.deleted` | Xóa point của CV |

- **Idempotent:** mỗi `eventId` chỉ xử lý một lần (lưu ở RAM hoặc Redis, TTL 7 ngày). Kafka có thể giao lại event cũ; có test bảo đảm event `created` giao lại sau khi đã `deleted` không làm job "sống lại".
- **Bỏ event cũ đến muộn:** nếu `data.version` nhỏ hơn version của bản đang index thì bỏ qua.
- **Idempotent theo từng index:** key Redis là `evt:<collection jobs>+<collection candidates>:<eventId>`, nên dựng lại index mới (collection khác) từ Kafka không bị coi là trùng.

### `ingestion/consumer.py`: Kafka consumer

Bật bằng `AI_KAFKA_ENABLED=true`; chạy nền trong lifespan của FastAPI, nghe `job.events` và `cv.profile.events` (group `ai-matching`).

| Tình huống | Xử lý |
|------------|-------|
| Xử lý xong | Commit offset (`enable_auto_commit=false`, commit sau khi xử lý: "ít nhất một lần") |
| Message sai định dạng (JSON hỏng, `type` lạ, dữ liệu sai) | Đẩy ngay sang `<topic>.dlq` (header `dlq-reason`), commit, xử lý tiếp |
| Lỗi tạm thời (Qdrant/Redis/OpenAI) | Thử tối đa 3 lần (chờ 0.5s rồi 1s giữa các lần); vẫn lỗi thì đẩy sang DLQ |
| Không đẩy được DLQ (Kafka lỗi) | Không commit, đọc lại message đó sau khi kết nối lại |
| Kafka sập | API gợi ý vẫn chạy; `/health` báo `kafka.connected=false`; tự kết nối lại |
| Qdrant chưa sẵn sàng lúc khởi động | Thử lại tối đa 10 lần (1, 2, 4... 10 giây) |

- Thứ tự: key Kafka là jobId/userId nên event của cùng một job/CV nằm cùng partition và được xử lý tuần tự.
- Group mới đọc từ đầu topic (`auto_offset_reset=earliest`), nên dựng lại được toàn bộ index từ Kafka (trong thời gian topic còn giữ message).
- `/health` trả `kafka: {enabled, connected, topics, lastError, stats: {processed, duplicate, dead_letter}}`.
- Topic DLQ đang dựa vào Kafka tự tạo topic (mặc định của image `apache/kafka`). Môi trường tắt tự tạo topic thì cần tạo trước `job.events.dlq`, `cv.profile.events.dlq`.
- **API nội bộ thay Kafka khi dev:** `POST /ai/internal/events/job` và `/cv`, nhận đúng message Kafka qua HTTP. **Mặc định tắt**, bật bằng `AI_INTERNAL_API_ENABLED=true`. Không được mở route này qua API gateway.

---

## 5. Tính năng 3: Gợi ý (`app/retrieval/`, `app/explain/`)

### Pipeline (`retrieval/service.py`)
1. Đọc point nguồn (CV hoặc job) **kèm vector** từ Qdrant. Chưa index → 404. Nhờ vậy lúc search **không gọi OpenAI**.
2. Hard filter (`filters.py`), đặt **trong prefetch**:
   - Job: `status = OPEN`, `deadline_ts >= now`, location / jobType / industry, lương (job "thỏa thuận" vẫn qua), loại job đã apply (`excludeJobIds`), loại job có skill `must_have` mà CV không có (`exclude_jobs_missing_must_have`: `must_not` + `MatchExcept` trên `must_have_skills`; job không có must_have vẫn giữ).
   - Ứng viên: chỉ CV `searchable = true`, có đủ skill `must_have` của job (`require_must_have_of_job`: mỗi skill một `MatchValue` trên `skills`), cùng location / level / số năm tối thiểu.
   - Lọc must_have ngay ở đây vì nếu chỉ loại sau re-score, top-50 giống nhất có thể toàn kết quả thiếu must_have (hay gặp khi must_have là skill phổ biến như Java), còn kết quả đủ must_have đứng ngoài top-50 không hiện ra. Test: `tests/test_must_have_prefilter.py`.
3. Prefetch dense top-50 + sparse top-50, fusion RRF → top-50.
4. Re-score (`scoring.py`) với trọng số ở `weights.yaml` (công thức: ARCHITECTURE.md mục 3.6 bước 5):
   - `semantic`: cosine dense CV - job đã hiệu chỉnh theo model (`semantic_calibration`), điểm **tuyệt đối**; RRF chỉ dùng để lấy ứng viên. Vector dense của kết quả được lấy kèm (`with_vectors=["dense"]`).
   - `skill`: mỗi skill bắt buộc khớp được tính theo **số năm của chính skill đó** (`skill_years` trong payload CV); skill gần đúng (`skills_related.yaml`) được nửa điểm.
   - `exp`: số năm lớn nhất trong các skill **liên quan tới job**. `level`: thiếu bậc trừ nặng hơn thừa bậc. `location`: theo `location_ids` [quận, tỉnh], job remote luôn 1.
   - Không còn thành phần lương.
   Luật cứng (loại): thiếu skill `must_have` (kiểm tra lại cho chắc), đáp ứng dưới một nửa skill bắt buộc (`coverage < 0.5`), CV thấp hơn job từ 2 bậc hoặc cao hơn từ 3 bậc, `final < τ = 0.5`.
5. Đa dạng hóa: mỗi công ty tối đa 3 job.
6. Giải thích (`explain/template.py`): kỹ năng khớp / gần đúng (`relatedSkills`, dạng "spring framework ≈ spring boot") / còn thiếu, nhận xét cấp bậc, kinh nghiệm, địa điểm, gợi ý bổ sung.

Khi thiếu dữ liệu ở một vế (CV không ghi level, không ghi số năm...), điểm thành phần là 0.5 (trung lập). Point CV index trước khi có `skill_years` / `location_ids` vẫn chấm được (dùng `years_experience`; địa điểm chỉ chắc khi trùng quận, còn lại trung lập) cho tới khi ứng viên lưu lại CV.

### Bộ đánh giá (`eval/`)

```
uv run python -m eval.run                       # embedding "hashing", cả dataset.yaml và holdout.yaml
uv run python -m eval.run --provider openai     # như production (cần AI_OPENAI_API_KEY)
uv run python -m eval.run --check-thresholds    # exit 1 nếu dưới eval/thresholds.yaml (CI)
```

`dataset.yaml` (28 CV × 20 job, 9 ngành) dùng để chọn trọng số / ngưỡng; `holdout.yaml` (14 CV × 10 job, ngành khác) chỉ để xác nhận. Nhãn 2 / 1 / 0 đặt trước khi chạy. Đổi model embedding thì đặt lại `semantic_calibration` theo dòng "Cosine trung vị" của report. `tests/test_eval_quality.py` chạy bản "hashing" trong pytest.

### API

```
GET /ai/recommendations/jobs?cvId=...&locationId=<uuid>&industryId=<uuid>&jobType=INTERNSHIP
                            &salaryMin=30000000&excludeJobIds=a&excludeJobIds=b&limit=10
# locationId / industryId: id lấy từ GET /api/v1/locations, /api/v1/industries của job-service
# (khuyến nghị). Chọn tỉnh thì ra cả job ở quận thuộc tỉnh đó. Vẫn hỗ trợ lọc theo tên:
# location=Hà Nội&industry=...
GET /ai/search/candidates?jobId=...&location=...&level=SENIOR&minYears=3&limit=20
```

Ví dụ response (rút gọn):

```json
{
  "cvId": "cv-1",
  "items": [{
    "jobId": "j-ok",
    "score": 0.9984,
    "breakdown": {"semantic": 0.93, "skill": 1.0, "level": 1.0, "exp": 1.0, "location": 1.0, "recency": 0.97},
    "explanation": {
      "matchSummary": "Bạn có 4/4 kỹ năng bắt buộc (java, spring boot, postgresql, kafka). Cấp bậc phù hợp.",
      "matchedSkills": ["java", "spring boot", "postgresql", "kafka"],
      "missingSkills": [],
      "niceToHaveMatched": [],
      "relatedSkills": [],
      "suggestion": null
    },
    "job": {"job_id": "j-ok", "title": "Lập trình viên Java Backend", "company_id": "c1", "...": "..."}
  }]
}
```

### Constraint compliance (mục 3.11.4): đạt 100% trong test
`tests/test_retrieval_e2e.py` kiểm tra kết quả **không bao giờ** chứa job quá hạn, job đã đóng, job đã apply, job thiếu skill `must_have`. HR **không** thấy CV `searchable = false`.

---

## 6. Tính năng 4: Parse CV (`app/parsing/`)

`POST /ai/cv/parse` (multipart, field `file`). candidate-service gọi API này sau khi lưu file lên MinIO.

1. `pdf.py`: kiểm tra **magic bytes** `%PDF-` (không tin đuôi file), tối đa 5MB và 10 trang, trích text bằng `pdfplumber`. Ít hơn 50 ký tự thì coi là PDF scan.
2. `service.py`: **tách email/SĐT bằng regex rồi xóa khỏi text** (cùng link LinkedIn/GitHub...) trước khi gửi LLM, đúng quy định "không gửi email/SĐT sang OpenAI" ở mục 3.12. Email/SĐT vẫn được trả về cho User từ kết quả regex.
3. `extractor.py`: gpt-4o-mini Structured Outputs. Text CV nằm trong `<cv_text>...</cv_text>`, system prompt dặn bỏ qua mọi chỉ dẫn trong CV. Schema gửi LLM **không có** field email/phone.
4. Hậu xử lý: chuẩn hóa skill và gộp trùng (`ReactJS` + `React.js` → `react`, giữ số năm lớn nhất), chuẩn hóa chứng chỉ, tự tính `yearsExperience` từ danh sách kinh nghiệm khi CV không ghi (gộp các khoảng làm song song, tính cả tháng hiện tại).

| Mã lỗi | Khi nào |
|--------|---------|
| 413 | File quá 5MB |
| 415 `NOT_PDF` | Không phải PDF |
| 422 `INVALID_PDF` / `SCANNED_PDF` | PDF hỏng / dạng ảnh scan |
| 502 | LLM lỗi hoặc từ chối |
| 503 | Chưa cấu hình `AI_OPENAI_API_KEY` |

Có test đi trọn quy trình: PDF → parse → lưu CV → index → gợi ý đúng job, và kiểm tra Qdrant không chứa tên, email, SĐT.

**Lỗi thật đã phát hiện và sửa nhờ test:** link không có `http`/`www` (ví dụ `linkedin.com/in/ten`) trước đây không bị loại khỏi văn bản.

---

## 7. Bổ sung cho CV sinh viên / mới ra trường

CV sinh viên thường ít skill, không có kinh nghiệm đi làm, chủ yếu là đồ án. Ba thay đổi:

**a. Mục `projects` trong CV** (`CvProject`: `name`, `role`, `technologies`, `summary`)
- LLM parse CV được dặn trích dự án / đồ án (không lấy link GitHub, demo).
- Đưa vào **dense** (khối `Projects:`), **sparse** (token công nghệ) và payload.
- **Công nghệ dùng trong dự án được tính như skill**: payload `skills` = skill tự khai ∪ công nghệ dự án (có thêm `project_skills` để biết nguồn). Ví dụ CV chỉ khai `Java` nhưng có đồ án dùng Spring Boot, PostgreSQL, Kafka: job Junior Java từ 1/4 lên 4/4 kỹ năng bắt buộc.

**b. Chuyên ngành vào nhánh sparse**
`Công nghệ thông tin` được tách từ thành `công_nghệ thông_tin` và thêm vào sparse text, nên job ghi "ưu tiên sinh viên ngành Công nghệ thông tin" khớp được theo từ khóa (trước đây chuyên ngành chỉ có ở dense).

**c. Dự phòng cho CV sơ sài** (ARCHITECTURE.md mục 5, điểm 16)
- CV có **ít hơn 3 skill** (tính cả công nghệ dự án; `thin_cv_min_skills` trong `weights.yaml`) là CV sơ sài.
- Nếu gợi ý chặt chưa đủ `limit` job, bù thêm theo thứ tự: job **khớp yếu hơn** (không đạt `s_skill ≥ 0.3` hoặc `τ`), rồi **job mới đăng nhất** (20 job, `fallback_newest_limit`), mỗi nhóm xếp theo điểm.
- Job bù có `isFallback: true` và luôn đứng sau job khớp chặt. Response có `cvIsThin: true` và `notice` nhắc User bổ sung kỹ năng, dự án.
- **Vẫn giữ nguyên các ràng buộc cứng:** hard filter (hết hạn, đã đóng, đã apply, filter người dùng) và skill `must_have`, nên constraint compliance vẫn 100% (có test riêng cho nhánh bù).
- CV bình thường (từ 3 skill trở lên) **không bao giờ** nhận job bù.

Response mới:

```json
{
  "cvId": "thin",
  "cvIsThin": true,
  "notice": "CV của bạn còn ít thông tin về kỹ năng. Hãy bổ sung kỹ năng, dự án hoặc đồ án đã làm để nhận gợi ý chính xác hơn.",
  "items": [
    {"jobId": "j-intern", "score": 0.85, "isFallback": false, "...": "..."},
    {"jobId": "j-junior", "score": 0.273, "isFallback": true, "...": "..."}
  ]
}
```

## 8. Cấu hình mới

| Biến | Mặc định | Ý nghĩa |
|------|----------|---------|
| `AI_EMBEDDING_PROVIDER` | `openai` | `openai` hoặc `hashing` (dev/test) |
| `AI_OPENAI_API_KEY` | – | Bắt buộc khi dùng OpenAI; không có thì API parse CV trả 503 |
| `AI_OPENAI_EMBEDDING_MODEL` | `text-embedding-3-small` | |
| `AI_OPENAI_CHAT_MODEL` | `gpt-4o-mini` | Model parse CV |
| `AI_OPENAI_TIMEOUT_SECONDS` | `15` | |
| `AI_EMBEDDING_DIMENSION` | `1536` | |
| `AI_EMBEDDING_CACHE` | `memory` | `redis`, `memory` hoặc `none` |
| `AI_QDRANT_URL` | `http://localhost:6333` | Hoặc `:memory:` để chạy trong RAM |
| `AI_QDRANT_API_KEY` | – | |
| `AI_INTERNAL_API_ENABLED` | `false` | Bật API nội bộ nhận event qua HTTP |
| `AI_CV_MAX_BYTES` / `AI_CV_MAX_PAGES` / `AI_CV_MAX_CHARS` | 5MB / 10 / 24000 | Giới hạn parse CV |

Trọng số và ngưỡng gợi ý nằm ở `app/retrieval/weights.yaml` (tổng trọng số phải bằng 1, sai là báo lỗi lúc khởi động).

---

## 9. Chạy thử local (không cần Docker, không cần OpenAI)

```bash
cd ai-matching
AI_QDRANT_URL=:memory: AI_EMBEDDING_PROVIDER=hashing AI_INTERNAL_API_ENABLED=true \
  uv run uvicorn app.main:app --port 8000
# Swagger: http://localhost:8000/docs
# 1. POST /ai/internal/events/job  {"eventId":"e1","type":"job.created","data":{JobRes...}}
# 2. POST /ai/internal/events/cv   {"eventId":"e2","type":"cv_profile.created","data":{CVProfileEventData...}}
# 3. GET  /ai/recommendations/jobs?cvId=<userId>
```

---

## 10. Còn lại

**Làm được ngay khi có OpenAI API key:**
- [ ] Chạy thử parse CV và embedding với OpenAI thật, kiểm tra chất lượng trích xuất trên CV tiếng Việt.
- [ ] Giải thích bằng LLM (viết lại `matchSummary` tự nhiên hơn), cache Redis, dùng template làm đường lui.
- [ ] HR tìm bằng câu hỏi tự do ("Java dev biết Kafka ở Hà Nội"): LLM tách thành `{semantic_text, skills, filters}`.

**Chờ nhóm khác:**
- [x] user-cv gửi `cv_profile.deleted` khi xóa CV và có cờ `searchable`.
- [ ] Script `reindex` từ Postgres: chờ job-service / candidate-service có DB.
- [x] Chạy với Kafka + Qdrant + Redis server thật (docker-compose) và image ai-matching: kiểm thử đầu-cuối đạt.
- [ ] `POST /ai/feedback`: cần chốt nơi lưu feedback (Phase 8).

**Cần quyết định:**
- [ ] OCR cho PDF scan: phải cài `tesseract-ocr` + `tesseract-ocr-vie` vào image Docker (image to thêm khoảng 100MB). Hiện trả 422 `SCANNED_PDF` và nhắc User điền form.
- [ ] Bộ đánh giá Phase 8 (golden dataset có nhãn) để tune `weights.yaml`.
