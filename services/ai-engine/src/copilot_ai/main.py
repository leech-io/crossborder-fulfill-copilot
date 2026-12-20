"""CrossBorder-Fulfill-Copilot Python AI 编排引擎本地启动入口。

等价于 Java Core 中的 CopilotCoreApplication.java：
- 在 PyCharm / IDEA（含 Python 插件）中，将解释器指向 `services/ai-engine/.venv/bin/python`，
  即可直接点击本文件左侧绿色运行/调试按钮一键启动并打断点。
- 也可在终端运行：`uv run python src/copilot_ai/main.py`
"""

from __future__ import annotations

import uvicorn

from copilot_ai.infrastructure.config import Settings


def main() -> None:
    settings = Settings()
    uvicorn.run(
        "copilot_ai.interfaces.api:app",
        host=settings.ai_engine_host if settings.ai_engine_host != "0.0.0.0" else "127.0.0.1",
        port=settings.ai_engine_port,
        reload=True,
    )


if __name__ == "__main__":
    main()
