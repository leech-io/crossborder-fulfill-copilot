# CrossBorder-Fulfill-Copilot

> 面向深圳跨境电商（欧美 + 拉美多站点、3C 电子 + 家居大件、4 大海外仓）的企业级 **Java 21 供应链强事务核心 + Python 3.12 LangGraph Multi-Agent + FastMCP** 履约异常诊断与智能补货指挥台。  
> 双后端统一落地 **务实版 DDD 四层架构（`interfaces / application / domain / infrastructure`）**，核心 `domain/` 零框架依赖。

---

## 一、开发进度总览

| 阶段 | 模块 | 核心技术栈 | 当前状态 |
| :--- | :--- | :--- | :---: |
| **Task 1** | 数据底座与政策语料 | MySQL 8.4（10 表 100% 中文注释 + 双账号最小权限 `cb_app`/`cb_readonly`）+ Redis 8.4 + 8 份跨境政策/SOP RAG 语料（460 行 / 37 条款段） | ✅ 已完成并真库验证 |
| **Task 2** | Java 供应链核心 (`:18095`) | JDK 21 + Spring Boot 3.4 + **MyBatis-Plus 3.5.9（Mapper + XML）** + Redisson 排序分布式锁 + Lombok + **DDD 四层（JDK 21 `record` 充血模型）** | ✅ 已完成（11/11 单测 + 10/10 真库联调） |
| **Task 3** | Python AI 编排引擎 (`:18096`) | Python 3.12 + `uv` + FastAPI SSE + **LangGraph `StateGraph`** + **真实 Redis Checkpointer** + **Hybrid RAG（BM25 + 向量 + RRF/Rerank）** + **FastMCP（8 工具读写分权）** + **`sqlglot` AST 只读护栏** + DeepSeek 主备降级与每日预算熔断 + **DDD 四层** | ✅ 已完成（31/31 单测 + 真进程重启恢复 + DeepSeek 实测连通） |
| **Task 4** | React ERP 指挥台前端 (`:5173`) | React 19 + Vite 6 + TypeScript + Tailwind CSS v4 + 零依赖 XSS 安全 Markdown 渲染（严格对齐 Figma 3 个真 Tab 原型） | ✅ 已完成并全栈联调 |
| **Task 5A** | 40 条自动化评测集（Eval） | 15 条 RAG + 15 条 SQL + 10 条安全对抗用例，真实调用检索器/AST/MySQL `cb_readonly`/DeepSeek 探针 | ✅ 已完成（`36/40` · 安全 `100.0%` · SQL `93.3%` · RAG@3 `80.0%`） |
| **Task 5B** | 本地 Docker Desktop 全栈编排 | 5 容器一键编排（MySQL 8.4 + Redis 8.4 + Java Core + AI Engine + Web Nginx SSE 反代） | ✅ 已完成并本地验证 |

---

## 二、核心业务与工程能力

1. **Tab 1 · 异常履约指挥台**：待处理异常工单队列（美西缺货拆单/改仓 `#AMZ-90421` 省 `$14.80`、UPS 超长 `128cm` + 阿拉斯加 `99701` 偏远附加费避坑 `#TTS-88312` 省 `$26.30`、美客多未映射 SKU 强拦截 `#ML-88210`、T+14 财务对账 `#FIN-2026W49`、4 仓财务毛利巡检 `#WMS-1219`）+ SSE 多智能体实时推理流 + Hybrid RAG 原文 `[文件 · 页码/条款]` 强溯源 + **Redis 持久化 HITL 人工审批（进程重启可续跑）** + Redisson 排序锁 + `Idempotency-Key` 幂等回写。
2. **Tab 2 · 库存补货与财务对账**：4 仓（`US_WEST_LA` / `US_EAST_NJ` / `MX_CDMX` / `DE_HAMBURG`）确定性海空协同补货、近 30 天负毛利 `<0%` 或退货率 `>20%` 一票否决阻断（`SOFA-PAD-202`）、超龄 `>180` 天滞销清仓/跨仓调拨止损、T+14 账实差异勾稽（`-$412.80` 中精准识别 `$384.60` 可申诉项）及多平台同步适配（Amazon SP-API 429 退避、`NextToken` 游标、异步报表三步曲、Pending 无邮编拦截与 `platform_updated_at` 乱序防覆盖）。
3. **Tab 3 · 安全护栏与可观测审计**：`sqlglot` AST 只读白名单（10 张业务表、禁 DML/DDL/堆叠注入/系统库/`SLEEP`/`LOAD_FILE`/`INTO OUTFILE`、强制 `LIMIT <= 100`）+ `cb_readonly` 只读账号双保险、0 成本实时安全拦截沙盒、主备模型 429/超时自动降级、每日美元预算熔断、单 IP Redis 限流与 `ai_agent_trace` 全链路落库。

