# CrossBorder-Fulfill-Copilot 设计文档（Spec）

- **状态**：Task 1–5A 已开发完成并合入 `main`（本地全栈可运行 + 40 条真实 Eval 已落盘）；Task 5B（腾讯云 2C4G 部署）暂缓，优先本地演示与原理消化
- **项目路径**：`/Users/silent/Developer/personal/crossborder-fulfill-copilot`
- **产品需求与原型基准**：
  - Notion v1.3：`https://app.notion.com/p/439a36e1ae8a812bbe22e8f5e57e4854?pvs=204`
  - Figma 交互原型（3 个真实 Tab 完整屏）：`https://www.figma.com/design/TM0HaG5fVNOGO45WkNBswS`
  - FigJam 架构与时序白板：`https://www.figma.com/board/OgDtetIVzvVR8oKN1DOoh5`
- **目标定位**：面向深圳跨境电商（欧美 + 拉美多站点、3C 电子 + 家居大件、多海外仓）的企业级 **Java 供应链底座 + Python LangGraph Multi-Agent + FastMCP** 双栈作品，既可本机一键运行，又可直接复用现有腾讯云 2C4G 底座公网演示。

---

## 一、目标、业务边界与产品形态

### 1.1 核心痛点闭环
1. **上游多平台数据同步适配**：统一屏蔽 `Amazon SP-API / Mercado Libre MX（美客多）/ TikTok Shop` 在字段、状态、限流（429）、异步报表、Pending 缺地址以及 `ASIN / MSKU / FNSKU ↔ Local SKU` 映射上的差异；映射缺失自动拦截入 OMS 异常队列。
2. **OMS/TMS 履约异常诊断与 HITL 审批改单**：自动排查多仓缺货（拆单 vs 整单改仓）与大件/偏远邮编隐形附加费（UPS/FedEx/USPS），通过 Hybrid RAG 输出承运商 PDF 原文条款出处，经人工一键审批（Human-in-the-Loop）后由 Java 端加分布式锁并幂等写回订单与库存。
3. **WMS 智能补货 + 财务净毛利体检 + 超龄滞销止损**：基于自然语言 Text-to-SQL（AST 只读校验）与确定性供应链算法，联动近 30 天平台财务结算流水，对盈利健康 SKU 输出海空组合补货建议、对高退货/负毛利 SKU 触发**负毛利补货拦截**、对库龄 >180 天 SKU 输出清仓/调拨/销毁损益对比。
4. **FIN 平台财务 T+14 结算对账**：勾稽订单单据与平台 Settlement 结算流水（商品实收、佣金、FBA 配送费、广告、退款、仓储费、多币种汇率差），定位尺寸误测多扣费与退佣异常并生成平台索赔清单。
5. **生产级安全与工程兜底**：AST 只读 SQL 白名单 + 数据库最小权限只读账号 + MCP 读写权限隔离 + HITL 强制审批 + 主备大模型故障自动降级 + IP 限流与日预算熔断 + 40 条自动化 Eval 评测集。

### 1.2 产品界面原则（去“剧本味” + 3 个真实独立 Tab 零空壳）
- **Tab 1 · 异常履约指挥台（Screen 1）**：还原真实跨境 ERP 风格——左侧为 `待处理异常工单 (5)`（带平台筛选：`#AMZ-90421`、`#TTS-88312`、`#ML-88210`、`#FIN-2026W49`、`#WMS-1219`）+ 底部 `AI 供应链助手 · 自由查询`（配 2 条克制快捷查询胶囊）；中间为 SSE 实时多智能体推理直播（含 RAG 原文引用卡与 HITL 挂起横幅）；右侧为待审批决策卡 + MySQL/Redis 业务状态前后联动表。
- **Tab 2 · 库存补货与财务对账（Screen 2）**：顶部支持「触发上游同步（模拟 429）」实时演示；上半部为全宽 WMS 4 仓补货财务体检与滞销清单（含 `SOFA-PAD-202` 负毛利拦截与一键采购邮件 MCP）；下半部左右分栏展示 `T+14 财务结算对账差异明细` 与 `上游多平台同步适配监控（Amazon SP-API / 美客多 MX / TikTok + 实时同步日志）`。
- **Tab 3 · 安全护栏与 Eval 评测（Screen 3）**：展示 40 条离线实测 Eval 报告明细（公网只读防刷，可展开查 SQL/RAG 引用）+ `ai_agent_trace` 全链路可观测与主备模型降级日志 + 右侧**「实时安全拦截测试（0 成本 · 4ms）」**沙盒（替代高风险的公网批量重跑按钮，防止刷爆 API 账单）。
- **公网无门槛体验**：免登录即开即用；右上角提供低调的「重置演示数据」按钮，1 秒将全部演示工单、库存、财务与审批状态还原为种子快照。

