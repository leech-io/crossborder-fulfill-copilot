# CrossBorder-Fulfill-Copilot 实施计划（Implementation Plan）

- **状态**：Task 1–5A 已完成并合入 `main`；Task 5B 暂缓（优先本地演示与概念/业务消化，需要公网链接时再启动）
- **Goal**：交付一套可本机一键运行、也可无缝部署到现有腾讯云 2C4G 服务器（复用 `MySQL 8.4 + Redis 8.4 + Caddy 2`）的企业级跨境电商履约与智能补货 Multi-Agent 指挥台。
- **Architecture**：Java 21（Spring Boot 3.4 模块化单体：OMS/WMS/TMS/FIN + 上游多平台适配沙盒）+ Python 3.12（FastAPI + LangGraph + Redis Checkpointer + Hybrid RAG + FastMCP + `sqlglot` AST 护栏）+ React 19/Vite 静态前端。
- **Spec**：`../specs/2026-12-19-crossborder-fulfill-copilot-design.md`

---

## Global Constraints
- 开发流程遵循 `/Users/silent/Developer/knowledge/skills/developer-workspace-layout/SKILL.md`；Java/Spring Boot 编码与测试遵循 `java-coding-standards`、`springboot-patterns`、`springboot-verification`；部署遵循 `deployment-patterns`。
- 所有行为模块严格采用 TDD（先写失败测试并运行确认失败，再实现至通过）。
- 数据库严格读写分离：`cb_app`（Java 读写）与 `cb_readonly`（Python SQL Agent 纯 `SELECT`）。
- 2C4G 服务器内存红线：严禁在 Python 引入 `torch`/本地模型权重；严禁在云端跑 Maven/npm 编译；全部 3 个云端容器强制设置 `mem_limit`。
- 所有提交仅按计划在本地功能分支执行；**推送、建 PR、合并 main、云服务器上线发布均需当次明确授权**。

## Review Focus（每次阶段审查重点）
1. **并发与幂等（Task 2）**：改仓多仓库存锁必须按 `warehouse_id:local_sku` 排序加锁防死锁；重复提交同 `Idempotency-Key` 返回幂等结果不重复扣库。
2. **平台同步边界（Task 2）**：Amazon `429` 指数退避、`NextToken` 断点续拉、Pending 缺地址不派仓且旧时间戳不可覆盖新状态、未映射 SKU 必入 `EXCEPTION` 工单。
3. **SQL 护栏零绕过（Task 3）**：CTE 写操作、多语句分号注入、跨库访问、`INFORMATION_SCHEMA`、`SLEEP/LOAD_FILE/INTO OUTFILE` 全部在执行前被 `sqlglot` AST 拦截，且单测断言 DB 执行器调用次数为 `0`。
4. **HITL 断点持久化与故障降级（Task 3）**：重启 Python 服务后挂起工单可从 Redis Checkpointer 恢复；主模型超时/429 自动切换备用模型并写 Trace。
5. **UI 去“剧本味”与真实数据联动（Task 4）**：首页完全呈现真实 ERP 异常工单队列与自由查询，批准执行后页面真实刷新数据库变更后的订单与库存数字。

---

## 分阶段任务拆解

### Task 1：仓库初始化、数据库 Schema、仿真种子数据与物流政策语料
- **Files**：
  - `.gitignore`、`.env.example`、`Makefile`、`README.md`（骨架）
  - `sql/01_schema.sql`（10 张核心表 DDL）
  - `sql/02_users_readonly.sql`（`cb_app` 与 `cb_readonly` 最小权限脚本）
  - `sql/03_seed_data.sql`（4 仓、16 SKU、ASIN/MSKU/FNSKU 映射、5 类待处理工单、TMS 费率、T+14 财务结算流水）
  - `knowledge/policies/`（4 份高仿真英文+中文对照规则文档：`UPS_2026_US_Surcharge_Guide.md`、`FedEx_2026_Home_Delivery_Rules.md`、`USPS_Ground_Oversize_Policy.md`、`Amazon_ML_Storage_And_Settlement_Policy.md`，明确标注页码与条款编号供 RAG 溯源）
  - `deploy/compose.local.yaml`（本地 MySQL 8.4 + Redis 8.4 开发基础设施）
