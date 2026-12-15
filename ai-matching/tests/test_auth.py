"""Phân quyền theo header của api-gateway (X-User-Id, X-User-Role)."""

import httpx
import pytest

from app.core.config import Settings, get_settings
from app.core.container import build_container
from app.ingestion.events import CvEvent, JobEvent
from app.main import create_app
from tests.factories import cv_envelope, job_envelope, make_cv_profile, make_job_res

ALICE = "aaaaaaaa-0000-4000-8000-00000000a11c"
BOB = "bbbbbbbb-0000-4000-8000-0000000000b0"


def as_user(user_id: str, role: str) -> dict[str, str]:
    return {"X-User-Id": user_id, "X-User-Role": role}


@pytest.fixture
async def http():
    container = await build_container(
        Settings(
            qdrant_url=":memory:",
            embedding_provider="hashing",
            embedding_dimension=256,
            cv_searchable_default=True,
        )
    )
    await container.events.handle_job(
        JobEvent.model_validate(job_envelope("job.created", make_job_res("job-1")))
    )
    await container.events.handle_job(
        JobEvent.model_validate(
            job_envelope("job.created", make_job_res("job-owned", createdBy="hr-owner"))
        )
    )
    for user in (ALICE, BOB):
        await container.events.handle_cv(
            CvEvent.model_validate(cv_envelope("cv_profile.created", make_cv_profile(user)))
        )
    app = create_app()
    app.state.container = container
    async with httpx.AsyncClient(
        transport=httpx.ASGITransport(app=app), base_url="http://test"
    ) as client:
        yield client
    await container.close()


async def recs(client, cv_id, headers):
    return await client.get("/ai/recommendations/jobs", params={"cvId": cv_id}, headers=headers)


async def test_user_sees_only_own_cv(http):
    assert (await recs(http, ALICE, as_user(ALICE, "USER"))).status_code == 200

    other = await recs(http, BOB, as_user(ALICE, "USER"))
    assert other.status_code == 403
    assert "không có quyền" in other.json()["detail"]


async def test_unknown_cv_of_someone_else_is_403_not_404(http):
    """Không để lộ CV nào tồn tại: CV lạ của người khác cũng trả 403."""
    assert (await recs(http, "khong-ton-tai", as_user(ALICE, "USER"))).status_code == 403
    # CV của chính mình nhưng chưa được index thì 404
    assert (await recs(http, "new-user", as_user("new-user", "USER"))).status_code == 404


async def test_admin_can_view_any_cv_and_hr_cannot_get_job_recommendations(http):
    assert (await recs(http, BOB, as_user("admin-1", "ADMIN"))).status_code == 200
    assert (await recs(http, BOB, as_user("hr-1", "HR"))).status_code == 403
    assert (await recs(http, ALICE, as_user(ALICE, ""))).status_code == 403  # không có vai trò


async def test_candidate_search_is_hr_or_admin_only(http):
    url, params = "/ai/search/candidates", {"jobId": "job-1"}
    assert (await http.get(url, params=params, headers=as_user("hr-1", "HR"))).status_code == 200
    assert (await http.get(url, params=params, headers=as_user("a", "ADMIN"))).status_code == 200
    user = await http.get(url, params=params, headers=as_user(ALICE, "USER"))
    assert user.status_code == 403


async def test_hr_only_searches_candidates_for_own_job(http):
    url, params = "/ai/search/candidates", {"jobId": "job-owned"}
    owner = await http.get(url, params=params, headers=as_user("hr-owner", "HR"))
    assert owner.status_code == 200
    other = await http.get(url, params=params, headers=as_user("hr-other", "HR"))
    assert other.status_code == 403
    assert (await http.get(url, params=params, headers=as_user("a", "ADMIN"))).status_code == 200
    score = {"cvId": ALICE, "jobId": "job-owned"}
    assert (
        await http.get("/ai/match-score", params=score, headers=as_user("hr-other", "HR"))
    ).status_code == 403
    assert (
        await http.get("/ai/match-score", params=score, headers=as_user("hr-owner", "HR"))
    ).status_code == 200


async def test_role_header_is_case_insensitive(http):
    assert (await recs(http, ALICE, as_user(ALICE, "user"))).status_code == 200


async def test_parse_cv_requires_user_or_admin(http):
    files = {"file": ("cv.pdf", b"%PDF-1.4", "application/pdf")}
    hr = await http.post("/ai/cv/parse", files=files, headers=as_user("hr-1", "HR"))
    assert hr.status_code == 403


async def test_internal_calls_without_headers_are_allowed_by_default(http):
    """application-service / user-cv gọi nội bộ trong mạng Docker, không qua gateway."""
    assert (await recs(http, BOB, {})).status_code == 200


async def test_require_identity_blocks_calls_without_headers(http, monkeypatch):
    monkeypatch.setenv("AI_REQUIRE_IDENTITY", "true")
    get_settings.cache_clear()
    try:
        response = await recs(http, BOB, {})
        assert response.status_code == 401
        assert (await recs(http, ALICE, as_user(ALICE, "USER"))).status_code == 200
    finally:
        get_settings.cache_clear()


