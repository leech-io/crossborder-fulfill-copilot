# USPS Ground Advantage 2026 Non-Standard Length & Cubic Policy

- **Document**: `USPS_Ground_Oversize_Policy.md`
- **Effective Date**: 2026-01-01
- **Applies To**: US Domestic Light/Medium Parcels, PO Box, APO/FPO, and Remote US Territories
- **Carrier Code**: `USPS_GROUND`

---

## [P3 §1.1] USPS Ground Advantage Service Positioning & Weight Ceiling (渠道定位与限重)

1. **Maximum Weight**: USPS Ground Advantage accepts domestic parcels up to **70 lbs (31.75 kg)**; parcels above `31.75 kg` are automatically ineligible and must route via `UPS_GROUND` or `FEDEX_HOME`.
2. **Unique Last-Mile Coverage**: USPS is the **only** domestic carrier permitted to deliver directly to **PO Boxes**, **US Military APO/FPO/DPO**, and **Puerto Rico / Guam / USVI** without commercial brokerage surcharges.
3. **Lightweight Sweet Spot (轻小件绝对优势)**: For small electronics and accessories under **1 lb (0.45 kg)** or under **0.5 cubic feet** (e.g., `EARBUD-ANC-X1`, `CHARGER-GAN-65W`), USPS Ground Advantage Cubic pricing is `25%–40%` cheaper than UPS/FedEx minimum base rates.

---

## [P6 §1.4] Non-Standard Length & Volume Surcharges (>105 cm / 41 inch)

1. **Tier 1 Non-Standard Length (>22 inches / 56 cm)**: Parcels with longest side between `22 inches (56 cm)` and `30 inches (76 cm)` incur a **$4.00** Non-Standard Length fee.
2. **Tier 2 Non-Standard Length (>30 inches / 76 cm to 41 inches / 105 cm)**: Parcels between `76 cm` and `105 cm` incur a **$7.00** Non-Standard Length fee (published commercial tier) when volume is below 2 cubic feet.
3. **Oversize Non-Standard Length Surcharge (>105 cm / 41 inches)**: USPS Ground Advantage imposes an **$18.00 Non-Standard Length Fee** on any parcel whose longest side exceeds **105 cm (41 inches)**.
4. **Alaska Quote Example (`HOME-DESK-140`)**: For `US_WEST_LA` → `US_REMOTE_AK` (`99701`), an `18.5 kg`, `128 cm` parcel incurs `$41.80` base postage + `$18.00` non-standard length fee = **$59.80 total** with **5 business days** transit time.
5. **Competitive Comparison**: While `$8.70` cheaper than UPS Ground (`$68.50`), USPS remains **$17.60 more expensive** and **1 business day slower** than FedEx Home Delivery (`$42.20`) for parcels in the `122–132 cm` length band.

---

## [P9 §2.2] Dimensional Weight & Non-Standard Cube (>2 Cubic Feet) (体积重与超体积费)

1. **USPS DIM Divisor**: Applies to parcels exceeding **1 cubic foot (1,728 cubic inches)** using a divisor of **166** (more forgiving than UPS's published 139 divisor).
2. **Non-Standard Volume (>2 Cubic Feet)**: Parcels exceeding **2 cubic feet (3,456 cubic inches / ~0.0566 CBM)** incur an additional **$18.00** Non-Standard Volume surcharge, which **stacks** with Non-Standard Length fees unless capped under contracted eVS agreements.
3. **Balloon / Oversize Tier (>108 inches L+G)**: Parcels with `Length + Girth` between `108 inches` and `130 inches` are charged at the **USPS Oversize flat rate** (equivalent to 70 lb Zone rate), making USPS economically non-viable for large furniture.

---

## [P12 §3.1] Remote ZIP Waiver & Automated Package Verification (APV 补扣机制)

1. **No Remote ZIP Surcharge**: USPS does **not** assess separate Residential or Alaska/Hawaii Remote Area surcharges (`$0.00`), because universal service obligations are built into USPS Zone 7–8 base tables.
2. **Automated Package Verification (APV) Back-Billing**: USPS sorting hubs automatically scan parcel weight and dimensions; under-declared dimensions result in retroactive postage adjustments debited directly from the seller's postage account within 7–14 days without prior appeal.

---

## 文档中文说明（速览与业务对照）

- **这份文档是干什么的**：模拟 **2026 年美国邮政 USPS Ground Advantage 计费与非标长度规则**，作为三方比价（UPS / FedEx / USPS）中的第三参考渠道。
- **核心硬性数字与适用场景**：
  1. **超长门槛最低（`P6 §1.4`）**：USPS 单边超过 **105 cm（41 英寸）** 就加收 **$18.00** 非标长度费。因此 `HOME-DESK-140`（`128 cm`）走 USPS 总价 **`$59.80`（5 工作日）**，虽然比 UPS（`$68.50`）便宜，但比 FedEx（`$42.20`，4 工作日）仍贵 **`$17.60`** 且慢 1 天。
  2. **真正适合 USPS 的场景（`P3 §1.1` & `P12 §3.1`）**：轻小件（如蓝牙耳机 `EARBUD-ANC-X1`、氮化镓充电头）、PO Box 信箱地址、军邮 APO/FPO 以及偏远领地（无单独住宅费与偏远费）。
  3. **风险提示**：限重 `31.75 kg`，且 USPS 有自动扫描补扣机制（APV），报小尺寸会被事后自动扣款。
- **项目内对应场景**：对应 TMS 比价接口 `/internal/tms/rates/compare` 返回的三渠道报价中的 `USPS_GROUND`，以及 `tms_carrier_rate` 表。