---

## 二、方案取舍与技术选型

| 维度 | 选定方案 | 放弃的备选与理由 |
| :--- | :--- | :--- |
| **后端架构** | **Java（Spring Boot 3.4 + Java 21）** 扛 OMS/WMS/TMS/FIN 与上游适配 + **Python 3.12（FastAPI + LangGraph + FastMCP）** 扛 Multi-Agent/RAG/MCP | 不做全 Python（无法凸显后端强事务、分布式锁与幂等壁垒）；不做 Rust（与深圳跨境面试生态和工期目标不匹配） |
| **Java 形态** | **模块化单体（单个 Spring Boot 服务，按 `oms/wms/tms/fin/connector` 分包）** | 不拆多微服务（2C4G 服务器多 JVM 浪费内存；单容器限 `-Xmx256m` 实占仅 `220~300MiB`） |
| **数据库与缓存** | 复用服务器现成 **MySQL 8.4（`cost-cloud-mysql-1`）** 独立建库 `crossborder_copilot` + **Redis 8.4（`cost-cache-redis-1`）** 独立前缀 `cb:*` | 不新起第 3 个 MySQL 或 PostgreSQL 容器，直接省 `400MiB+` 内存；本地开发通过 `deploy/compose.local.yaml` 独立拉起 MySQL 8.4 + Redis 8.4 |
| **RAG 向量检索与重排** | **云端 Embedding API + 本地轻量持久化向量索引（JSON/NumPy）+ `rank_bm25` + RRF / 云端 Rerank API** | 严禁装 `torch` / `sentence-transformers`，也不另起 Qdrant/ES 容器（省 `1.5GiB+` 内存，适配 2C4G 机器；几十页物流 PDF 切片毫秒级检索） |
| **Checkpointer 持久化** | **Redis 持久化 LangGraph Checkpointer**（基于 Redis JSON/Hash 存储线程 checkpoint，TTL 7 天） | 不用纯内存 `MemorySaver`（重启容器审批断点丢失，面试必扣分） |
| **前端与公网网关** | **React 19 + TypeScript + Vite + Tailwind CSS** 静态打包，经静态 Nginx 容器托管，接入服务器现成 **Caddy 2（`xiachen-public-gateway-1`）** 并配置 `flush_interval -1` 支持 SSE | 不在服务器上常驻 Next.js Node SSR 进程（静态包实占仅 `5~15MiB`，且无冷启动） |
| **模型与成本控制** | **OpenAI 兼容接口抽象**：Primary（如 DeepSeek-V3 / 通义 Qwen）超时 `5s` 或 `429/5xx` 自动切换 Fallback 备用模型；内置 `MOCK_LLM=true` 仅用于离线单测，真实验收与线上运行必须连真实模型 | 不硬编码单一模型商；网关强控单 IP 限流（10 req/min）与每日 USD 预算上限（默认 `$2.00/天`） |

---

## 三、目录结构规划（单仓 Monorepo）

```text
/Users/silent/Developer/personal/crossborder-fulfill-copilot/
├── docs/
│   ├── superpowers/
│   │   ├── specs/2026-12-19-crossborder-fulfill-copilot-design.md
│   │   └── plans/2026-12-19-crossborder-fulfill-copilot-implementation.md
│   ├── implementation-log.md
│   └── eval-report.md
├── sql/
│   ├── 01_schema.sql              # 10 张核心表 DDL
│   ├── 02_users_readonly.sql      # cb_app(RW) 与 cb_readonly(仅 SELECT) 权限脚本
│   └── 03_seed_data.sql           # 4 仓、16 SKU、映射表、初始工单、费率表、T+14 结算流水
├── knowledge/
│   └── policies/                  # UPS/FedEx/USPS 附加费规则与 Amazon/ML 仓储政策原文 Markdown
├── services/
│   ├── java-core/                 # Spring Boot 3.4 + Java 21 + MyBatis-Plus + Redisson
│   └── ai-engine/                 # Python 3.12 + uv + FastAPI + LangGraph + FastMCP + sqlglot
├── web/                           # React + Vite + TypeScript + Tailwind 前端指挥台
├── eval/                          # 40 条标准评测集 + 自动化评测与报告生成脚本
├── deploy/
│   ├── compose.local.yaml         # 本机开发一键起全套（含本地 MySQL + Redis）
│   ├── compose.cloud.yaml         # 腾讯云 2C4G 复用 cost-cloud_default（仅 3 轻量容器）
│   └── Caddyfile.snippet          # 接入 xiachen-public-gateway-1 的反代片段
├── .env.example
└── README.md
```

