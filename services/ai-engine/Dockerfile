FROM python:3.12-slim AS builder

ENV UV_COMPILE_BYTECODE=1 \
    UV_LINK_MODE=copy \
    UV_HTTP_TIMEOUT=180

COPY --from=ghcr.io/astral-sh/uv:0.6 /uv /bin/uv

WORKDIR /app
COPY pyproject.toml uv.lock ./
RUN uv sync --frozen --no-install-project --no-dev

COPY src ./src
RUN uv sync --frozen --no-dev

FROM python:3.12-slim

ENV PATH="/app/.venv/bin:$PATH" \
    PYTHONUNBUFFERED=1 \
    AI_ENGINE_HOST=0.0.0.0 \
    AI_ENGINE_PORT=18096

WORKDIR /app
COPY --from=builder /app/.venv /app/.venv
COPY --from=builder /app/src /app/src

EXPOSE 18096
CMD ["uvicorn", "copilot_ai.interfaces.api:app", "--host", "0.0.0.0", "--port", "18096", "--workers", "1"]
