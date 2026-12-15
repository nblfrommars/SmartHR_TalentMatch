"""Một ô ghi nhiều kỹ năng ("PostgreSQL/Redis") phải khớp như khi ghi riêng từng kỹ năng."""

from datetime import UTC, datetime

import pytest

from app.core.config import Settings
from app.core.container import build_container
from app.main import refresh_skill_names
from app.retrieval import filters
from app.skills import get_normalizer, merge_skill_years
from app.vectorstore import Kind
from tests.factories import make_cv, make_job


@pytest.fixture
async def container():
    container = await build_container(
        Settings(qdrant_url=":memory:", embedding_provider="hashing", embedding_dimension=256)
    )
    yield container
    await container.close()


def skills(*names, years=3):
    return [{"name": name, "years": years} for name in names]


async def recommended(container, cv_id):
    now = datetime.now(UTC)
    result = await container.recommender.recommend_jobs(cv_id, filters.job_filter(now), now=now)
    return {m.ref_id: m for m in result.matches if not m.is_fallback}


@pytest.mark.parametrize("must", [["PostgreSQL/Redis"], ["PostgreSQL", "Redis"]])
@pytest.mark.parametrize("cv", [["Java", "PostgreSQL", "Redis"], ["Java", "Redis, PostgreSQL"]])
async def test_combined_and_separate_skills_match_both_ways(container, must, cv):
    await container.indexer.index_jobs(
        [make_job("job", requiredSkills=["Java"], mustHaveSkills=must, niceToHaveSkills=[])]
    )
    await container.indexer.index_cvs([make_cv("cv", skills=skills(*cv))])

    match = (await recommended(container, "cv"))["job"]
    assert set(match.explanation.matched_skills) == {"java", "postgresql", "redis"}
    assert match.explanation.missing_skills == []
    found = await container.recommender.search_candidates("job", filters.candidate_filter())
    assert [m.ref_id for m in found] == ["cv"]


async def test_points_indexed_before_the_fix_are_repaired_at_startup(container):
    await container.indexer.index_jobs(
        [make_job("job", requiredSkills=["Java"], mustHaveSkills=["Redis"], niceToHaveSkills=[])]
    )
    await container.indexer.index_cvs([make_cv("cv", skills=skills("Java", "Redis", "Docker"))])
    old_job = {"required_skills": ["java", "redis/docker"], "must_have_skills": ["redis/docker"]}
    await container.store.set_payload(Kind.JOB, "job", old_job)
    assert "job" not in await recommended(container, "cv")

    await refresh_skill_names(container)

    assert "job" in await recommended(container, "cv")
    payload = await container.store.get_payload(Kind.JOB, "job")
    assert payload["must_have_skills"] == ["redis", "docker"]
    assert payload["title"]  # các trường khác giữ nguyên
    assert await container.indexer.refresh_skill_names() == 0


async def test_startup_continues_when_the_index_cannot_be_refreshed(container, monkeypatch):
    async def broken():
        raise ConnectionError("qdrant")

    monkeypatch.setattr(container.indexer, "refresh_skill_names", broken)
    await refresh_skill_names(container)


def test_each_skill_in_one_row_gets_the_years_of_that_row():
    rows = [("PostgreSQL/Redis", 2), ("postgres", 5), ("Docker", None)]
    assert merge_skill_years(get_normalizer(), rows) == {
        "postgresql": 5,
        "redis": 2,
        "docker": None,
    }