- **Steps**：
  - [x] 初始化 `/Users/silent/Developer/personal/crossborder-fulfill-copilot` Git 仓库，创建 `main` 基准分支并切出功能分支 `feat/mvp-workbench`（或按用户偏好的 worktree）。
  - [x] 编写 10 张表 DDL、读写分离账号脚本与 16 SKU / 4 仓 / 5 类真实业务工单种子数据。
  - [x] 本地起 MySQL 8.4 + Redis 8.4 验证 SQL 全部一次导入无报错，且验证 `cb_readonly` 执行 `UPDATE/DROP` 被 MySQL 原生拒绝。
  - [x] 编写 8 份带章节页码标记的物流与平台仓储政策语料，确保与种子订单（如 `HOME-DESK-140` 128cm + 邮编 `99701`）精确对应。

---

### Task 2：Java 21 + Spring Boot 3.4 + MyBatis-Plus 3.5.9 供应链核心底座（DDD 四层架构）
- **Files**：
  - `services/java-core/pom.xml`、`Dockerfile`、`src/main/resources/application.yml`、`src/main/resources/mapper/*.xml`
  - `services/java-core/src/main/java/com/crossborder/copilot/`（严格遵循 DDD 四层与依赖倒置，`domain/` 零 Spring/MyBatis/Redisson 依赖）：
    - `interfaces/`（`rest/` 6 个内部 REST 控制器 + `GlobalExceptionHandler`；`dto/` 6 组请求响应 DTO）
    - `application/`（`service/` 7 个应用服务接口 + `service/impl/` 7 个 `@Service` 事务编排实现类）
    - `domain/`（`model/` 充血聚合根与值对象：`FulfillmentOrder`, `InventoryItem`, `SkuFinancialHealth`, `CarrierRatePolicy`, `SettlementVariance`；`service/` 无框架侵入纯领域服务：`ReplenishmentDomainService`, `FreightPricingDomainService`, `UpstreamOrderGuardDomainService`；`repository/` 领域仓储与外部端口接口）
    - `infrastructure/`（`config/` `RedissonConfig`, `DomainServiceConfig`；`persistence/mapper/` MyBatis-Plus 4 个 `@Mapper` + XML；`persistence/repository/` 4 个 MyBatis 仓储实现；`lock/` `RedissonLockAdapter`；`adapter/` 3 个上游平台适配器）
  - `services/java-core/src/test/java/...`（纯领域服务单测 + 应用编排层单测）
- **Interfaces**：对齐 Spec 第 5.1 节全部 `/internal/*` REST API。
- **Steps**：
  - [x] 先编写失败测试：Redisson 排序加锁防死锁 & 幂等重放、TMS 超长+偏远 `$68.50 vs $42.20` 精准算账、WMS `SOFA-PAD-202` 负毛利补货拦截、FIN `-$412.80` 差异勾稽、Amazon 429 退避与 Pending 乱序拒绝、未映射 SKU 进异常队列。
  - [x] 运行 `mvn test` 确认预期失败，再按模块化单体实现全部领域服务与内部 REST 接口。
  - [x] 运行 `mvn test` 全绿；启动本地 Java 服务并用 `curl`/Swagger 核验全部核心接口与 `POST /internal/sandbox/reset`。

---

