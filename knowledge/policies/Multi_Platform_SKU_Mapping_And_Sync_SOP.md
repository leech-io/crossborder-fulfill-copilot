# Multi-Platform Upstream Order Sync, Rate-Limit Backoff & SKU Mapping SOP

- **Document**: `Multi_Platform_SKU_Mapping_And_Sync_SOP.md`
- **Effective Date**: 2026-01-01
- **Applies To**: Upstream Platform Connectors (`AMAZON`, `MERCADO_LIBRE`, `TIKTOK`) and `platform_sku_mapping` Governance

---

## [P2 §1.1] Multi-Platform SKU Mapping Architecture (多平台一货多码映射规范)

1. **The Core Pain Point**: A single physical product stored in overseas warehouses under one **`local_sku`** (e.g., `CHAIR-ERG-09`) is listed simultaneously under completely different platform identifiers across marketplaces:
   - Amazon US: `ASIN` (`B09ERGCH09`) + `MSKU` (`AMZ-US-ERG09`);
   - TikTok Shop US: `TTS-US-ERG09`;
   - Mercado Libre Mexico: `MLM` Item ID (`ML-MX-8821`).
2. **Strict Intercept Rule for `UNMAPPED` SKUs**: When an incoming upstream order contains a `platform_sku` with `mapping_status = 'UNMAPPED'` or `local_sku IS NULL` (e.g., `#ML-88210` with `ML-MX-8821`), OMS MUST **never guess or auto-deduct inventory**. Instead:
   - Lock the order into `status = 'EXCEPTION'`, `exception_type = 'UNMAPPED_SKU'`;
   - Open an exception ticket in `oms_exception_ticket`;
   - Release order allocation only after an authorized operator binds `(platform, marketplace, platform_sku) → local_sku` via `POST /internal/oms/mapping/resolve`.

---

## [P5 §2.1] Amazon SP-API Rate Limits (`HTTP 429`), Token Bucket & Async Reports (亚马逊限流与异步报表)

1. **Strict SP-API Throttling**: Amazon Selling Partner API enforces low restore rates on `getOrders` (`0.0167 req/sec`, burst `20`) and `listFinancialEvents`. Naive polling triggers `HTTP 429 Too Many Requests` (`QuotaExceeded`) and risks temporary IP/App throttling.
2. **Mandatory Connector Resilience Rules**:
   - **Distributed Redis Token Bucket**: All workers share per-seller-account rate quotas in Redis before firing outbound HTTP calls.
   - **Exponential Backoff with Jitter**: On `HTTP 429`, honor `x-amzn-RateLimit-Limit` / `Retry-After` headers and back off (`2s → 4s → 8s`, max 3 retries) while persisting the **`NextToken` pagination cursor** so sync resumes without losing orders.
   - **Async Reports Three-Step Workflow**: Large settlement & FBA inventory pulls MUST use `createReport` → poll `getReport` (`IN_QUEUE` → `IN_PROGRESS` → `DONE`) → download `getReportDocument` instead of synchronous order loops.

---

## [P8 §3.1] Order Sync Guardrails: Pending Orders & Out-of-Order Callbacks (Pending 与乱序防覆盖规则)

1. **Amazon `Pending` Orders Without Shipping Address**: While Amazon is verifying buyer payment (30 minutes to 7 days), orders arrive with `order_status = 'Pending'` and **blank `destination_zip` / address**. OMS MUST NOT allocate warehouse inventory or calculate TMS shipping rates for `Pending` orders lacking `destination_zip` (`#AMZ-90455`).
2. **Idempotent Timestamp Watermark (`platform_updated_at`)**: Upstream webhooks and polling jobs frequently arrive out of order (e.g., an older `Unshipped` poll arriving after a newer `Shipped` webhook). OMS MUST compare `incoming.platform_updated_at > existing.platform_updated_at` (all normalized to **UTC `Instant`**) and silently discard stale payloads (`ordersSkippedOutOfOrder`), preventing state rollback.

---

## [P11 §4.1] Multi-Timezone Normalization & Currency Integrity (时区与多币种标准化)

1. **UTC Internal Storage**: Amazon US (PST/PDT), TikTok Shop US (EST/UTC), Mercado Libre MX (CST Mexico City), and Germany DE (CET/CEST) timestamps MUST all convert to **UTC** upon ingestion (`platform_updated_at`, `settled_at`) before entering MySQL.
2. **Original Currency Preservation**: Never overwrite original platform currency (`MXN`, `EUR`, `USD`). Always persist `(currency, amount_original, fx_rate_to_usd, amount_usd)` in `fin_platform_settlement` so finance can audit exchange rate differences separately.

---

## 文档中文说明（速览与业务对照）

- **这份文档是干什么的**：模拟 **跨境 ERP 上游多平台对接（Amazon SP-API / 美客多 / TikTok Shop）工程避坑与 SKU 映射治理 SOP**，把你前同事提到的跨境实战痛点全部沉淀成可检索的标准规范。
- **核心硬性工程规则**：
  1. **未映射 SKU 强拦截（`P2 §1.1`）**：同一个物理货品在不同平台有不同编码（ASIN/MSKU/MLM），遇到未映射的 `ML-MX-8821` 严禁盲目猜码扣库存，必须进入 `UNMAPPED_SKU` 异常队列，人工绑定后再放行。
  2. **Amazon SP-API 429 限流与异步报表（`P5 §2.1`）**：必须使用 Redis 分布式令牌桶 + 遇 429 指数退避 + `NextToken` 断点续拉 + 异步报表三步曲（`createReport -> IN_PROGRESS -> DONE`）。
  3. **Pending 订单与乱序回调防御（`P8 §3.1`）**：无收件邮编的 `Pending` 订单禁止派仓算运费；任何 `platform_updated_at` 早于本地记录的旧消息一律丢弃，杜绝状态回退。
  4. **UTC 时区与原币种保留（`P11 §4.1`）**：美/墨/德跨时区时间统一转 UTC 存库；财务流水必须同时保留原币种金额与折算汇率。
- **项目内对应场景**：直接对应 `PlatformConnectorServiceImpl.shouldApplyUpstreamUpdate()`、`AmazonSpApiAdapter`、`MercadoLibreAdapter`、`TikTokShopAdapter`、工单 **`#ML-88210`**，以及 `platform_sku_mapping` 表。
