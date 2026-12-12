"""Skill must_have được lọc ngay trong prefetch của Qdrant (filters.py), không chỉ loại sau.

Lỗi cũ: Qdrant trả top-N giống nhất, rồi mới loại kết quả thiếu must_have. Khi top-N toàn kết quả
thiếu must_have thì kết quả đủ must_have nhưng đứng ngoài top-N không bao giờ hiện ra.
Các test dưới đặt prefetch_limit / fusion_limit = 3 để tái hiện đúng tình huống đó.
"""

from datetime import UTC, datetime

import pytest
from qdrant_client import models as qm

from app.core.config import Settings
from app.core.container import build_container
from app.retrieval import filters
from app.vectorstore import Kind
from tests.factories import make_cv, make_job

JAVA_SKILLS = [{"name": n} for n in ["java", "spring boot", "postgresql"]]


async def _container(jobs, cvs):
    container = await build_container(
        Settings(qdrant_url=":memory:", embedding_provider="hashing", embedding_dimension=256)
    )
    await container.indexer.index_jobs(jobs)
    await container.indexer.index_cvs(cvs)
    recommender = container.recommender
    recommender.config = recommender.config.model_copy(
        update={"prefetch_limit": 3, "fusion_limit": 3}
    )
    return container


@pytest.fixture
async def hr_setup():
    # Must-have là skill PHỔ BIẾN (java): IDF thấp nên BM25 không kéo CV có java lên.
    # 10 CV rất giống tin (Kotlin + đủ các skill khác) nhưng thiếu java chiếm hết top-N;
    # 5 CV có java đứng ngoài.
    # (Skill hiếm như kubernetes thì BM25 tự kéo lên nhờ IDF cao, lỗi cũ ít gặp hơn.)
    similar = [
        make_cv(
            f"cv-kotlin-{i}",
            userId=f"u-k-{i}",
            skills=[{"name": n} for n in ["kotlin", "spring boot", "postgresql", "kafka"]],
        )
        for i in range(10)
    ]
    java = [
        make_cv(
            f"cv-java-{i}",
            userId=f"u-j-{i}",
            headline="Lập trình viên",
            skills=[{"name": n} for n in ["java", "spring boot"]],
        )
        for i in range(5)
    ]
    job = make_job("job-java", mustHaveSkills=["java"])
    container = await _container([job], [*similar, *java])
    yield container
    await container.close()


async def test_hr_search_finds_must_have_candidates_outside_top_n(hr_setup):
    recommender = hr_setup.recommender
    # Không lọc must_have: top 3 của hybrid toàn CV thiếu java, re-score loại hết (tái hiện lỗi cũ)
    job = await recommender._source(Kind.JOB, "job-java")
    old_hits = await recommender._hybrid(Kind.CV, job, filters.candidate_filter())
    assert all(h.payload["cv_id"].startswith("cv-kotlin-") for h in old_hits)

    matches = await recommender.search_candidates("job-java", filters.candidate_filter())
    assert len(matches) == 3  # đủ fusion_limit, toàn CV có java
    assert all(m.ref_id.startswith("cv-java-") for m in matches)


@pytest.fixture
async def user_setup():
    # 5 tin rất giống CV nhưng bắt buộc Golang; 1 tin bắt buộc Java (CV có); 1 tin không bắt buộc gì
    golang = [
        make_job(f"job-go-{i}", companyId=f"c-go-{i}", mustHaveSkills=["golang"]) for i in range(5)
    ]
    java = make_job(
        "job-java",
        companyId="c-java",
        title="Kỹ sư phần mềm",
        description="Xây dựng hệ thống nội bộ.",
        mustHaveSkills=["java"],
    )
    free = make_job(
        "job-free",
        companyId="c-free",
        title="Lập trình viên",
        description="Bảo trì ứng dụng.",
    )
    cv = make_cv("cv-java", skills=JAVA_SKILLS)
    container = await _container([*golang, java, free], [cv])
    yield container
    await container.close()


async def test_recommendations_skip_jobs_whose_must_have_the_cv_lacks(user_setup):
    now = datetime.now(UTC)
    result = await user_setup.recommender.recommend_jobs("cv-java", filters.job_filter(now))
    ids = {m.ref_id for m in result.matches}
    assert {"job-java", "job-free"} <= ids
    assert not any(i.startswith("job-go-") for i in ids)


async def test_must_have_filter_semantics_on_jobs(user_setup):
    store = user_setup.store
    now = datetime.now(UTC)

    async def visible(cv_skills):
        flt = filters.exclude_jobs_missing_must_have(filters.job_filter(now), cv_skills)
        points, _ = await store.client.scroll(
            store.collection(Kind.JOB), scroll_filter=flt, limit=50, with_payload=True
        )
        return {p.payload["job_id"] for p in points}

    # Tin không có must_have luôn được giữ; CV không có skill nào thì loại mọi tin có must_have
    assert await visible([]) == {"job-free"}
    assert await visible(["java"]) == {"job-free", "job-java"}
    assert await visible(["java", "golang"]) == {"job-free", "job-java"} | {
        f"job-go-{i}" for i in range(5)
    }


def test_filter_builders_leave_filter_unchanged_without_must_have():
    base = filters.candidate_filter()
    assert filters.require_must_have_of_job(base, []) is base
    assert filters.require_must_have_of_job(base, None) is base

    combined = filters.require_must_have_of_job(base, ["docker", "docker", "kubernetes"])
    conditions = [c for c in combined.must if isinstance(c, qm.FieldCondition)]
    assert [c.key for c in conditions] == ["skills", "skills"]  # bỏ trùng, giữ thứ tự
    assert conditions[0].match.any == ["docker"]
    # Mọi cách viết đã biết: point index bằng tên cũ vẫn khớp
    assert {"kubernetes", "k8s"} <= set(conditions[1].match.any)