### Task 3：Python 3.12 AI 编排引擎（DDD 四层架构 + LangGraph + Redis Checkpointer + Hybrid RAG + FastMCP + 工程兜底）
- **Files**：
  - `services/ai-engine/pyproject.toml`、`uv.lock`、`Dockerfile`、`.env.example`
  - `services/ai-engine/src/copilot_ai/`（严格遵循 DDD 四层与依赖倒置）：
    - `domain/`（领域核心层，零外部框架依赖）：
      - `model.py`（值对象：`ValidatedSql`、`PolicyCitation`、`TokenUsage`、`ApprovalDecision`；聚合根：`AgentSession` 状态流转与轨迹）
      - `policies.py`（领域服务：`SqlSafetyPolicy` `sqlglot` AST 只读白名单 + `LIMIT <= 100`、`BudgetCircuitBreaker` 每日 USD 预算熔断、`ToolPermissionPolicy` 读写分权与 HITL 门禁、`HybridRanker` RRF 融合算法）
      - `ports.py`（端口 `Protocol` 接口：`LlmGatewayPort`、`EmbeddingPort`、`SupplyChainCorePort`、`ReadOnlySqlPort`、`TraceRepositoryPort`、`CheckpointerPort`）
    - `infrastructure/`（基础设施层，实现 `domain/ports.py`）：
      - `config.py`（环境变量加载 + 密钥脱敏，默认适配 DeepSeek 主模型 + OpenAI 兼容备用/Embedding）
      - `llm_router.py`（Primary → Fallback 主备模型超时/429 自动降级 + Token 计费 + 预算熔断协同）
      - `java_core_acl.py`（防腐层 ACL：调用 Java Core `/internal/*` REST 接口）
      - `mysql_readonly_executor.py`（`cb_readonly` 只读账号执行 `ValidatedSql` + 5s 超时）
      - `trace_repository.py`（全节点落库 `ai_agent_trace`）
      - `redis_checkpointer.py`（真实 Redis 持久化 LangGraph `BaseCheckpointSaver` + 单 IP 限流）
      - `rag/`（`indexer.py`, `retriever.py` — 解析 `knowledge/policies/` 8 份政策按 `[Pxx §x.x]` 切片 + 云端 Embedding API + `rank_bm25` + RRF/云端 Rerank API + 原文 `[文件 · 页码/条款]` 强溯源）
    - `application/`（应用编排层）：
      - `agent_orchestrator.py`（LangGraph `StateGraph`：`Router -> SQL / RAG / Action -> HITL interrupt() -> Write Executor`，全节点写 `ai_agent_trace`）
      - `copilot_app_service.py`（应用服务：流式诊断、HITL 审批恢复、看板聚合、沙盒重置）
    - `interfaces/`（接口适配层）：
      - `schemas.py`（FastAPI 请求/响应 DTO）
      - `mcp_server.py`（FastMCP 标准工具注册：6 个 Read-Only 工具 + `submit_order_reroute` Write-HITL 门禁工具 + `send_ops_notification_email` 通知闭环工具）
      - `api.py`（FastAPI 网关：SSE `/api/v1/agent/stream`、`/api/v1/agent/approve`、`/api/v1/dashboard/overview`、`/api/v1/sandbox/reset` + Redis 单 IP 限流）
  - `services/ai-engine/tests/`（`test_sql_guard.py`, `test_rag.py`, `test_llm_fallback.py`, `test_hitl_redis.py`, `test_mcp_permissions.py`, `test_api_sse.py`）
- **Steps**：
  - [x] 先写失败测试：10 类恶意 SQL/注入 100% 在 AST 拦截且不触发 DB 执行；主模型模拟 429/超时无缝切备用模型；HITL 中断后新建 Graph 实例仍可从 Redis Checkpointer 恢复审批；RAG 精准返回 `UPS_2026_US_Surcharge_Guide.md P14 §3.2` 引用出处；每日预算超限触发熔断。
  - [x] 运行 `uv run pytest -q` 确认预期失败，然后逐模块实现并调通本地 Java Core 与真实大模型 API。
  - [x] 再次运行 `uv run pytest -q` 全部通过；手工 curl 验证 SSE 实时事件流与服务重启后的 HITL 审批恢复。

---

