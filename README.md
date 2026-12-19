# CrossBorder-Fulfill-Copilot

> 面向深圳跨境电商（欧美 + 拉美多站点、3C 电子 + 家居大件、多海外仓）的企业级 **Java 供应链底座 + Python LangGraph Multi-Agent + FastMCP** 履约异常诊断与智能补货指挥台。

## 核心能力

1. **Tab 1 · 异常履约指挥台**：真实 ERP 待处理异常工单队列（缺货拆单/改仓、UPS/FedEx 尾程大件与偏远附加费避坑、美客多未映射 SKU 拦截、T+14 对账差异、4 仓巡检）+ 自由自然语言 Copilot + SSE 多智能体推理直播 + Hybrid RAG 原文条款溯源 + Redis 持久化 HITL 人工审批 + 分布式锁幂等回写。
2. **Tab 2 · 库存补货与财务对账**：4 仓（美西 LA / 美东 NJ / 墨西哥城 / 德国汉堡）补货财务毛利体检、负毛利 SKU 补货拦截、超龄 >180 天滞销止损、T+14 平台结算对账差异归因与上游多平台同步适配监控（Amazon SP-API 429 限流退避、`NextToken` 游标、异步报表三步曲、Pending 订单幂等更新）。
3. **Tab 3 · 安全护栏与 Eval 评测**：40 条标准评测集离线实测明细、`ai_agent_trace` 全链路可观测与主备模型自动降级日志、0 成本 4ms 实时 `sqlglot` AST 安全拦截测试与公网预算防刷监控。

## 正式项目文档

- [设计文档（Spec）](docs/superpowers/specs/2026-12-19-crossborder-fulfill-copilot-design.md)
- [实施计划（Implementation Plan）](docs/superpowers/plans/2026-12-19-crossborder-fulfill-copilot-implementation.md)

## 本地快速启动基础设施（Task 1）

```bash
cp .env.example .env
make up-infra
make init-db
make verify-readonly
```

> 安全提醒：严禁将包含真实密钥的 `.env` 提交到 Git 仓库。AI 查数始终使用最小权限 `cb_readonly`（仅 `SELECT`），任何写操作均需经 HITL 人工审批并通过 Java 底座携带 `Idempotency-Key` 事务执行。