---

## 四、核心数据模型（MySQL 8.4 · 10 张核心表）

1. **`platform_sku_mapping`**：`id`, `platform` (`AMAZON`/`MERCADO_LIBRE`/`TIKTOK`), `marketplace` (`US`/`MX`/`DE`), `asin`, `msku`, `fnsku`, `platform_sku`, `local_sku`, `mapping_status` (`MAPPED`/`UNMAPPED`), `updated_at`（唯一索引 `platform + marketplace + platform_sku`）。
2. **`oms_order`**：`id`, `order_no` (唯一), `platform`, `marketplace`, `platform_order_id`, `platform_updated_at` (UTC，防乱序覆盖), `dest_country`, `dest_zip`, `assigned_warehouse_id`, `carrier_code`, `shipping_fee_usd`, `order_amount_usd`, `status` (`PENDING`/`EXCEPTION`/`ALLOCATED`/`SHIPPED`), `exception_type`, `version` (乐观锁)。
3. **`oms_order_item`**：`id`, `order_id`, `local_sku`, `platform_sku`, `qty`, `weight_kg`, `length_cm`, `width_cm`, `height_cm`, `unit_price_usd`, `unit_cost_usd`。
4. **`oms_exception_ticket`**：`id`, `ticket_no`, `order_no`, `ticket_type` (`OUT_OF_STOCK`/`SURCHARGE`/`UNMAPPED_SKU`/`RECONCILIATION`/`INVENTORY_SCAN`), `thread_id` (LangGraph Checkpointer 线程 ID), `diagnosis_summary`, `recommended_action_json`, `estimated_saving_usd`, `approval_status` (`OPEN`/`WAITING_APPROVAL`/`APPROVED`/`REJECTED`/`EXECUTED`), `idempotency_key` (唯一), `approved_by`, `resolved_ms`。
5. **`wms_warehouse`**：`id`, `warehouse_code` (`US_WEST_LA`/`US_EAST_NJ`/`MX_CDMX`/`DE_HAMBURG`), `name`, `region`, `country`, `daily_storage_rate_cbm`, `sea_lead_days`, `air_lead_days`。
6. **`wms_inventory`**：`id`, `warehouse_id`, `local_sku`, `sku_name`, `category` (`ELECTRONICS`/`FURNITURE`), `available_qty`, `reserved_qty`, `in_transit_qty`, `avg_daily_sales`, `age_days`, `safety_stock_days`, `version`（联合唯一索引 `warehouse_id + local_sku`）。
7. **`wms_replenishment_plan`**：`id`, `warehouse_id`, `local_sku`, `risk_level` (`OUT_OF_STOCK_HIGH`/`NEGATIVE_MARGIN_BLOCKED`/`AGED`/`HEALTHY`), `days_of_supply`, `net_margin_pct`, `return_rate_pct`, `suggested_air_qty`, `suggested_sea_qty`, `est_cost_usd`, `rationale`, `status`。
8. **`tms_carrier_rate`**：`id`, `carrier_code` (`UPS_GROUND`/`FEDEX_HOME`/`USPS_GROUND`), `origin_warehouse_code`, `dest_zone`, `weight_min_kg`, `weight_max_kg`, `base_fee_usd`, `max_length_cm`, `oversize_surcharge_usd`, `remote_zip_prefix`, `remote_surcharge_usd`, `transit_days`。
9. **`fin_platform_settlement`**：`id`, `settlement_id`, `transaction_id`, `platform`, `marketplace`, `order_no`, `local_sku`, `fee_type` (`PRINCIPAL`/`COMMISSION`/`FBA_FEE`/`REFUND`/`REFUND_COMMISSION`/`STORAGE_FEE`/`AD_SPEND`/`FX_DIFF`/`IVA_TAX`), `currency`, `amount_original`, `fx_rate_to_usd`, `amount_usd`, `expected_usd`, `variance_usd`, `reconcile_status` (`MATCHED`/`VARIANCE_OPEN`/`CLAIM_DRAFTED`), `settled_at`（联合唯一索引 `settlement_id + transaction_id + fee_type` 防重账）。
10. **`ai_agent_trace`**：`id`, `trace_id`, `thread_id`, `ticket_no`, `agent_node`, `model_used`, `fallback_triggered`, `tool_calls_json`, `sql_executed`, `sql_ast_passed`, `rag_citations_json`, `prompt_tokens`, `completion_tokens`, `cost_usd`, `latency_ms`, `created_at`。

