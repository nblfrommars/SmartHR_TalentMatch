import logging
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager

from fastapi import FastAPI

from app import __version__
from app.api import cv, health, internal, recommendations
from app.core.config import get_settings
from app.core.container import Container, build_container
from app.core.logging import setup_logging
from app.core.middleware import CorrelationIdMiddleware

logger = logging.getLogger(__name__)


async def refresh_skill_names(container: Container) -> None:
    """Trước khi nhận event mới. Lỗi thì vẫn chạy: chỉ các point cũ còn giữ tên cũ."""
    try:
        changed = await container.indexer.refresh_skill_names()
        if changed and container.rec_cache is not None:
            await container.rec_cache.invalidate_all()
        logger.info("Tên kỹ năng trong index: cập nhật %d point", changed)
    except Exception as exc:
        logger.warning("Không cập nhật được tên kỹ năng trong index: %s", exc)


@asynccontextmanager
async def lifespan(app: FastAPI) -> AsyncIterator[None]:
    container = await build_container(get_settings())
    app.state.container = container
    await refresh_skill_names(container)
    if container.consumer is not None:
        container.consumer.start()  # chạy nền; Kafka chưa sẵn sàng thì tự kết nối lại
    try:
        yield
    finally:
        await container.close()


def create_app() -> FastAPI:
    settings = get_settings()
    setup_logging(settings.log_level)

    docs = settings.docs_enabled
    app = FastAPI(
        title="SmartHR AI Matching",
        version=__version__,
        lifespan=lifespan,
        docs_url="/docs" if docs else None,
        redoc_url="/redoc" if docs else None,
        openapi_url="/openapi.json" if docs else None,
    )
    app.add_middleware(CorrelationIdMiddleware)
    app.include_router(health.router)
    app.include_router(recommendations.router)
    app.include_router(cv.router)
    if settings.internal_api_enabled:
        app.include_router(internal.router)

    logger.info("Khởi động %s (env=%s)", settings.app_name, settings.environment)
    return app


app = create_app()