---

## 三、总体系统架构与双服务 DDD 四层结构

```mermaid
flowchart TD
    UI["Web 履约指挥台（待处理异常工单 / AI自由查询 / SSE实时链路 / HITL审批）"]

    subgraph UPSTREAM["上游多平台仿真接入层（Platform Connector · 策略适配模式）"]
        MOCK_PLAT["高仿真平台沙盒（Amazon SP-API / 美客多 MX / TikTok Shop）"]
        CONNECTOR["多平台同步适配器（令牌桶限流 + 429退避 + NextToken续拉 + 异步报表 + ASIN/FNSKU映射）"]
    end

    subgraph GW["公网接入与网关层（复用服务器现有 Caddy 2）"]
        CADDY["Caddy 2 HTTPS 反代（flush_interval -1 支持 SSE）+ 公网 IP 限流"]
        API_PY["FastAPI AI 网关（SSE 流式推送 / Token 预算熔断 / 主备模型故障降级）"]
    end

    subgraph AI_Layer["Python Multi-Agent 与 MCP 层"]
        ROUTER["Router Agent（异常归因与意图路由）"]
        SQL_AGENT["SQL Data Agent（sqlglot AST 只读校验 · 库存与财务联查）"]
        RAG_AGENT["Logistics RAG Agent（Vector + BM25 + Rerank + 原文溯源）"]
        ACTION_AGENT["Decision & Action Agent（方案比选 + HITL 人工审批中断）"]
        MCP["FastMCP Server（Read-Only 工具 / HITL 写工具 / 邮件通知工具）"]
    end

    subgraph CORE_Layer["供应链核心底座（确定性事务、算账与财务对账）"]
        OMS["OMS 履约服务（订单状态机 / 幂等改仓 / SKU映射拦截）"]
        WMS["WMS 库存服务（多仓库存预占释放 / 库龄预警 / 结合毛利的补货算法）"]
        TMS["TMS 运费试算引擎（UPS / FedEx / USPS 分区与附加费精准计费）"]
        FIN["FIN 财务对账模块（订单 vs 平台 T+14 Settlement 流水勾稽 / 净毛利体检）"]
    end

    subgraph DATA_Layer["数据、状态与外部能力（复用现有 MySQL 8.4 + Redis 8.4）"]
        MYSQL[("MySQL 8.4（OMS/WMS/TMS/FIN 10张业务与 Trace 表 · 读写账号分离）")]
        REDIS[("Redis 8.4（分布式库存锁 / 幂等键 / 平台限流令牌桶 / HITL 审批断点）")]
        VEC[("轻量嵌入式向量 + BM25 索引（物流规则 PDF · Embedding/Rerank 走云端 API）")]
        LLM["主备大模型 API（主模型超时自动降级备用模型）"]
        MAIL["邮件通知通道（异常升级 & 补货/财务索赔提醒闭环）"]
    end

    MOCK_PLAT -->|"订单/库存/结算报表"| CONNECTOR
    CONNECTOR -->|"幂等标准化入库"| OMS
    CONNECTOR -->|"同步财务结算流水"| FIN
    CONNECTOR --> REDIS
    UI -->|"HTTPS / SSE"| CADDY
    CADDY --> API_PY
    API_PY --> ROUTER
    API_PY -.->|"主备路由与降级"| LLM
    ROUTER --> SQL_AGENT
    ROUTER --> RAG_AGENT
    ROUTER --> ACTION_AGENT
    SQL_AGENT --> MCP
    ACTION_AGENT --> MCP
    RAG_AGENT --> VEC
    ACTION_AGENT --> REDIS
    MCP -->|"只读 SQL（AST 校验 + SELECT 账号）"| MYSQL
    MCP -->|"内部 REST API"| OMS
    MCP --> WMS
    MCP --> TMS
    MCP --> FIN
    MCP -.->|"通知闭环"| MAIL
    OMS --> REDIS
    WMS --> REDIS
    OMS --> MYSQL
    WMS --> MYSQL
    TMS --> MYSQL
    FIN --> MYSQL
```