### 仿真种子数据规格（16 个 SKU + 4 海外仓 + 5 类初始异常工单）
- **4 仓**：`US_WEST_LA`、`US_EAST_NJ`、`MX_CDMX`（海运头程 42 天）、`DE_HAMBURG`。
- **16 个 SKU（3C 电子 + 家居大件混搭）**：包含 `CHAIR-ERG-09`（人体工学椅，美西缺货+高危断货）、`HOME-DESK-140`（电动升降桌，128cm 触发 UPS 超长+偏远 99701 双附加费）、`SOFA-PAD-202`（高退货率 28% + FBA 尺寸误测导致卖一单亏 `$3.20` 触发负毛利拦截）、`LAMP-LED-PRO`（库龄 214 天滞销）、`TENT-CAMP-4P`（德国仓 196 天滞销）、`EARBUD-ANC-X1` / `PB-GAN-100W` / `WATCH-FIT-S3`（3C 电子多平台 ASIN/MSKU/FNSKU 映射与墨西哥站多币种 MXN 结算）等。

---

## 五、核心接口契约与安全边界

### 5.1 Java Core 内部与演示接口（`:18095`，仅内网互通）
- `GET /internal/oms/tickets`：拉取待处理异常工单队列（支持按平台筛选）。
- `GET /internal/oms/orders/{orderNo}`：订单明细、SKU 映射状态与 4 仓实时库存快照。
- `POST /internal/oms/orders/{orderNo}/reroute`：**Redisson 排序多键锁**（按 `warehouse_id:local_sku` 字典序加锁防死锁）+ **`Idempotency-Key` 幂等校验** + 乐观锁事务更新订单状态与预占库存。
- `POST /internal/oms/mapping/resolve`：补录未映射 SKU 并重新释放拦截订单（幂等）。
- `POST /internal/tms/rates/compare`：确定性规则引擎精准计算多仓多渠道基础费 + 超长费 + 偏远费。
- `GET /internal/wms/inventory/radar`：库存风险雷达（联动近 30 天财务净毛利率与退货率）。
- `POST /internal/wms/replenishment/calc`：确定性海运/空运组合补货与负毛利拦截校验。
- `GET /internal/fin/reconciliation/summary`：T+14 财务结算账实差异汇总、明细与索赔建议。
- `POST /internal/connector/sync/trigger`：触发一次高仿真多平台同步（模拟 Amazon 429 限流退避、`NextToken` 游标续拉、异步报表三步曲、Pending 订单幂等更新）。
- `POST /internal/sandbox/reset`：一键事务还原全部演示数据到初始种子快照（带限频保护）。

### 5.2 Python FastMCP 工具清单（严格读写隔离）
| MCP Tool | 权限级别 | 安全与工程约束 |
| :--- | :--- | :--- |
| `readonly_sql_query` | **Read-Only** | `sqlglot` AST 白名单（仅单条 `SELECT`/只读 CTE、10 张业务表白名单、禁 `DDL/DML/跨库/系统表/SLEEP/LOAD_FILE/INTO OUTFILE`、强制 `LIMIT <= 100`）+ MySQL 纯 `SELECT` 只读账号 + `5s` 查询超时 |
| `get_order_fulfillment_context` | **Read-Only** | 聚合调用 Java OMS + WMS 接口返回订单与多仓库存快照 |
| `compare_shipping_channels` | **Read-Only** | 调用 Java TMS 精准试算多仓多渠道运费与附加费 |
| `search_logistics_policy_rag` | **Read-Only** | 混合检索（云端 Embedding + BM25 + RRF/云端 Rerank）返回带 `[文件名 · 章节/页码]` 溯源原文 |
| `calc_replenishment_with_margin` | **Read-Only** | 调用 Java WMS + FIN 确定性接口输出补货方案或负毛利拦截原因 |
| `get_reconciliation_variances` | **Read-Only** | 查询 T+14 财务对账差异与异常费用明细 |
| `submit_order_reroute` | **Write (HITL 强门禁)** | 仅在 LangGraph `interrupt()` 经人工显式 `APPROVE` 恢复后才允许执行，强制携带 `Idempotency-Key` |
| `send_ops_notification_email` | **Notify (HITL/显式触发)** | 默认写审计日志并模拟发信回执，环境变量开启 `MAIL_SMTP_ENABLED=true` 后可真实通过 QQ SMTP 发信 |

