# Amazon FBA & Mercado Libre MX Aged Storage, Cubiscan Claim & Settlement Policy

- **Document**: `Amazon_ML_Storage_And_Settlement_Policy.md`
- **Effective Date**: 2026-01-01
- **Applies To**: US / EU Amazon FBA, 3PL Overseas Warehouses (`US_WEST_LA`, `US_EAST_NJ`, `DE_HAMBURG`), and Mercado Libre Mexico (`MX_CDMX`)

---

## [P4 §1.2] Aged Inventory Surcharge (>180 Days 超龄长期仓储费规则)

1. **Base Monthly Storage Fees**: Standard 3PL overseas warehouses charge `$0.85–$0.92 / CBM / day` (Amazon FBA standard-size off-peak: `$0.78 / cu ft`, Q4 Oct–Dec peak: `$2.40 / cu ft` — a 3× surge).
2. **Escalating Aged Inventory Tiers**:
   - **181–270 Days Tier**: Units stored for **more than 180 days** incur an escalating monthly Aged Inventory Surcharge (`$1.50 / cu ft` or `3.5×` 3PL base storage rate), frequently reaching **$400–$650/month per slow-moving SKU** (e.g., `LAMP-LED-PRO` at `214 days` = `$620/month`, `TENT-CAMP-4P` at `196 days` = `$410/month`).
   - **271–365 Days Tier**: Surcharge escalates to `$3.80 / cu ft` (or `5.0×` 3PL base rate); automatic liquidation becomes mandatory unless gross margin exceeds `45%`.
   - **>365 Days Tier**: Surcharge reaches `$6.90 / cu ft` or `$0.15 / unit` minimum — holding stock beyond 1 year almost always yields negative net salvage value.
3. **Liquidation vs. Inter-Warehouse Transfer vs. Disposal Decision Rule**:
   - Prefer **on-site promotional liquidation (e.g., 40% off Lightning Deal / Outlet)** when expected net recovery exceeds 3 months of upcoming storage fees (`LAMP-LED-PRO`: net recovery `$3,870` vs. `$620/month` burn).
   - Prefer **seasonal inter-warehouse transfer** when another region is entering peak demand (`TENT-CAMP-4P`: transfer `DE_HAMBURG` → `US_EAST_NJ` yields `+$1,420` net advantage over disposal).
   - Use **Disposal / Donation** only when liquidation net proceeds are negative after removal fees (`$1.04–$2.85 / unit`).

---

## [P8 §2.3] FBA Cubiscan Dimension Mismeasurement Reimbursement SOP (尺寸误测索赔规则)

1. **Root Cause**: Automated warehouse Cubiscan laser scans occasionally record loose outer polybags, air-pillow bulges, or protruding carton flaps as inflated dimensions (e.g., `SOFA-PAD-202` actual length `38 cm` mismeasured as `52 cm`), reclassifying a Standard-Size item into Large Bulky/Oversize tier and overcharging FBA fulfillment fees by **$5.00–$8.00 per unit**.
2. **Evidence Checklist & Claim Procedure**: Sellers may open a Seller Central re-measurement & reimbursement case within **90 days** of settlement by attaching:
   - Factory carton specification sheet & 3-angle ruler measurement photos;
   - Exact `FNSKU` (`X003SOF202`) and `ASIN` (`B09SOFA202`);
   - Itemized `settlement_id` and `transaction_id` rows showing the overcharge (`-$298.40` across 46 units in `STL-2026W49-US`).
3. **Re-measurement Cap**: Amazon permits up to **20 Cubiscan re-measurement requests per seller account per calendar month**; finance/ops must prioritize high-volume negative-margin SKUs first.
4. **Replenishment Guardrail (负毛利补货阻断规则)**: Any SKU with verified 30-day **net margin < 0%** or **return rate > 20%** MUST be blocked from automatic replenishment (`NEGATIVE_MARGIN_BLOCKED`) until FBA fee disputes or product quality defects are resolved.

---

## [P12 §3.1] Referral Commission Refund & Settlement Reconciliation (T+14 退佣与勾稽规则)

