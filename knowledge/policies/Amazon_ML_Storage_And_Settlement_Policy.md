# Amazon FBA & Mercado Libre MX Aged Storage, Cubiscan Claim & Settlement Policy

- **Document**: `Amazon_ML_Storage_And_Settlement_Policy.md`
- **Applies To**: US / EU Amazon FBA, 3PL Overseas Warehouses, and Mercado Libre Mexico (MX)

---

## [P4 §1.2] Aged Inventory Surcharge (>180 Days 超龄长期仓储费规则)

1. **181–270 Days Tier**: Units stored in overseas/FBA warehouses for **more than 180 days** incur an escalating monthly Aged Inventory Surcharge on top of base storage fees (`$0.85–$0.92 / CBM / day`), often reaching **$400–$650/month per slow-moving SKU** (e.g., `LAMP-LED-PRO` at `214 days` = `$620/month`, `TENT-CAMP-4P` at `196 days` = `$410/month`).
2. **Liquidation vs. Inter-Warehouse Transfer vs. Disposal Decision Rule**:
   - Prefer **on-site promotional liquidation (e.g., 40% off)** when expected net recovery exceeds 3 months of upcoming storage fees (`LAMP-LED-PRO`: net recovery `$3,870` vs. `$620/month` burn).
   - Prefer **seasonal inter-warehouse transfer** when another region is entering peak demand (`TENT-CAMP-4P`: transfer `DE_HAMBURG` → `US_EAST_NJ` yields `+$1,420` net advantage over disposal).

---

## [P8 §2.3] FBA Cubiscan Dimension Mismeasurement Reimbursement SOP (尺寸误测索赔规则)

1. **Root Cause**: Automated warehouse Cubiscan scans occasionally record loose outer polybags or flaps as inflated dimensions (e.g., `SOFA-PAD-202` actual length `38 cm` mismeasured as `52 cm`), reclassifying a Standard-Size item into Large Bulky/Oversize tier and overcharging FBA fulfillment fees by `$5–$8 per unit`.
2. **Claim Procedure**: Sellers may open a Seller Central re-measurement & reimbursement case within **90 days** of settlement by providing factory carton specs, FNSKU (`X003SOF202`), and affected `settlement_id` / `transaction_id` rows (`-$298.40` overcharge across 46 units).
3. **Replenishment Guardrail (负毛利补货阻断规则)**: Any SKU with verified 30-day **net margin < 0%** or **return rate > 20%** MUST be blocked from automatic replenishment (`NEGATIVE_MARGIN_BLOCKED`) until FBA fee disputes or product quality defects are resolved.

---

## [P12 §3.1] Referral Commission Refund & Mercado Libre MX IVA / FX Reconciliation

1. **Amazon Refund Commission Rule**: When an order is fully refunded (e.g., `#AMZ-89104`), Amazon must return **80% of the original Referral Fee** (retaining only the lesser of `$5.00` or `20%` as refund administration fee). Missing refund commission credits (`-$86.20`) qualify for immediate settlement dispute.
2. **Mercado Libre MX Multi-Currency & IVA Tax**: Mexico marketplace settlements settle in **MXN** with **16% local IVA** withholding (`IVA_TAX`). Daily sales reconciliation converts MXN at the settlement-date FX rate (`fx_rate_to_usd`), isolating FX variance (`FX_DIFF`, e.g., `-$28.20`) from operational gross margin.
3. **Mexico Sea Freight Lead Time**: Ocean freight + Mexico Manzanillo/Lázaro Cárdenas customs clearance averages **42 days** (`MX_CDMX`), requiring safety stock thresholds of at least **21 days** and earlier air-freight bridging for fast-moving 3C SKUs such as `EARBUD-ANC-X1`.
