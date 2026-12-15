# ai-matching

AI Matching service của SmartHR TalentMatch (Python 3.11 + FastAPI): parse CV, đồng bộ Qdrant, hybrid search, re-scoring, giải thích kết quả. Thiết kế chi tiết xem [`ARCHITECTURE.md`](../ARCHITECTURE.md) mục 3.4 – 3.11.

## Cấu trúc

```
app/
├── main.py         # create_app(): FastAPI + middleware + routers
├── core/           # config (env AI_*), logging, middleware, container (khởi tạo thành phần)
├── api/            # Routers: /health, /ai/recommendations, /ai/search, /ai/cv/parse, /ai/internal
├── skills/         # Chuẩn hóa skill: skills_catalog.yaml (danh mục đa ngành) + SkillNormalizer
├── schemas/        # Pydantic: JobSnapshot, CvSnapshot (event), CvSchema (kết quả parse)
├── documents/      # Job/CV → IndexDocument (dense text, sparse text, payload không PII)
├── text/           # Làm sạch HTML, loại PII, tách từ tiếng Việt (pyvi)
├── embedding/      # Dense (OpenAI/hashing) + sparse BM25, cache embedding
├── vectorstore/    # Qdrant: collection, upsert, payload, đọc lại vector
├── ingestion/      # Indexer + xử lý job/cv events (idempotent); Kafka consumer chưa nối
├── parsing/        # PDF → text → JSON CV (POST /ai/cv/parse)
├── retrieval/      # Hybrid search, filter, re-score (weights.yaml), API gợi ý
└── explain/        # Giải thích kết quả match (template; LLM ở bước sau)
tests/
```

## Chạy local

```bash
cd ai-matching
uv sync --extra dev                       # tạo .venv và cài dependency
cp .env.example .env
uv run uvicorn app.main:app --reload --port 8000
curl localhost:8000/health
```

## Chạy thử không cần Docker / OpenAI

```bash
AI_QDRANT_URL=:memory: AI_EMBEDDING_PROVIDER=hashing AI_INTERNAL_API_ENABLED=true \
  uv run uvicorn app.main:app --port 8000
```

Nạp job/CV qua `POST /ai/internal/events/job|cv` (đúng message Kafka của job-service / user-cv), rồi gọi `GET /ai/recommendations/jobs?cvId=...`. Chi tiết: [`docs/03-index-search-parse.md`](docs/03-index-search-parse.md).

## Test và lint

```bash
uv run pytest
uv run ruff check .
```

## Chạy bằng Docker

```bash
cd ai-matching
docker build -t smarthr/ai-matching:dev .
docker run --rm -p 8000:8000 --env-file .env smarthr/ai-matching:dev
curl localhost:8000/health
```

Image gồm 2 stage: stage đầu dùng `uv` cài dependency theo `uv.lock` (không gồm nhóm `dev`), stage sau chỉ chứa venv và thư mục `app/`, chạy bằng user không phải root, có `HEALTHCHECK` gọi `/health`.

## Chuẩn hóa skill

Danh mục `app/skills/skills_catalog.yaml` gồm 910 kỹ năng của 21 nhóm ngành, có tên tiếng Việt, tiếng Anh và các cách viết khác. Thêm hoặc sửa kỹ năng:

```yaml
- name: "Pha chế cà phê"        # tên chuẩn, tối đa 50 ký tự
  en: "Coffee brewing"
  group: "Nhà hàng - Khách sạn"
  aliases: ["barista", "pha cà phê"]  # chỉ cách viết khác của CÙNG kỹ năng
```

Không cần ghi cách viết không dấu, khác hoa thường, `-`/`_`, số phiên bản (`Java 17`), mức độ (`Excel nâng cao`, `Tiếng Nhật N2`) hay nhiều kỹ năng trong một ô (`PostgreSQL/Redis`): normalizer tự xử lý. Loader báo lỗi nếu một cách viết thuộc hai kỹ năng (so cả khi bỏ dấu). Kỹ năng khác nhau nhưng gần giống thì khai báo ở `skills_related.yaml`.

user-cv dùng chung danh mục này. Sửa xong phải chép sang, nếu không pytest và CI báo lỗi:

```bash
cp app/skills/skills_catalog.yaml ../backend/user-cv/src/main/resources/skills/
```

Đổi quy tắc nhận diện trong `normalizer.py` thì sửa cả `SkillCatalog.java`, thêm ví dụ vào `tests/skill_cases.yaml` rồi chép sang; test hai bên cùng chạy file này:

```bash
cp tests/skill_cases.yaml ../backend/user-cv/src/test/resources/skills/
```

```python
from app.skills import get_normalizer, to_sparse_token

n = get_normalizer()
n.normalize_many(["ReactJS", "k8s", "ke toan"])  # ["react", "kubernetes", "kế toán"]
n.split("PostgreSQL/Redis")  # ["postgresql", "redis"]
to_sparse_token("spring boot")  # "spring_boot" (token cho BM25)
to_sparse_token("c++")  # "c_plus_plus"
```

## Dựng document cho Qdrant

Chi tiết xem [`docs/02-document-builder.md`](docs/02-document-builder.md).

```python
from app.documents import build_job_document
from app.schemas import JobSnapshot

doc = build_job_document(JobSnapshot.model_validate(event["payload"]))
doc.dense_text  # gửi đi embedding (OpenAI)
doc.sparse_text  # đưa vào BM25 (fastembed)
doc.payload  # lưu vào Qdrant để filter / re-score
```

## Tài liệu

- [`docs/01-khung-ban-dau.md`](docs/01-khung-ban-dau.md): khung service
- [`docs/02-document-builder.md`](docs/02-document-builder.md): dựng document cho Qdrant
- [`docs/03-index-search-parse.md`](docs/03-index-search-parse.md): encode, Qdrant, gợi ý, parse CV, Kafka
- [`docs/04-bao-mat-openai-van-hanh.md`](docs/04-bao-mat-openai-van-hanh.md): phân quyền, match-score, cache, LLM, chống prompt injection
