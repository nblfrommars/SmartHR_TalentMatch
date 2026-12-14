"""Xác định người gọi và phân quyền.

Có AI_JWT_JWKS_URL + AI_JWT_ISSUER (compose bật sẵn): service tự verify access token Keycloak
trong header Authorization, lấy userId từ `sub` và vai trò từ `realm_access.roles`.
Header X-User-* bị bỏ qua.

Không cấu hình JWKS (dev/test): dựa vào header do api-gateway gắn sau khi xác thực JWT.

Gateway luôn xóa X-User-Id / X-User-Role do client tự gửi rồi gắn lại từ token:
- X-User-Id: `sub` của token, cũng chính là userId của CV bên user-cv (cvId = userId).
- X-User-Role: ADMIN / HR / USER (chuỗi rỗng nếu token không có vai trò nào trong ba vai trò này).

Không có X-User-Id nghĩa là lời gọi không đi qua gateway: service nội bộ trong mạng Docker
(application-service, user-cv) hoặc dev/test. Cho qua, trừ khi bật AI_REQUIRE_IDENTITY=true.
KHÔNG được mở cổng ai-matching ra Internet: mọi request từ ngoài phải đi qua gateway.
"""

from dataclasses import dataclass
from datetime import UTC, datetime
from enum import StrEnum
from functools import lru_cache
from typing import Annotated

import jwt
from fastapi import Depends, HTTPException, Request

from app.core.config import get_settings
from app.core.container import Container
from app.vectorstore import Kind

USER_ID_HEADER = "X-User-Id"
ROLE_HEADER = "X-User-Role"
MISSING_TOKEN = "Thiếu access token (Authorization: Bearer)"


class Role(StrEnum):
    ADMIN = "ADMIN"
    HR = "HR"
    USER = "USER"


@dataclass(frozen=True)
class Identity:
    user_id: str | None
    role: str | None

    @property
    def internal(self) -> bool:
        """Lời gọi nội bộ, không qua gateway (không có người dùng đăng nhập)."""
        return not self.user_id

    def require_roles(self, *roles: Role) -> None:
        if self.internal:
            return
        if self.role not in {r.value for r in roles}:
            allowed = ", ".join(r.value for r in roles)
            raise HTTPException(status_code=403, detail=f"Chỉ {allowed} được dùng chức năng này")


# Đồng hồ các máy lệch nhau (hoặc đồng hồ WSL nhảy lùi): token vừa cấp có `iat` ở tương lai không
# bị coi là sai. Bằng mức mặc định của Spring Security bên gateway và user-cv
CLOCK_SKEW_SECONDS = 60


@lru_cache
def _jwks_client(url: str) -> jwt.PyJWKClient:
    # Cache khóa công khai 5 phút; khóa mới (Keycloak xoay khóa) được tải lại khi gặp kid lạ
    return jwt.PyJWKClient(url, cache_keys=True, lifespan=300, timeout=5)


def role_from_claims(claims: dict) -> str | None:
    """Vai trò cao nhất trong realm_access.roles, cùng thứ tự ưu tiên với api-gateway."""
    roles = (claims.get("realm_access") or {}).get("roles") or []
    for role in (Role.ADMIN, Role.HR, Role.USER):
        if role.value in roles:
            return role.value
    return None


def identity_from_token(token: str, jwks_url: str, issuer: str) -> Identity:
    try:
        key = _jwks_client(jwks_url).get_signing_key_from_jwt(token)
        claims = jwt.decode(
            token,
            key.key,
            algorithms=["RS256", "RS384", "RS512", "ES256", "PS256"],
            issuer=issuer,
            leeway=CLOCK_SKEW_SECONDS,
            options={"require": ["exp", "iss", "sub"], "verify_aud": False},
        )
    except jwt.PyJWKClientConnectionError as exc:
        raise HTTPException(status_code=503, detail="Không lấy được khóa xác thực") from exc
    except jwt.PyJWTError as exc:
        raise HTTPException(
            status_code=401, detail="Access token không hợp lệ hoặc đã hết hạn"
        ) from exc
    return Identity(user_id=str(claims["sub"]), role=role_from_claims(claims))