### 双服务 DDD 四层结构

仓库内 `services/java-core` 与 `services/ai-engine` 采用 100% 对称的 DDD 四层结构，详细对比与设计取舍见 [传统三层 vs DDD 四层架构对比指南](docs/architecture-three-layer-vs-ddd.md)：

```text
services/
├── java-core/src/main/java/com/crossborder/copilot/
│   ├── interfaces/      # rest/ 6 个 InternalController + GlobalExceptionHandler；dto/ 6 组 DTO
│   ├── application/     # service/ 接口 + service/impl/ 事务与锁编排实现
│   ├── domain/          # 零框架依赖！model/(JDK21 record 充血模型) + service/(纯领域服务) + repository/(端口接口)
│   └── infrastructure/  # persistence/mapper/(MyBatis-Plus 3.5.9 + XML) + repository/ + lock/ + adapter/
│
└── ai-engine/src/copilot_ai/
    ├── interfaces/      # api.py (FastAPI SSE 网关) + mcp_server.py (FastMCP 8 工具) + schemas.py
    ├── application/     # agent_orchestrator.py (LangGraph StateGraph + HITL) + copilot_app_service.py
    ├── domain/          # 零框架依赖！model.py + policies.py (sqlglot/预算/权限/RRF) + ports.py
    └── infrastructure/  # config.py + llm_router.py (DeepSeek 主备) + redis_checkpointer.py + rag/ + java_core_acl.py
```

---

## 四、本地快速启动与验证

### 0. 一键 Docker Desktop 全栈启动（推荐演示方式）

确保已创建 `services/ai-engine/.env`（填入 `PRIMARY_LLM_API_KEY`）且本机已启动 Docker Desktop：

```bash
make up-all
# 访问指挥台：http://127.0.0.1:8080
# 停止全部容器：make down-all
```

> 如需临时发公网链接给朋友体验，可执行：`cloudflared tunnel --url http://127.0.0.1:8080`。

### 1. 启动本地 MySQL 8.4 + Redis 8.4 并初始化库表（分端开发调试）

```bash
cp .env.example .env
make up-infra
make init-db
make verify-readonly
```

### 2. 启动 Java Core 供应链底座（`:18095`，需 JDK 21）

```bash
cd services/java-core
mvn clean test
mvn spring-boot:run
# 健康检查：curl http://127.0.0.1:18095/actuator/health
```

### 3. 启动 Python AI 编排引擎（`:18096`，需 Python 3.12 + `uv`）

```bash
cd services/ai-engine
cp .env.example .env
# 在 services/ai-engine/.env 中填入 PRIMARY_LLM_API_KEY（如 DeepSeek Key，已被 .gitignore 忽略）
uv sync
uv run pytest -q
uv run uvicorn copilot_ai.interfaces.api:app --host 127.0.0.1 --port 18096
# 健康检查：curl http://127.0.0.1:18096/health
```

### 4. 启动 React Web 指挥台前端（`:5173`，需 Node.js 20+）

```bash
cd web
npm install
npm run dev
# 访问：http://127.0.0.1:5173
```

### 5. 运行 40 条自动化评测集（可选）

```bash
uv run --project services/ai-engine python eval/run_eval.py
# 输出：eval/latest_report.json（供前端 Tab 3 自动展示）与 docs/eval-report.md
```

---

## 五、正式项目文档与语料索引

- [系统设计文档（Spec）](docs/superpowers/specs/2026-12-19-crossborder-fulfill-copilot-design.md)
- [分阶段实施计划（Implementation Plan）](docs/superpowers/plans/2026-12-19-crossborder-fulfill-copilot-implementation.md)
- [传统三层 vs DDD 四层架构对比指南](docs/architecture-three-layer-vs-ddd.md)
- [40 条自动化评测报告（Eval Report）](docs/eval-report.md)
- [本地演示与验证指南](docs/demo-and-verification-guide.md)
- [RAG 跨境政策与内部 SOP 知识库（8 份）](knowledge/policies/)

> **安全红线**：严禁将包含真实 API Key、数据库或 SMTP 密码的 `.env` 提交到 Git 仓库（已被 `.gitignore` 全局忽略）。AI 查数始终经 `sqlglot` AST 白名单校验并通过最小权限 `cb_readonly` 账号执行，任何写库操作均需经 LangGraph `interrupt()` 人工审批并携带 `Idempotency-Key` 回调 Java 底座事务落库。
