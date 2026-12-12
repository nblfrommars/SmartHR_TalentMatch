"""API match-score: điểm của một cặp CV - job (application-service lưu khi User apply)."""

import httpx
import pytest

from app.core.config import Settings
from app.core.container import build_container
from app.ingestion.events import CvEvent, JobEvent
from app.main import create_app
from tests.factories import USER_ID, cv_envelope, job_envelope, make_cv_profile, make_job_res


@pytest.fixture
async def http():
    container = await build_container(
        Settings(qdrant_url=":memory:", embedding_provider="hashing", embedding_dimension=256)
    )
    jobs = [
        make_job_res("job-java"),
        make_job_res(
            "job-acct",
            title="Kế toán",
            description="Lập báo cáo thuế",
            skills=[{"skill": "Excel", "mustHave": True, "required": True}],
        ),
    ]
    for j in jobs:
        await container.events.handle_job(JobEvent.model_validate(job_envelope("job.created", j)))
    await container.events.handle_cv(
        CvEvent.model_validate(cv_envelope("cv_profile.created", make_cv_profile()))
    )
    app = create_app()
    app.state.container = container
    async with httpx.AsyncClient(
        transport=httpx.ASGITransport(app=app), base_url="http://test"
    ) as client:
        yield client, container
    await container.close()


async def score(client, job_id, headers=None, cv_id=USER_ID):
    return await client.get(
        "/ai/match-score", params={"cvId": cv_id, "jobId": job_id}, headers=headers or {}
    )


async def test_good_pair(http):
    client, _ = http
    body = (await score(client, "job-java")).json()

    assert body["cvId"] == USER_ID and body["jobId"] == "job-java"
    assert body["passed"] is True
    assert 0.7 < body["score"] <= 1
    assert body["explanationForCandidate"]["matchSummary"].startswith("Bạn có 4/4")
    assert body["explanationForRecruiter"]["matchSummary"].startswith("Ứng viên có 4/4")
    assert 0 <= body["breakdown"]["semantic"] <= 1


async def test_bad_pair_still_scored_but_not_passed(http):
    client, _ = http
    body = (await score(client, "job-acct")).json()

    assert body["passed"] is False  # thiếu must_have excel
    assert body["score"] < 0.5
    assert body["explanationForRecruiter"]["missingSkills"] == ["excel"]


async def test_score_matches_recommendation_ranking_order(http):
    client, _ = http
    good = (await score(client, "job-java")).json()["score"]
    bad = (await score(client, "job-acct")).json()["score"]
    assert good > bad


async def test_not_indexed_is_404(http):
    client, _ = http
    assert (await score(client, "job-x")).status_code == 404
    assert (await score(client, "job-java", cv_id="cv-x")).status_code == 404


HR = {"X-User-Id": "hr-1", "X-User-Role": "HR"}
OWN = {"X-User-Id": USER_ID, "X-User-Role": "USER"}


async def test_permissions(http):
    client, container = http
    # CV chưa cho phép tìm thấy: HR không chấm được (404, không lộ CV có tồn tại hay không)
    assert (await score(client, "job-java", HR)).status_code == 404
    await container.indexer.set_cv_searchable(USER_ID, True)
    body = (await score(client, "job-java", HR)).json()
    assert body["explanationForRecruiter"]["matchSummary"].startswith("Ứng viên có")

    assert (await score(client, "job-java", OWN)).is_success
    other = {"X-User-Id": "someone-else", "X-User-Role": "USER"}
    assert (await score(client, "job-java", other)).status_code == 403


async def test_candidate_does_not_see_recruiter_view_or_bonus_skills(http):
    client, container = http
    await container.events.handle_job(
        JobEvent.model_validate(
            job_envelope(
                "job.created",
                make_job_res(
                    "job-bonus",
                    skills=[
                        {"skill": "Java", "mustHave": True, "required": True},
                        {"skill": "Docker", "mustHave": False, "required": False},
                    ],
                ),
            )
        )
    )
    body = (await score(client, "job-bonus", OWN)).json()
    assert body["explanationForRecruiter"] is None
    assert body["explanationForCandidate"]["niceToHaveMatched"] == []
    assert "cộng điểm" not in body["explanationForCandidate"]["matchSummary"]
    # HR vẫn thấy kỹ năng Điểm cộng ứng viên có
    await container.indexer.set_cv_searchable(USER_ID, True)
    recruiter = (await score(client, "job-bonus", HR)).json()["explanationForRecruiter"]
    assert recruiter["niceToHaveMatched"] == ["docker"]


async def test_candidate_cannot_score_closed_or_expired_job(http):
    client, container = http
    for job_id, overrides in (
        ("job-closed", {"status": "CLOSED"}),
        ("job-expired", {"deadline": "2020-01-01T00:00:00Z"}),
    ):
        await container.events.handle_job(
            JobEvent.model_validate(job_envelope("job.created", make_job_res(job_id, **overrides)))
        )
        assert (await score(client, job_id, OWN)).status_code == 404
        # Lời gọi nội bộ / ADMIN vẫn chấm được
        assert (await score(client, job_id)).is_success


async def test_hr_cannot_score_job_without_known_owner(http):
    client, container = http
    await container.events.handle_job(
        JobEvent.model_validate(
            job_envelope("job.created", make_job_res("job-old", createdBy=None))
        )
    )
    await container.indexer.set_cv_searchable(USER_ID, True)
    assert (await score(client, "job-old", HR)).status_code == 403
