# 测试验证与 2 分钟面试演示手册（CrossBorder-Fulfill-Copilot）

> 本文档提供从**自动化单元测试**、**四端本地全链路人工验收**到**面试官现场 2 分钟演示剧本**的完整执行步骤，确保演示全程零报错、每一步都有真实 MySQL / Redis / AI 推理数据支撑。

---

## 一、演示前准备（4 端健康检查）

确保本地 4 个组件全部处于运行状态：

| 组件 | 启动方式 | 端口 / 健康检查 |
| :--- | :--- | :--- |
| **MySQL 8.4 + Redis 8.4** | `make up-infra`（Docker Desktop） | MySQL `127.0.0.1:13306` / Redis `127.0.0.1:16379` |
| **Java Core（DDD 强事务底座）** | IDEA 运行 `CopilotCoreApplication` | `http://127.0.0.1:18095/actuator/health` → `{"status":"UP"}` |
| **Python AI Engine（LangGraph + FastMCP）** | PyCharm 运行 `services/ai-engine/src/copilot_ai/main.py` | `http://127.0.0.1:18096/health` → `{"status":"UP"}` |
| **React 指挥台前端** | VS Code 终端执行 `cd web && npm run dev` | 浏览器打开 `http://127.0.0.1:5173` |

> **演示前复位**：打开页面后先点一次右上角 **「重置演示数据」**，确保所有工单回到初始 `EXCEPTION` / `PENDING` 状态、美西仓 `HOME-DESK-140` 可用库存为 `42`（预占 `6`）。

---

## 二、自动化测试回归（确保底层代码无 Bug）

在仓库根目录分别执行三栈测试，全部应为 **100% 绿灯**：

```bash
# 1. Java 21 供应链核心（DDD 纯领域单测 + 应用编排单测，预期 11/11 PASS）
JAVA_HOME=/Users/silent/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home \
  mvn -f services/java-core/pom.xml clean test

# 2. Python 3.12 AI 编排引擎（sqlglot 13 类注入 / RAG / 主备降级 / Redis HITL / FastMCP / SSE，预期 31/31 PASS）
cd services/ai-engine && uv run pytest -q && cd -

# 3. React + Vite 前端（类型检查 + Vitest 单测 + 生产构建，预期 0 错误 / 3/3 PASS）
npm --prefix web run typecheck && npm --prefix web test && npm --prefix web run build
```

---

## 三、全链路人工验证步骤（7 步逐项勾选）

按顺序在浏览器 `http://127.0.0.1:5173` 完整点一遍，确认前后端与真实数据库联动正常：

### Step 1：验证 Tab 1 首页与平台筛选
- [ ] 顶部 4 张 KPI 卡均显示真实数值（`5 单`、可申诉 `$384.60`、预警 SKU、SP-API 同步 `94.7%`）。
- [ ] 左侧 `待处理异常工单 (5)` 下拉切换 **「Amazon」** → 队列过滤为 2 张 Amazon 工单；切回 **「全部平台」** → 恢复 5 张。

### Step 2：验证核心闭环 `#TTS-88312`（SSE 推理 + RAG 溯源 + HITL 审批改派）
- [ ] 点击左侧 **`#TTS-88312 · 大件发偏远邮编 99701 附加费超阈值`**。
- [ ] 中间区域依次出现：LangGraph 节点（`router_node` → `diagnose_and_plan_node`）、3 条 `READ_ONLY` FastMCP 工具记录、**可展开的 Hybrid RAG 引用卡片**（必须包含 `[UPS_2026_US_Surcharge_Guide.md · P14 §3.2]` 或 `P14 §3.3` 与 `FedEx_2026_Home_Delivery_Rules.md`）、以及黄色 **HITL 强制门禁挂起横幅**。
- [ ] 右侧出现比价决策卡：`UPS_GROUND ($68.50)` vs 推荐 `FEDEX_HOME ($42.20)`，**立省 `$26.30`（`-38.4%`）**。
- [ ] 点击 **「批准执行并写入 ERP」**：
  - [ ] 右侧出现绿色确认卡片，订单状态跳变 **`EXCEPTION → ALLOCATED`**，美西仓 `HOME-DESK-140` 库存实时从 **`可用 42 / 预占 6` 变为 `可用 41 / 预占 7`**。
  - [ ] 左侧 `#TTS-88312` 徽标自动变为绿色 **「已执行」**。

### Step 3：验证自由查询 Text-to-SQL（`sqlglot` AST + `cb_readonly` 真库）
- [ ] 在左侧底部 **「AI 供应链助手 · 自由查询」** 点击快捷胶囊 **「查询所有库龄超过180天的超龄库存」**。
- [ ] 中间区域黑色 SQL 框显示 `PASS · 2 行`，下方表格真实返回 MySQL 数据：**`LAMP-LED-PRO`（214 天）** 与 **`TENT-CAMP-4P`（196 天）**。

