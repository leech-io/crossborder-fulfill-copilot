# UPS 2026 US Domestic Ground Surcharge & Additional Handling Guide

- **Document**: `UPS_2026_US_Surcharge_Guide.md`
- **Effective Date**: 2026-01-01
- **Applies To**: US Domestic Ground Commercial & Residential Shipments from `US_WEST_LA` (Los Angeles) and `US_EAST_NJ` (New Jersey) 3PL Warehouses
- **Carrier Code**: `UPS_GROUND`

---

## [P4 §1.1] Dimensional Weight (DIM) & Billable Weight Calculation (体积重计费口径)

1. **Standard US Domestic DIM Divisor**: UPS Ground calculates Dimensional Weight as `(Length × Width × Height in inches) / 139`, rounded up to the next whole pound. Under our 2026 Cross-Border Furniture Contract, an improved divisor of **166** applies only to standard parcels under `48 inches`; oversize parcels revert to the published **139** divisor.
2. **Billable Weight Rule**: Billable weight equals `max(Actual Scale Weight, DIM Weight)`. Lightweight bulky cartons (such as pillows or lamp shades) frequently bill at 1.4×–2.2× actual weight unless vacuum-compressed.
3. **Audit Variance Note**: UPS automated laser tunnels (Dimensioners) round any fractional inch **up** to the next whole inch (`47.2 in` → `48 in`, `48.1 in` → `49 in`), meaning a carton nominally `122 cm` (`48.03 in`) will routinely trigger the `>48 in` threshold if carton bowing occurs in transit.

---

## [P8 §2.1] Residential Delivery & Fuel Surcharge Baseline (住宅派送与燃油附加费)

1. **Residential Surcharge**: Deliveries to non-commercial addresses incur a **$5.65** UPS Ground Residential surcharge (already blended into contracted base rates for cross-border B2C accounts, whereas commercial-only quotes exclude it).
2. **Weekly Indexed Fuel Surcharge**: Ground fuel surcharge adjusts every Monday based on the US On-Highway Diesel Index (2026 baseline band: `16.25%–18.50%`), applied to **both** base transportation charges and eligible accessorial surcharges (including Additional Handling and Delivery Area Surcharges).
3. **Address Correction Fee**: Invalid or incomplete ZIP+4 / apartment suite mismatches trigger a **$22.50** Address Correction fee; OMS must block orders lacking valid destination ZIP prior to label purchase.

---

## [P14 §3.2] Additional Handling – Length & Dimension Threshold (超长附加费规则)

1. **Longest Side Rule (单边长度阈值)**: Any domestic Ground package whose longest side exceeds **48 inches (122 cm)** triggers the **Additional Handling – Dimensions (AHS-Dim)** surcharge of **$24.00 per package** (Zone 2–8 standard commercial/residential rate).
2. **Second Longest Side Rule**: Any package whose second-longest side exceeds **30 inches (76 cm)** also incurs the **$24.00** Additional Handling surcharge.
3. **Length + Girth Rule**: Any package whose `Length + 2 × (Width + Height)` exceeds **105 inches (266.7 cm)** incurs AHS-Dim (`$24.00`) even when the longest side is under `48 inches`.
4. **Weight Trigger (AHS-Weight, Non-Stacking with AHS-Dim)**: Packages with actual weight exceeding **50 lbs (22.68 kg)** incur **Additional Handling – Weight** (`$36.00` in Zone 2–4, `$41.00` in Zone 5–8). If both AHS-Dim and AHS-Weight are triggered on the same carton, UPS bills **only the higher single AHS charge**, not both.
5. **Practical Fulfillment Example (家居大件典型触发)**: Standing desks such as `HOME-DESK-140` (`128 cm × 62 cm × 18 cm`, `18.5 kg`) exceed the `122 cm` single-side threshold by `6 cm`, automatically triggering **$24.00** AHS-Dim.

---

## [P14 §3.3] Extended Area & Remote ZIP Surcharge – Alaska / Hawaii / Rural (偏远地区附加费)

1. **Delivery Area Surcharge (DAS) Tiers**:
   - **Standard DAS Residential**: `$5.85` (semi-rural contiguous US ZIPs).
   - **DAS Extended Residential**: `$7.90` (outer rural contiguous US ZIPs).
   - **Remote Area – Alaska / Hawaii (`995xx–999xx`, `967xx–968xx`)**: Applies elevated remote charges due to air/barge linehaul.
2. **Extended Area / Remote ZIP Prefix (`997xx` Fairbanks / Interior Alaska)**: Shipments destined for Alaska ZIP codes starting with **`997`** (including **`99701`**, `99705`, `99709`) are classified as **UPS Extended Area – Remote US** and incur a **$24.50 per package** remote delivery surcharge on top of base Ground rates.
3. **Surcharge Stacking (附加费叠加规则)**: Additional Handling (`$24.00`) and Remote/Extended Area (`$24.50`) surcharges **stack cumulatively**, resulting in **$48.50 in combined surcharges** before base transportation charges (`$20.00` base → `$68.50` total).