### 5.3 Python AI Gateway 对外 API（`:18096`，经 Caddy 暴露 `/api/v1/*`）
- `POST /api/v1/agent/stream`：触发工单诊断或自由自然语言提问，SSE 实时推送 `node_start`、`tool_call`、`rag_citation`、`sql_guard`、`hitl_interrupt`、`fallback_notice`、`done` 事件。
- `POST /api/v1/agent/approve`：提交 `APPROVE` / `REJECT`，从 Redis Checkpointer 恢复线程执行写回并返回最新订单/库存快照。
- `GET /api/v1/dashboard/overview`：返回顶部 ROI 指标、待处理工单、WMS 财务体检雷达、T+14 对账差异、上游同步日志、`ai_agent_trace` 记录以及 `eval/` 最新离线评测报告明细。
- `POST /api/v1/guardrail/test`：公网 0 成本实时安全拦截测试接口（直接走 `sqlglot` AST 与权限白名单校验，4ms 返回拦截原因，不调用大模型、不触达数据库）。
- `POST /api/v1/sandbox/reset`：透传重置演示数据，同步清理关联 Redis Checkpointer 演示线程。

### 5.4 安全、隐私与资源约束
- **严禁提交任何密钥**：所有 API Key、MySQL/Redis 密码、SMTP 授权码均由 `.env`（已 `.gitignore`）注入，日志与 Trace 自动脱敏。
- **公网防刷**：单 IP 限流（10 次/分钟）+ 每日大模型预算上限（默认 `$2.00/天`），超限返回友好提示而不打爆账单。
- **2C4G 内存硬限**：`copilot-java-core` `512m`（`-Xmx256m -Xss512k`）、`copilot-ai-engine` `512m`、`copilot-web` `64m`，全套复用 `cost-cloud_default` 外部网络与 Caddy 2。

---

## 六、验收标准（DoD）

1. **Java 供应链底座**：全部 OMS/WMS/TMS/FIN/Connector 核心服务通过 JUnit 5 + Mock/H2/MySQL 单元测试，覆盖 Redisson 排序加锁防死锁、幂等重放、429 指数退避、Pending 乱序拒绝、负毛利补货拦截与财务对账勾稽。
2. **Python AI 与安全护栏**：`pytest` 全绿；10 条恶意 SQL/Prompt 注入攻击 **100% 拦截**且数据库执行器未被调用；主模型模拟超时/429 时自动无缝切备用模型并在 Trace 记录 `fallback_triggered=true`；重启 Python 进程后 Redis 中挂起的 HITL 工单仍可正常批准恢复。
3. **40 条 Eval 评测集**：一键脚本基于真实大模型跑出真实可复现报告（落盘 `docs/eval-report.md` 与 `eval/latest_report.json`），明确区分真实模型通过率与离线单测，不伪造数据。
4. **前端控制台与端到端联调**：本地与浏览器实测 5 类真实工单 + 自由提问 + 批准执行后订单/库存数字实时跳变 + 一键重置演示数据 + Screen 2 评测/安全/同步监控面板完整无报错。
5. **云端部署就绪**：提供经校验的 `deploy/compose.cloud.yaml` 与 `deploy/Caddyfile.snippet`；正式推送镜像与上线需等你当次明确授权后执行。

---

## 七、非目标（本期不做）
- 不做用户注册登录、多租户与复杂 RBAC 权限管理（免登录直达演示）；
- 不对接需要付费资质的真实生产 Amazon SP-API / Mercado Libre 线上卖家账号（使用高仿真 Mock 平台沙盒完整复现工程坑）；
- 不在服务器上部署本地开源大模型权重或重型向量数据库。