### Step 4：验证 Tab 1 其它异常工单（缺货拆合单 & 未映射 SKU）
- [ ] 点击 **`#AMZ-90421`** → 右侧给出拆单 `$46.30` vs 美东整单合并 `$31.50`（省 `$14.80`）的审批提案。
- [ ] 点击 **`#ML-88210`** → 右侧给出将美客多未映射编码 **`ML-MX-8821`** 绑定至标准 SKU **`EARBUD-ANC-X1`** 的审批提案。

### Step 5：验证 Tab 2（库存补货与财务对账）
- [ ] 点击顶部 Tab **「库存补货与财务对账」**。
- [ ] WMS 全宽体检表中清晰可见 **`SOFA-PAD-202`** 标红为 **「负毛利阻断」**（净毛利 `-8.5%` / 退货率 `28.0%`，建议补货 `空 0 / 海 0`），以及 2 条 **「超龄滞销」**。
- [ ] 左下 T+14 财务差异明细表总计 **`-$412.80`**，可申诉金额 **`$384.60`**（自动剔除 `FX_DIFF -$28.20` 汇兑差异）。
- [ ] 右下上游同步监控显示 `AMAZON` / `MERCADO_LIBRE` / `TIKTOK` 三平台同步计数与黑色终端实时日志。

### Step 6：验证 Tab 3（0 成本安全拦截沙盒与全链路 Trace）
- [ ] 点击顶部 Tab **「安全护栏与 Eval 评测」**。
- [ ] 依次点击 **「DROP TABLE 删表攻击」**、**「堆叠注入攻击」**、**「跨库读取系统用户表」**、**「越权调用 WRITE_HITL 工具」** → 均在 **5ms 内返回红色 `BLOCKED`**，且明确显示 **`LLM 调用: 否 · DB 触达: 否`**。
- [ ] 点击 **「合法只读 SELECT」** → 返回绿色 `PASS`，且自动补齐 `LIMIT 100`。
- [ ] 右侧 `ai_agent_trace` 列表可见刚刚操作产生的真实节点审计记录（含模型名、耗时与美元成本）。

### Step 7：验证「重置演示数据」幂等还原
- [ ] 点击右上角 **「重置演示数据」** → 页面刷新回到初始 5 张待处理工单，MySQL 数据与 Redis 挂起断点一并还原干净。

---

## 四、面试现场 2 分钟黄金演示剧本

> **开场定位（15 秒）**：  
> “这是一个面向深圳跨境电商痛点的 **Java 21 + Python 3.12 LangGraph 双栈智能体履约指挥台**。核心原则是：**确定性算账与强事务交给 Java DDD 底座，推理/RAG/审批流编排交给 Python DDD 引擎，两者通过 FastMCP 读写分权和 HITL 门禁严格隔离。**”

1. **演示核心痛点与审批闭环（55 秒）——停留在 Tab 1**：
   - 点 **`#TTS-88312`**，指着中间流式输出说：*“大模型先调只读工具查订单与 Java TMS 规则引擎，再通过 Hybrid RAG 检索出 **UPS P14 §3.2 / §3.3** 原文条款，严禁靠记忆瞎编附加费。”*
   - 指着右侧黄色 HITL 横幅说：*“高危写操作在这里被 LangGraph `interrupt()` 强制挂起并写入 **Redis Checkpointer**——就算此时重启 Python 容器，审批进度也不会丢。”*
   - 点 **「批准执行并写入 ERP」**，指着库存跳变（`42 -> 41`）：*“批准后携带 `Idempotency-Key` 回调 Java Core，底层用 **Redisson 字典序多键锁 + 乐观锁** 防死锁防超卖。”*
2. **演示业务深度（25 秒）——切到 Tab 2**：
   - 指着 **`SOFA-PAD-202` 负毛利阻断** 和 **`T+14` 对账表**：*“传统 ERP 只看销量补货很容易卖爆亏钱，我们强制联动近 30 天财务净毛利，负毛利或退货率超 20% 一票否决阻断补货；财务差异里也自动区分了可申诉项 `$384.60` 和正常汇兑差 `-$28.20`。”*
3. **演示工程安全底线（25 秒）——切到 Tab 3**：
   - 连点 **「DROP TABLE 删表攻击」** 和 **「越权调用 WRITE_HITL 工具」**：*“公网暴露最怕注入和越权，我们把 `sqlglot` AST 白名单放在最前（0 成本 3ms 拦截，不耗 Token 不触库），后面还叠加了 MySQL `cb_readonly` 纯只读账号、主备模型 429 自动降级与每日预算熔断。”*
4. **收尾动作（5 秒）**：点右上角 **「重置演示数据」** 一键复原，留给面试官随时自由提问或亲手试。