def get_identity(request: Request) -> Identity:
    settings = get_settings()
    if settings.jwt_jwks_url and settings.jwt_issuer:
        header = request.headers.get("Authorization") or ""
        scheme, _, token = header.partition(" ")
        if scheme.lower() == "bearer" and token.strip():
            return identity_from_token(token.strip(), settings.jwt_jwks_url, settings.jwt_issuer)
        if settings.require_identity:
            raise HTTPException(status_code=401, detail=MISSING_TOKEN)
        # Không token và không bắt buộc: chỉ coi là lời gọi nội bộ khi cũng không có header gateway
        if USER_ID_HEADER in request.headers or ROLE_HEADER in request.headers:
            raise HTTPException(status_code=401, detail=MISSING_TOKEN)
        return Identity(user_id=None, role=None)

    raw_user_id = request.headers.get(USER_ID_HEADER)
    user_id = (raw_user_id or "").strip() or None
    role = (request.headers.get(ROLE_HEADER) or "").strip().upper() or None
    # Gateway LUÔN gắn X-User-Role (có thể rỗng) và X-User-Id (rỗng, hoặc mất hẳn khi token không
    # có `sub`). Service nội bộ thì không gắn. Có dấu hiệu đi qua gateway mà không xác định được
    # người dùng thì từ chối, không được coi là lời gọi nội bộ
    via_gateway = raw_user_id is not None or ROLE_HEADER in request.headers
    if via_gateway and user_id is None:
        raise HTTPException(status_code=401, detail="Token không có định danh người dùng")
    if user_id is None and get_settings().require_identity:
        raise HTTPException(status_code=401, detail="Thiếu thông tin người dùng (X-User-Id)")
    return Identity(user_id=user_id, role=role)


IdentityDep = Annotated[Identity, Depends(get_identity)]


async def ensure_job_access(identity: Identity, container: Container, job_id: str) -> None:
    """HR chỉ được tìm / chấm ứng viên cho job do chính mình đăng.

    ADMIN và lời gọi nội bộ thì được tất cả. Job chưa index thì cho qua để endpoint trả 404 như cũ.
    Job index từ event cũ (chưa có `created_by`) thì không xác định được chủ tin: từ chối, tới khi
    job được cập nhật (job.updated gửi lại createdBy).
    """
    if identity.internal or identity.role != Role.HR:
        return
    payload = await container.store.get_payload(Kind.JOB, job_id)
    if payload is None:
        return
    if payload.get("created_by") != identity.user_id:
        raise HTTPException(
            status_code=403, detail="Bạn chỉ dùng được chức năng này cho tin do mình đăng"
        )


async def ensure_cv_access(identity: Identity, container: Container, cv_id: str) -> None:
    """USER chỉ được dùng CV của chính mình; ADMIN và lời gọi nội bộ thì được tất cả.

    CV của người khác luôn trả 403 (kể cả khi không tồn tại) để không lộ CV nào có thật.
    """
    if identity.internal or identity.role == Role.ADMIN:
        return
    payload = await container.store.get_payload(Kind.CV, cv_id)
    owner = payload.get("user_id") if payload is not None else cv_id
    if owner != identity.user_id:
        raise HTTPException(status_code=403, detail="Bạn không có quyền dùng CV này")


async def ensure_cv_searchable(container: Container, cv_id: str) -> None:
    """HR chỉ chấm điểm được CV mà ứng viên cho phép nhà tuyển dụng tìm thấy.

    CV ẩn hay không tồn tại đều trả 404, để không lộ CV nào có thật.
    """
    payload = await container.store.get_payload(Kind.CV, cv_id)
    if payload is None or payload.get("searchable") is not True:
        raise HTTPException(status_code=404, detail="Không tìm thấy CV")


async def ensure_job_public(container: Container, job_id: str) -> None:
    """Ứng viên chỉ chấm điểm được job đang mở và chưa hết hạn (như job-service công khai).

    Job chưa index thì cho qua để endpoint trả 404 như cũ.
    """
    payload = await container.store.get_payload(Kind.JOB, job_id)
    if payload is None:
        return
    deadline = payload.get("deadline_ts")
    expired = deadline is not None and datetime.fromisoformat(deadline) <= datetime.now(UTC)
    if payload.get("status") != "OPEN" or expired:
        raise HTTPException(status_code=404, detail="Tin tuyển dụng không còn nhận hồ sơ")