async def test_empty_user_id_from_gateway_is_401_not_internal(http):
    """Gateway gắn X-User-Id rỗng khi token không có `sub`: không được coi là gọi nội bộ."""
    response = await recs(http, BOB, {"X-User-Id": "", "X-User-Role": ""})
    assert response.status_code == 401
    assert (await recs(http, BOB, {"X-User-Id": "  ", "X-User-Role": "ADMIN"})).status_code == 401


async def test_token_without_sub_through_gateway_is_401(http):
    """Token không có `sub`: gateway bỏ hẳn X-User-Id nhưng vẫn gắn X-User-Role (rỗng)."""
    assert (await recs(http, BOB, {"X-User-Role": ""})).status_code == 401
    assert (await recs(http, BOB, {"X-User-Role": "ADMIN"})).status_code == 401


# ---- Tự verify access token (AI_JWT_JWKS_URL + AI_JWT_ISSUER) ----

ISSUER = "http://localhost:8180/realms/smarthr"


@pytest.fixture
def jwt_mode(monkeypatch):
    """Bật verify JWT, thay JWKS từ Keycloak bằng một cặp khóa sinh trong test."""
    import time
    from types import SimpleNamespace

    import jwt as pyjwt
    from cryptography.hazmat.primitives.asymmetric import rsa

    from app.api import auth

    key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    other = rsa.generate_private_key(public_exponent=65537, key_size=2048)

    class FakeJwks:
        def get_signing_key_from_jwt(self, _token):
            return SimpleNamespace(key=key.public_key())

    monkeypatch.setattr(auth, "_jwks_client", lambda _url: FakeJwks())
    monkeypatch.setenv("AI_JWT_JWKS_URL", "http://keycloak/certs")
    monkeypatch.setenv("AI_JWT_ISSUER", ISSUER)
    monkeypatch.setenv("AI_REQUIRE_IDENTITY", "true")
    get_settings.cache_clear()

    def sign(sub, roles, *, signer=key, exp_in=300, iat_in=0, iss=ISSUER):
        claims = {
            "sub": sub,
            "iat": int(time.time()) + iat_in,
            "iss": iss,
            "exp": int(time.time()) + exp_in,
            "realm_access": {"roles": roles},
        }
        return {"Authorization": "Bearer " + pyjwt.encode(claims, signer, algorithm="RS256")}

    sign.other = other
    yield sign
    get_settings.cache_clear()


async def test_jwt_valid_token_uses_sub_and_realm_roles(http, jwt_mode):
    assert (await recs(http, ALICE, jwt_mode(ALICE, ["USER", "offline_access"]))).status_code == 200
    # Token của Alice không dùng được CV của Bob
    assert (await recs(http, BOB, jwt_mode(ALICE, ["USER"]))).status_code == 403


async def test_jwt_forged_headers_are_ignored(http, jwt_mode):
    """Gọi thẳng cổng service với X-User-Id / X-User-Role tự đặt: không có token thì 401."""
    assert (await recs(http, BOB, as_user(BOB, "ADMIN"))).status_code == 401
    assert (await recs(http, BOB, {})).status_code == 401
    # Có token USER của Alice mà gắn thêm header ADMIN: vẫn tính theo token
    headers = {**jwt_mode(ALICE, ["USER"]), **as_user(BOB, "ADMIN")}
    assert (await recs(http, BOB, headers)).status_code == 403


async def test_jwt_bad_signature_expired_or_wrong_issuer_is_401(http, jwt_mode):
    forged = jwt_mode(ALICE, ["USER"], signer=jwt_mode.other)
    assert (await recs(http, ALICE, forged)).status_code == 401
    assert (await recs(http, ALICE, jwt_mode(ALICE, ["USER"], exp_in=-120))).status_code == 401
    wrong_issuer = jwt_mode(ALICE, ["USER"], iss="http://evil/realms/x")
    assert (await recs(http, ALICE, wrong_issuer)).status_code == 401


async def test_jwt_small_clock_skew_is_accepted(http, jwt_mode):
    """Đồng hồ nhảy lùi vài giây: token vừa cấp có iat ở tương lai, trước đây bị trả 401."""
    assert (await recs(http, ALICE, jwt_mode(ALICE, ["USER"], iat_in=20))).status_code == 200
    assert (await recs(http, ALICE, jwt_mode(ALICE, ["USER"], iat_in=300))).status_code == 401


async def test_jwt_hr_role_from_token(http, jwt_mode):
    # HR không dùng gợi ý việc làm cho CV (chỉ USER, ADMIN)
    assert (await recs(http, ALICE, jwt_mode(ALICE, ["HR"]))).status_code == 403
    # ADMIN được dùng CV của người khác
    assert (await recs(http, BOB, jwt_mode(ALICE, ["ADMIN", "USER"]))).status_code == 200