1. **T+14 Settlement Cycle**: Amazon disburses funds on a 14-day settlement cycle with a rolling Account Level Reserve (DD+7 delivery date reserve). Finance reconciles `fin_platform_settlement` against `oms_order` by `(order_no, fee_type)` within 48 hours of each settlement close.
2. **Amazon Refund Commission Rule (80% 退佣规则)**: When an order is fully refunded (e.g., `#AMZ-89104`), Amazon must return **80% of the original Referral Fee** (retaining only the lesser of **$5.00** or **20%** as Refund Administration Fee). Missing refund commission credits (`-$86.20`) qualify for immediate Seller Central settlement dispute within **90 days**.
3. **Exceptions (不可索赔的正常扣费)**:
   - FBA outbound fulfillment fees are **non-refundable** on customer returns (except when carrier/FBA warehouse damage is proven).
   - High-return categories (Apparel & Shoes, plus SKUs exceeding category Return Processing Fee thresholds) incur a non-refundable Returns Processing Fee.

---

## [P15 §4.1] Mercado Libre Mexico (MX) IVA Tax, FX Variance & Lead Time Rules (美客多墨西哥税务与汇兑)

1. **Multi-Currency & 16% IVA Withholding**: Mexico marketplace (`MERCADO_LIBRE / MX`) settles orders in **MXN** with **16% local Value-Added Tax (IVA)** (`IVA_TAX`) and up to **20% ISR income tax** withholding if the seller lacks a registered Mexican **RFC (Registro Federal de Contribuyentes)** tax ID.
2. **FX Reconciliation Policy (`FX_DIFF`)**: Daily accounting converts MXN settlement lines at the settlement-date spot FX rate (`fx_rate_to_usd`, e.g., `0.050000`). Differences between order-date estimated USD and settlement-date realized USD (e.g., `-$28.20` on `#ML-88102`) are booked to **`FX_DIFF`** (non-claimable accounting variance) so they do not distort SKU operational margin or trigger false platform claims.
3. **Mexico Sea Freight & Customs Lead Time**: Ocean freight from Shenzhen/Yantian to Manzanillo or Lázaro Cárdenas plus Mexican NOM certification customs clearance averages **42 days** (`MX_CDMX`), requiring safety stock thresholds of at least **21 days** and earlier air-freight bridging (`9 days`) for fast-moving 3C SKUs such as `EARBUD-ANC-X1`.

---

## 文档中文说明（速览与业务对照）

- **这份文档是干什么的**：模拟 **Amazon FBA 与美客多墨西哥站（Mercado Libre MX）的仓储、尺寸误测索赔、T+14 结算退佣及税务汇兑政策手册**，覆盖 WMS 超龄止损与 FIN 财务对账两大高频痛点。
- **核心硬性数字与财务红线**：
  1. **超龄长期仓储费（`P4 §1.2`）**：库龄超 **180 天** 仓储费暴涨（如 `LAMP-LED-PRO` 214 天每月烧 `$620`、`TENT-CAMP-4P` 196 天每月烧 `$410`）；明确给出“站内打折清仓 vs 季节性跨仓调拨 vs 弃置”的定量决策口径。
  2. **Cubiscan 尺寸误测索赔 + 负毛利补货熔断（`P8 §2.3`）**：`SOFA-PAD-202` 被误测尺寸多扣 `$298.40`（90 天内可附尺寸图+FNSKU 申诉）；且明确规定 **近 30 天净毛利 < 0% 或退货率 > 20% 必须触发 `NEGATIVE_MARGIN_BLOCKED` 阻断盲目补货**。
  3. **退款 80% 佣金返还规则（`P12 §3.1`）**：全额退款订单亚马逊必须退还 80% 销售佣金，漏退（如 `-$86.20`）属于**可申诉差额**。
  4. **美客多 MXN 汇兑与 16% IVA（`P15 §4.1`）**：`FX_DIFF`（`-$28.20`）和 `IVA_TAX` 属于正常汇兑/税务科目核销，**不算平台多扣、不可发起申诉**（所以总差异 `-$412.80` 里，可申诉金额精准等于 `$298.40 + $86.20 = $384.60`！）。
- **项目内对应场景**：对应工单 **`#FIN-2026W49`**、**`#WMS-1219`**，以及 `FinReconciliationServiceImpl`、`WmsReplenishmentServiceImpl`、`fin_platform_settlement` 和 `wms_replenishment_plan` 表。
