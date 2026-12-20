# Internal SOP: Multi-Warehouse Replenishment, Negative-Margin Circuit Breaker & Approval Matrix

- **Document**: `Internal_OMS_WMS_Replenishment_SOP.md`
- **Effective Date**: 2026-01-01
- **Owner**: Cross-Border Supply Chain Operations & Finance Control (Shenzhen HQ)

---

## [P2 §1.1] Deterministic Sea + Air Replenishment Formula (确定性海空协同补货公式)

1. **Zero-Hallucination Calculation Principle**: AI agents MUST NEVER invent replenishment quantities via free-form LLM arithmetic. All quantities MUST be computed by Java Core's deterministic engine (`POST /internal/wms/replenishment/calc`) using verified `wms_inventory` and `wms_warehouse` fields.
2. **Days of Supply (DOS)**: `DOS = available_qty / avg_daily_sales`.
3. **Target Pipeline Coverage**: `TargetUnits = ceil(avg_daily_sales × (sea_lead_days + safety_stock_days))`.
4. **Net Shortfall**: `NetShortfall = max(0, TargetUnits - (available_qty + in_transit_qty))`.
5. **High Stockout Risk Trigger (`OUT_OF_STOCK_HIGH`)**: Triggered when `DOS < safety_stock_days` OR `DOS < sea_lead_days / 2`.
   - **Air-Freight Bridge (`suggested_air_qty`)**: Covers the gap before sea shipment arrives (`air_bridge_days = max(0, air_lead_days + 7 - floor(DOS))`, minimum 30 units when shortfall permits), carrying an `$8.50 / unit` air surcharge.
   - **Sea-Freight Main Batch (`suggested_sea_qty`)**: `max(0, NetShortfall - suggested_air_qty)`.

---

## [P5 §2.1] Financial Margin Circuit Breaker — Mandatory Replenishment Block (负毛利一票否决红线)

1. **Why Pure Sales-Velocity Replenishment Fails**: Reordering fast-selling SKUs without checking real 30-day settled net profit creates a "the faster it sells, the faster cash burns" death spiral (especially when FBA Cubiscan mismeasures dimensions or defective batches spike return rates).
2. **Hard Blocking Thresholds (`NEGATIVE_MARGIN_BLOCKED`)**:
   - **Verified 30-Day Net Margin `< 0.00%`**, **OR**
   - **Verified 30-Day Return Rate `> 20.00%`**.
3. **Mandatory System Action**: When either condition triggers (e.g., `SOFA-PAD-202` with `-8.50%` net margin and `28.00%` return rate), the system MUST set `suggested_air_qty = 0`, `suggested_sea_qty = 0`, `status = BLOCKED`, calculate projected 30-day bleed (`unit_net_profit_usd × avg_daily_sales × 30`), and open a joint Finance + QC audit task before any PO can be approved.

---

## [P8 §3.1] Human-in-the-Loop (HITL) Write-Action Approval Matrix (高危写操作人工审批矩阵)

1. **Read-Only Autonomy**: AI Copilot may autonomously query orders, compare carrier rates, calculate replenishment plans, reconcile settlement variances, and retrieve policy citations without human approval.
2. **Mandatory HITL Gate (`interrupt()`)**: Any mutation to live ERP state MUST suspend execution in Redis Checkpointer and await explicit operator approval (`Approve` / `Reject`):
   - **OMS Warehouse/Carrier Reroute (`POST /internal/oms/orders/{orderNo}/reroute`)**: Requires Operations Lead approval + unique `idempotency_key` + Redisson ordered locks (`warehouseId:localSku`) + MySQL optimistic `version` check.
   - **Platform SKU Mapping Binding (`POST /internal/oms/mapping/resolve`)**: Requires Merchandising/OMS Admin approval so an incorrect mapping never mis-ships wrong inventory across marketplaces.
   - **Replenishment Purchase Order Release**:
     - `est_cost_usd <= $5,000`: Supply Chain Ops Lead approval;
     - `$5,000 < est_cost_usd <= $25,000`: Supply Chain Director + Finance Manager dual sign-off;
     - `est_cost_usd > $25,000`: VP / General Manager approval.

---

## [P11 §4.1] Aged Inventory (>180 Days) Stop-Loss Escalation (超龄库龄止损升级规则)

1. **Warning Tier (120–179 Days)**: Flagged in weekly WMS digest for early PPC coupon push (`10%–15%` off) to clear stock before the 180-day penalty cliff.
2. **Red Line Tier (>180 Days, `AGED`)**: Automatic replenishment is strictly prohibited (`suggested_air_qty = 0, suggested_sea_qty = 0`); operations must choose between **40% promotional liquidation**, **cross-warehouse seasonal transfer**, or **removal/disposal** within 14 days.

---

## 文档中文说明（速览与业务对照）

- **这份文档是干什么的**：模拟公司内部 **《海外仓补货算法、负毛利熔断红线与 AI 写操作人工审批（HITL）权限 SOP》**，把咱们项目的核心工程纪律和业务红线全部制度化。
- **核心硬性规则速查**：
  1. **禁止大模型口算补货量（`P2 §1.1`）**：所有海空补货件数必须调 Java Core 确定性公式计算，严禁 LLM 自己拍脑袋算术。
  2. **负毛利/高退货一票否决（`P5 §2.1`）**：近 30 天净毛利 `< 0%` 或退货率 `> 20%` 一律自动置为 `NEGATIVE_MARGIN_BLOCKED`（如 `SOFA-PAD-202` 净毛利 `-8.5%`、退货率 `28%`），空海运建议量全部归零。
  3. **HITL 人工审批矩阵（`P8 §3.1`）**：只读查询 AI 可全自动执行；凡涉及改仓、扣库存、绑定 SKU 映射、超 `$5,000` 采购单，必须通过 LangGraph `interrupt()` 挂起到 Redis 等人工审批并携带幂等键。
  4. **超龄红线（`P11 §4.1`）**：`120–179` 天提前预警、`>180` 天严禁补货并强制止损清仓/调拨。
- **项目内对应场景**：直接对应 `WmsReplenishmentServiceImpl`、`OmsRerouteServiceImpl` 的硬编码逻辑，以及 Task 3 中 LangGraph 的 **HITL 门禁审批**设计。