---

## [P16 §3.6] Large Package Surcharge vs. Over-Maximum Limits (超大件与拒收红线)

1. **Large Package Surcharge (LPS)**: Distinct from AHS-Dim (`>122 cm`), a package becomes a **Large Package** when `Length + Girth > 130 inches (330 cm)` OR `Length > 96 inches (244 cm)`. LPS carries a **$175.00–$215.00** surcharge and enforces a **90 lb minimum billable weight** (overrides AHS-Dim).
2. **Over-Maximum Limits**: Parcels exceeding `150 lbs (68 kg)` actual weight, `108 inches (274 cm)` length, or `165 inches (419 cm)` length + girth are rejected from UPS Ground parcel network and must route via **LTL Freight** (palletized trucking).

---

## [P19 §4.1] Multi-Parcel Split Shipment Considerations (多仓拆单运费说明)

1. **Minimum Base Charge Penalty**: Every independent carton starts at UPS's 1 lb minimum base rate plus Zone multiplier. Splitting a 2-item order across `US_WEST_LA` (`11 kg` Zone 2 = `$16.50`) and `US_EAST_NJ` (`14 kg` Zone 8 = `$29.80`) results in two separate base charges totaling **$46.30**.
2. **Consolidation Economics**: Consolidating both items into a single `25 kg` carton shipped from `US_EAST_NJ` reduces total UPS Ground cost to **$31.50** (net saving of **$14.80**), while adding only 2 transit days.
3. **Weight Split Ceiling**: Consolidation must NOT push single-carton actual weight above `22.68 kg (50 lbs)` if doing so triggers AHS-Weight (`$36+`) unless the contracted account explicitly waives AHS-Weight up to `35 kg` for `US_EAST_NJ` furniture lines (verified in `tms_carrier_rate`).

---

## [P22 §5.1] Peak Season Demand Surcharges (Q4 旺季附加费说明)

1. **Peak Window**: Late September through mid-January (Black Friday / Cyber Monday / Christmas).
2. **Demand Surcharge – Additional Handling**: During Peak Season, UPS adds an extra **$7.75–$10.00** Demand Surcharge on top of standard AHS-Dim (`$24.00`), pushing oversize penalty above `$31.75` per parcel.
3. **Routing Directive**: During Q4, OMS/TMS must aggressively reroute `122–132 cm` SKUs away from `UPS_GROUND` to `FEDEX_HOME` whenever transit SLA is equal or better.

---

## [P25 §6.2] Lost / Damaged Package Claims & Billing Disputes (理赔与账单争议时效)

1. **Declared Value Baseline**: Standard UPS Ground includes up to **$100.00** carrier liability per package without extra declared value fee.
2. **Filing Windows**: Damage claims must be filed within **60 calendar days** of delivery; lost-package claims within **60 days** of scheduled delivery date; duplicate/erroneous AHS dimension billing disputes must be raised within **180 days** of invoice date with factory box certificate photos.

---

## 文档中文说明（速览与业务对照）

- **这份文档是干什么的**：模拟 **2026 年 UPS 美国本土陆运（Ground）附加费与计费手册**，专门给 AI 智能体做 RAG 原文检索和条款溯源用，防止大模型“靠记忆瞎编附加费”。
- **核心硬性数字与避坑红线**：
  1. **超长附加费（`P14 §3.2`）**：单边长度超过 **122 cm（48 英寸）** 或次长边超 **76 cm**，立刻加收 **$24.00** 超长附加费（AHS-Dim）；咱们的大件升降桌 `HOME-DESK-140` 长 `128 cm`，正好踩雷。
  2. **偏远邮编附加费（`P14 §3.3`）**：发往阿拉斯加 `997xx`（如 `99701`）加收 **$24.50** 偏远费，而且**超长费与偏远费会叠加**（`$20.00` 基础运费 + `$24.00` + `$24.50` = **`$68.50`**）。
  3. **拆单 vs 合并发货（`P19 §4.1`）**：美西发一件 + 美东发一件拆单要 **$46.30**，全改美东合并一单发只要 **$31.50**，立省 **$14.80**。
  4. **干扰条款区分**：文档里刻意加入了“体积重 139 系数”“超大件 LPS > 244cm（`$175+`）”“Q4 旺季附加费”“超重费与超长费不叠加”等真实复杂规则，用来考验 Hybrid RAG 能否在相似条款中精准召回 `P14 §3.2` 和 `P14 §3.3`，而不被相近数字干扰。
- **项目内对应场景**：对应工单 **`#TTS-88312`**（美西发阿拉斯加 `99701` 超长件切 FedEx 省 `$26.30`）与 **`#AMZ-90421`**（美西缺货整单改美东省 `$14.80`），以及 MySQL `tms_carrier_rate` 表。
