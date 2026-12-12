from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)


def test_health_ok():
    response = client.get("/health")

    assert response.status_code == 200
    assert response.json()["status"] == "ok"
    assert response.json()["service"] == "ai-matching"


def test_correlation_id_is_echoed():
    response = client.get("/health", headers={"X-Correlation-ID": "abc-123"})

    assert response.headers["X-Correlation-ID"] == "abc-123"


def test_correlation_id_is_generated_when_missing():
    response = client.get("/health")

    assert len(response.headers["X-Correlation-ID"]) == 32


def test_tests_never_use_real_openai_key():
    """Máy dev có thể có key thật trong ai-matching/.env: test không được dùng nó."""
    from app.core.config import Settings

    assert not Settings().openai_api_key


def test_docs_can_be_disabled(monkeypatch):
    from fastapi.testclient import TestClient

    from app.core.config import get_settings
    from app.main import create_app

    monkeypatch.setenv("AI_DOCS_ENABLED", "false")
    get_settings.cache_clear()
    try:
        client = TestClient(create_app())
        assert client.get("/docs").status_code == 404
        assert client.get("/openapi.json").status_code == 404
    finally:
        get_settings.cache_clear()