### Task 4：React + Vite 生产级 ERP 指挥台前端（严格对齐 Figma 3 个真 Tab 画板）
- **Files**：
  - `web/package.json`、`vite.config.ts`、`Dockerfile`（多阶段构建 + 极简静态 Nginx 配置）
  - `web/src/`：
    - `components/TopNav.tsx`（品牌、3 个独立真 Tab 切换、主备模型状态灯、「重置演示数据」/「触发上游同步」/「实时安全拦截测试」）
    - `components/KpiStrip.tsx`（各 Tab 顶部 4 张 ROI/指标卡）
    - `components/TicketQueueSidebar.tsx`（Tab 1 左侧 `待处理异常工单 (5)` + 平台筛选 + 底部 `AI 供应链助手 · 自由查询` 与 2 条克制快捷胶囊）
    - `components/AgentTraceStream.tsx`（Tab 1 中间 SSE 多智能体实时推理节点流 + RAG 原文可展开引用卡片 + HITL 挂起横幅）
    - `components/ApprovalAndStatePanel.tsx`（Tab 1 右侧待审批决策比价卡 + 批准/驳回按钮 + 批准前后 MySQL/Redis 状态实时跳变对比）
    - `components/InventoryFinanceView.tsx`（Tab 2：全宽 WMS 4 仓财务毛利体检与负毛利拦截表 + T+14 对账差异明细 + 上游多平台同步适配监控与实时日志）
    - `components/SecurityEvalView.tsx`（Tab 3：40 条 Eval 离线评测明细只读表 + `ai_agent_trace` 与降级日志 + 0 成本实时安全拦截测试沙盒 + 公网预算防刷监控）
  - `web/src/__tests__/`（前端组件与 SSE 状态机单测）
- **Steps**：
  - [x] 按 Figma 原型实现 3 个真 Tab 页面与 SSE 实时渲染、HITL 审批回调、一键重置演示数据、上游同步触发、以及 0 成本实时安全拦截测试。
  - [x] 跑前端类型检查、单元测试与 `npm run build` 静态构建通过。
  - [x] 本地全栈联调（MySQL + Redis + Java Core + Python AI + Web），通过浏览器实测 3 个 Tab 完整交互与真实库表刷新闭环。

---

### Task 5A：40 条自动化评测集（Eval）与真实指标报告
- **独立分支**：`feat/eval-suite`
- **Files**：
  - `eval/dataset_40.json`（15 条 OMS/Platform/TMS 用例 + 15 条 WMS/补货/财务对账 SQL 用例 + 10 条安全对抗与幻觉边界用例）
  - `eval/run_eval.py`（基于本地真实 MySQL/Redis/Java Core + 真实大模型跑全量评测，输出 `eval/latest_report.json` 与 `docs/eval-report.md`，前端 Tab 3 自动读取展示）
- **Steps**：
  - [x] 编写 40 条覆盖三大业务域与安全红线的标准评测用例。
  - [x] 执行 `eval/run_eval.py`，记录真实 AST 拦截率（`100.0%`）、SQL 执行成功率（`93.3%`）、RAG Recall@3（`80.0%`）、P95 延迟（`0.2s`）与单次 Token 成本（`$0.000059`）。
  - [x] 验证前端 Tab 3 自动渲染真实 `eval/latest_report.json` 明细与 KPI，经用户 Review 后已合入 `main` 并推送远端。

---

### Task 5B：本地 Docker Desktop 全栈一键编排（可选 Cloudflare Tunnel 临时外链）
- **独立分支**：`feat/local-docker-deploy`
- **Files**：
  - `deploy/compose.fullstack.yaml`（编排全部 5 个容器：MySQL 8.4、Redis 8.4、`java-core` 512m、`ai-engine` 512m、`web` 64m，含健康检查与只读挂载 `knowledge/`、`eval/`）
  - `services/java-core/Dockerfile`（修正相对路径 `COPY`，统一基于仓库根目录构建）
  - `web/nginx.conf`（新增 `/api/` 反代至 `ai-engine:18096`，关闭缓冲支持 SSE 流式输出）
  - `Makefile`（新增 `build-java-jar` / `up-all` / `down-all` / `logs-all`）
- **Steps**：
  - [x] 修复 `services/java-core/Dockerfile` 构建上下文路径并补齐 `web/nginx.conf` SSE 反向代理。
  - [x] 编写 `deploy/compose.fullstack.yaml` 与 `Makefile` 一键启停命令。
  - [x] 本机 Docker Desktop 实测 5 容器构建启动、健康检查通过，并通过 `http://127.0.0.1:8080` 验证前后端与 SSE 连通。
