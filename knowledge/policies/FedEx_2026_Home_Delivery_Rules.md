# FedEx 2026 Home Delivery & Ground Dimension Policy

- **Document**: `FedEx_2026_Home_Delivery_Rules.md`
- **Effective Date**: 2026-01-01
- **Applies To**: US Domestic Residential / Home Delivery from `US_WEST_LA` and `US_EAST_NJ`
- **Carrier Code**: `FEDEX_HOME`

---

## [P3 §1.1] FedEx Home Delivery vs. FedEx Ground Service Scope (住宅与商业渠道区分)

1. **Residential Specialization**: `FedEx Home Delivery` is dedicated to US residential addresses (B2C e-commerce orders from Amazon FBM, TikTok Shop, and independent Shopify stores), operating **7 days a week** including Saturday and Sunday delivery at no extra weekend residential fee in major metro ZIPs.
2. **Commercial Alternative (`FedEx Ground`)**: Ships strictly Monday–Friday to business addresses (`weight up to 150 lbs`). Routing a B2C residential order onto standard commercial `FedEx Ground` triggers automatic reclassification plus a **$5.95** Residential Delivery Charge.
3. **Max Weight Limit for Home Delivery**: Standard `FedEx Home Delivery` supports packages up to **150 lbs (68 kg)** (expanded from legacy 70 lbs cap), making it fully compatible with standing desks and ergonomic chairs.

---

## [P9 §2.1] Dimension Threshold Advantage for Mid-Oversize Furniture (单边长度宽松阈值)

1. **Contracted Cross-Border Tier (大件协议价单边阈值)**: Under the 2026 Cross-Border Seller Home Delivery contract, Additional Handling – Dimensions applies only when the longest side exceeds **52 inches (132 cm)**, incurring **$18.00**.
2. **Exemption for 122–132 cm Parcels (122–132cm 免超长费区间)**: Packages with longest side between **122 cm and 132 cm** (such as `HOME-DESK-140` at **`128 cm`**) are **exempt from FedEx Additional Handling oversize fees** (`$0.00` surcharge), whereas UPS charges `$24.00` above `122 cm`.
3. **Second-Longest Side & Length + Girth Limits**: Standard Additional Handling (`$18.00`) triggers if the second-longest side exceeds **30 inches (76 cm)** OR `Length + Girth` exceeds **105 inches (266.7 cm)**. Under Cross-Border Furniture Rider §2.1(c), flat-pack desk cartons with height `<= 20 cm` and longest side `<= 132 cm` (such as `HOME-DESK-140` at `128 × 62 × 18 cm`, `L+G = 288 cm`) receive an explicit `L+G` waiver up to **115 inches (292 cm)**.
4. **Weight Threshold**: Packages exceeding **50 lbs (22.68 kg)** actual weight trigger Additional Handling – Weight (`$34.50`), so ergonomic chairs (`11–14 kg`) and standing desks (`18.5 kg`) stay cleanly below the weight threshold.

---

## [P11 §2.4] Alaska Remote ZIP Delivery Waiver Tier (`99701` 偏远附加费政策)

1. **Contracted All-In Alaska Rate**: For contracted cross-border accounts shipping from `US_WEST_LA`, FedEx Home Delivery applies an all-in residential base rate of **$42.20** for `10–30 kg` shipments to `US_REMOTE_AK` (`99701` Fairbanks, `99501` Anchorage) with **$0.00 separate remote ZIP surcharge** and **4 business days** estimated transit time.
2. **Direct Savings vs. UPS Ground**: Compared with UPS Ground (`$68.50` including `$48.50` stacked surcharges), rerouting `128 cm` `18.5 kg` orders to `FEDEX_HOME` saves **$26.30 per order (38.4% reduction)** with identical 4-day transit SLA.
3. **Non-Waived Ultra-Remote Exception**: Bush Alaska ZIP codes accessible only by air-taxi (e.g., `996xx` outer Aleutians, `99723` Utqiaġvik) remain outside the contracted waiver and incur **$38.00** FedEx Alaska Remote surcharge — OMS must verify the ZIP prefix against `tms_carrier_rate` before quoting.

---

## [P15 §3.2] FedEx Oversize Charge & Unauthorized Package Penalties (超大件与禁运罚金)

1. **FedEx Oversize Charge**: Triggered when `Length > 96 inches (244 cm)` OR `Length + Girth > 130 inches (330 cm)`. Incurs **$185.00** (Zone 2–8 residential) and sets minimum billable weight to **90 lbs**.
2. **Unauthorized Package Fee**: Parcels exceeding `108 inches` length, `165 inches` L+G, or `150 lbs` weight incur a **$1,150.00** penalty if inducted into the parcel stream; warehouse WMS must hard-block label printing above these physical bounds.

---

## [P18 §4.1] Signature Options & Proof of Delivery (签收服务与防掉包)

1. **Photo Proof of Delivery (PPOD)**: Included free on all FedEx Home Delivery shipments; timestamped doorstep photo is downloadable via tracking API to contest Amazon A-to-Z or TikTok "Item Not Received" (INR) chargebacks.
2. **Direct Signature Required (DSR)**: Recommended for orders above **$250.00** (`$6.85` optional fee). For standing desks (`$299.00`) shipped to multi-unit apartments, DSR reduces INR dispute loss rate by 64%.

---

## [P21 §5.3] Delivery Performance & Money-Back Guarantee (时效保障与理赔)

1. **Transit Commitment**: `US_WEST_LA` to West Coast (Zone 2–3): `1–2 business days`; to Alaska (`99701`): `4 business days`; coast-to-coast (`US_WEST_LA` → Zone 8): `4–5 business days`.
2. **Claim Deadline**: Damaged or missing content claims must be filed within **60 calendar days** of delivery; concealed damage requires reporting within **21 calendar days**.

---

## 文档中文说明（速览与业务对照）

- **这份文档是干什么的**：模拟 **2026 年 FedEx Home Delivery（美国住宅专线大件协议）规则手册**，用来和 UPS / USPS 做“多承运商比价与超长件避坑”对照。
- **核心硬性数字与优势条款**：
  1. **122–132 cm 黄金免超长费区间（`P9 §2.1`）**：咱们协议账号的 FedEx 超长门槛放宽到了 **132 cm（52 英寸）**（UPS 是 122 cm）。像 `HOME-DESK-140`（`128 cm`）走 UPS 罚 `$24`，走 FedEx **免超长费（`$0`）**！
  2. **阿拉斯加 `99701` 一口价免偏远费（`P11 §2.4`）**：从美西洛杉矶仓发 `99701`（`10–30 kg`），协议一口价 **`$42.20`**，不单独叠加偏远费，时效同样是 **4 个工作日**，比 UPS（`$68.50`）单票立省 **`$26.30`（降幅 38.4%）**。
  3. **高价值防掉包与边界条款**：补充了免费门口拍照签收（PPOD，用于对抗 TikTok/Amazon 未收到货申诉）、超 244 cm 超大件 `$185`、以及极偏远航空邮编（如 `99723`）不免偏远费等边界细节。
- **项目内对应场景**：对应 **`#TTS-88312`** 推荐改派渠道 `FEDEX_HOME`，以及 Java `TmsRateEngineServiceImpl` 比价引擎和 `tms_carrier_rate` 表。
