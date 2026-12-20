# TikTok Shop US Seller Fulfillment SLA, Carrier Rules & Penalty Policy

- **Document**: `TikTok_Shop_US_Fulfillment_And_SLA_Policy.md`
- **Effective Date**: 2026-01-01
- **Applies To**: TikTok Shop US Seller-Shipped (`Ship by Seller`) & 3PL Overseas Warehouse Fulfillment (`US_WEST_LA`, `US_EAST_NJ`)

---

## [P2 §1.1] Dispatch & Valid Carrier Scan SLA (美区履约与 3 工作日上网红线)

1. **Dispatch Deadline (TTS-to-RTS)**: Seller-shipped orders must transition from `AWAITING_SHIPMENT` to `AWAITING_COLLECTION` (label created) within **2 business days** and receive a **valid first carrier acceptance scan** within **3 business days** of order creation (UTC converted to warehouse local business calendar).
2. **Auto-Cancellation Threshold**: Orders lacking a valid carrier scan within **7 calendar days** are automatically cancelled by TikTok Shop, triggering full buyer refund plus a **Seller Fault Cancellation (SFC)** strike.
3. **Late Dispatch Rate (LDR) Red Line**: Shops must keep Late Dispatch Rate strictly **< 4.0%** over rolling 30 days. Breaching `4.0%` triggers 2–6 violation points, suppression of affiliate/Livestream traffic, and extended settlement holds (`T+15` → `T+31`).

---

## [P5 §2.2] Approved US Carriers & Oversize Furniture Routing (认可承运商与大件改派规则)

1. **Whitelisted Tracking Carriers**: TikTok Shop US validates real-time tracking webhooks exclusively for approved carriers including **`UPS_GROUND`**, **`FEDEX_HOME`**, **`USPS_GROUND`**, and `ONTRAC`. Unrecognized freight brokers fail scan validation and count as "Invalid Tracking Number" (VTR penalty).
2. **Pre-Label Carrier Rerouting Window**: Before a tracking number is uploaded to TikTok Shop (`status = EXCEPTION` or `PENDING`), OMS may freely switch carrier from `UPS_GROUND` to `FEDEX_HOME` (e.g., `#TTS-88312` saving `$26.30` with identical 4-day transit SLA) **without** any platform penalty.
3. **Post-Label Tracking Edit Limit**: Once a tracking number is submitted to TikTok Shop, sellers have only **1 edit opportunity within 24 hours** before first carrier scan; therefore, TMS surcharge comparison and human approval (HITL) MUST complete **prior** to label purchase.

---

## [P8 §3.1] Oversize Returnless Refund & High-Return Dispute Rules (大件退货与纠纷规则)

1. **Return Window**: TikTok Shop US grants buyers a **30-calendar-day** return window from delivery date (extended to 45 days for Q4 holiday purchases).
2. **INR (Item Not Received) Protection**: Orders shipped via TikTok Shipping or approved carriers with **Photo Proof of Delivery (PPOD)** and GPS coordinates within 50m of buyer ZIP (e.g., `FEDEX_HOME`) qualify for seller protection against fraudulent INR chargebacks.
3. **Negative-Margin Return Threshold**: If a TikTok Shop SKU's buyer-fault + defective return rate exceeds **15%–20%** (e.g., `SOFA-PAD-202` at `28%`), TikTok Account Health issues a **Product Quality Suspension Warning**; WMS must halt replenishment immediately until QC root cause is closed.

---

## [P11 §4.2] TikTok Shop Settlement Reserve & Affiliate Commission Deduction (结算与达人佣金口径)

1. **Standard Settlement Cycle**: Verified US shops settle **T+8 calendar days** after confirmed delivery (`Express` tier: `T+1` for low-violation accounts; `Reserve` tier: `T+15` for accounts with LDR > 4%).
2. **Fee Breakdown**: Platform referral fee (`6%–8%`), affiliate creator commission (`10%–20%`, non-refundable if paid prior to late dispute unless clawed back in the next cycle), and co-funded flash-sale voucher subsidies must be reconciled line-by-line in `fin_platform_settlement`.

---

## 文档中文说明（速览与业务对照）

- **这份文档是干什么的**：模拟 **2026 年 TikTok Shop 美国本土店履约时效（SLA）、认可物流商、大件改派窗口与判罚政策**，补齐咱们多平台里 TikTok 渠道的专属规则。
- **核心硬性数字与履约红线**：
  1. **3 工作日上网红线（`P2 §1.1`）**：必须在 **2 个工作日内打单、3 个工作日内有真实首扫上网**，7 天未上网自动撤单扣分；延迟发货率（LDR）红线 **< 4.0%**，超标会被限流且回款周期拉长。
  2. **打单前完成比价与审批（`P5 §2.2`）**：`UPS_GROUND` / `FEDEX_HOME` / `USPS_GROUND` 均在白名单内；订单处于 `EXCEPTION`（打单前）切换承运商无任何平台罚分，所以必须把 **TMS 比价 + HITL 人工审批**卡在打单落库之前。
  3. **大件防“未收到货”纠纷（`P8 §3.1`）**：优先选用带免费门口拍照签收（PPOD）的 `FEDEX_HOME`，可大幅降低 `$299` 客单价大件升降桌的恶意拒付损失。
- **项目内对应场景**：对应 TikTok Shop 异常工单 **`#TTS-88312`**、`TikTokShopAdapter` 同步适配器以及 `oms_order` 表。
