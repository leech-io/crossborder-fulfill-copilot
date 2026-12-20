# EU Germany Hamburg Warehouse (`DE_HAMBURG`) DHL Parcel, VAT & Customs Policy

- **Document**: `EU_DE_Hamburg_VAT_And_DHL_Rules.md`
- **Effective Date**: 2026-01-01
- **Applies To**: European Fulfillment from `DE_HAMBURG` (Hamburg 3PL Warehouse) covering Germany (`DE`) and EU Pan-European Shipments

---

## [P3 §1.1] DHL Paket Germany Dimension & Sperrgut (Bulky Goods) Rules (德国 DHL 超长/异形费规则)

1. **Standard DHL Paket Limits**: Maximum standard parcel dimensions in Germany are **120 cm × 60 cm × 60 cm** and maximum actual weight **31.5 kg**.
2. **Sperrgut (Bulky / Oversize) Surcharge**: Any parcel exceeding **`120 cm`** on the longest side (up to `200 cm`), exceeding `60 cm` on width or height, or shipped in cylindrical/non-cuboid packaging triggers the **DHL Sperrgut surcharge of €28.90 (~$31.50 USD)** per parcel.
3. **Practical Impact on Outdoor & Furniture SKUs**: Standard camping gear such as `TENT-CAMP-4P` (`68 cm × 24 cm × 24 cm`, `6.2 kg`) fits comfortably inside DHL standard dimensions (`€0` Sperrgut), whereas `HOME-DESK-140` (`128 cm`) triggers Sperrgut in Germany and requires **GLS / DPD EuroBusiness** alternative routing.

---

## [P6 §2.1] Germany 19% VAT, EORI & OSS Tax Compliance (德国 19% 增值税与清关口径)

1. **Import VAT & EORI Requirement**: All ocean/rail replenishments entering Hamburg Port (`DE_HAMBURG`) require a valid EU **EORI number** and German **DE VAT ID (`USt-IdNr`)**. Standard German VAT rate is **19%** (`7%` reduced rate applies only to books/food, never to furniture or consumer electronics).
2. **Marketplace Deemed Supplier (平台代扣代缴)**: For non-EU sellers selling B2C on Amazon DE, Amazon withholds and remits **19% German VAT** directly at checkout (`IVA_TAX / VAT_WITHHELD` in `fin_platform_settlement`), so finance must reconcile **net-of-VAT** settlement proceeds against landed cost to avoid overstating gross margin.
3. **Pan-EU Cross-Border Transfer Warning**: Moving inventory physically from `DE_HAMBURG` to another EU country (e.g., France/Poland FBA) triggers mandatory VAT registration in the destination EU state unless cleared via registered export outside the EU (e.g., seasonal transfer `DE_HAMBURG` → `US_EAST_NJ` under T1/export declaration).

---

## [P9 §3.2] Germany Sea/Rail Lead Time & Seasonal Aged Inventory Rule (德国仓头程与季节品止损)

1. **Replenishment Lead Times**:
   - **Ocean Freight (Shenzhen Yantian → Hamburg)**: **40 calendar days** door-to-warehouse (`sea_lead_days = 40` in `wms_warehouse`), including Suez/Cape routing buffer and Hamburg customs release.
   - **Air Freight Bridge**: **9 calendar days** (`air_lead_days = 9`), reserved strictly for healthy-margin (`net_margin_pct >= 15%`) stockout emergencies.
2. **Seasonal Outdoor Liquidation Window**: Outdoor/camping SKUs in Germany (e.g., `TENT-CAMP-4P`) peak strictly in **April–August**. Inventory remaining unsold past **180 days** into Q4/Winter (`age_days = 196`, daily storage `€0.85/CBM`) should NOT be held through European winter; evaluate **trans-Atlantic transfer to US Spring pre-season (`US_EAST_NJ`)** or **Q4 EU Outlet clearance** whenever net recovery beats 3-month winter storage burn.

---

## 文档中文说明（速览与业务对照）

- **这份文档是干什么的**：模拟 **德国汉堡海外仓（`DE_HAMBURG`）的 DHL 尾程超长规则、德国 19% VAT 税务口径、40 天海运头程及欧洲季节品超龄止损规则**，专门补齐咱们 4 大海外仓中欧洲仓的知识盲区。
- **核心硬性数字与避坑红线**：
  1. **德国 DHL 超长费（`P3 §1.1`）**：标准件上限 **`120 × 60 × 60 cm`、限重 `31.5 kg`**；超 `120 cm` 触发 **Sperrgut 异形附加费 €28.90（约 `$31.50`）**。
  2. **德国 19% VAT 财务核算（`P6 §2.1`）**：亚马逊德国站对非欧盟卖家代扣 19% VAT，算毛利必须按**不含税净回款**核对，否则毛利会虚高 19%。
  3. **季节性超龄库存止损（`P9 §3.2`）**：德国仓海运头程 **40 天**、空运 **9 天**；露营帐篷 `TENT-CAMP-4P` 在德国进入冬季且库龄已达 **196 天**，明确指导优先评估“转运美东备战春季旺季”而非在德国仓白交高额冬季长期仓储费。
- **项目内对应场景**：对应 `wms_warehouse` 表中的 `DE_HAMBURG` 仓、`wms_inventory` 中的 `TENT-CAMP-4P`（库龄 196 天）超龄止损建议。
