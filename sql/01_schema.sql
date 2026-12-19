-- =============================================================================
-- CrossBorder-Fulfill-Copilot Core Schema (MySQL 8.4, 10 Core Tables)
-- All timestamps stored in UTC; financial & shipping amounts use DECIMAL(12,2)
-- =============================================================================

CREATE DATABASE IF NOT EXISTS crossborder_copilot
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE crossborder_copilot;

-- 1. Upstream Platform SKU Mapping (Amazon ASIN/MSKU/FNSKU, Mercado Libre, TikTok -> Local SKU)
CREATE TABLE IF NOT EXISTS platform_sku_mapping (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  platform VARCHAR(32) NOT NULL COMMENT 'AMAZON / MERCADO_LIBRE / TIKTOK',
  marketplace VARCHAR(16) NOT NULL COMMENT 'US / MX / DE',
  asin VARCHAR(32) DEFAULT NULL,
  msku VARCHAR(64) DEFAULT NULL,
  fnsku VARCHAR(32) DEFAULT NULL,
  platform_sku VARCHAR(64) NOT NULL COMMENT 'Platform-side order item SKU identifier',
  local_sku VARCHAR(64) DEFAULT NULL COMMENT 'Internal canonical warehouse SKU (NULL when UNMAPPED)',
  mapping_status VARCHAR(24) NOT NULL DEFAULT 'MAPPED' COMMENT 'MAPPED / UNMAPPED',
  sync_cursor VARCHAR(128) DEFAULT NULL COMMENT 'NextToken or cursor checkpoint',
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_platform_sku (platform, marketplace, platform_sku),
  KEY idx_local_sku (local_sku),
  KEY idx_mapping_status (mapping_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 2. WMS Overseas Warehouses (US_WEST_LA, US_EAST_NJ, MX_CDMX, DE_HAMBURG)
CREATE TABLE IF NOT EXISTS wms_warehouse (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  warehouse_code VARCHAR(32) NOT NULL,
  name VARCHAR(64) NOT NULL,
  region VARCHAR(32) NOT NULL COMMENT 'US_WEST / US_EAST / LATAM_MX / EU_DE',
  country VARCHAR(8) NOT NULL COMMENT 'US / MX / DE',
  daily_storage_rate_cbm DECIMAL(10,4) NOT NULL DEFAULT 0.8500,
  sea_lead_days INT NOT NULL DEFAULT 35,
  air_lead_days INT NOT NULL DEFAULT 7,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_warehouse_code (warehouse_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 3. OMS Orders (with optimistic lock version & platform_updated_at out-of-order protection)
CREATE TABLE IF NOT EXISTS oms_order (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  order_no VARCHAR(48) NOT NULL,
  platform VARCHAR(32) NOT NULL COMMENT 'AMAZON / MERCADO_LIBRE / TIKTOK',
  marketplace VARCHAR(16) NOT NULL COMMENT 'US / MX / DE',
  platform_order_id VARCHAR(64) NOT NULL,
  platform_updated_at TIMESTAMP NOT NULL COMMENT 'UTC timestamp from upstream platform for idempotent upsert',
  dest_country VARCHAR(8) NOT NULL,
  dest_zip VARCHAR(24) DEFAULT NULL COMMENT 'NULL allowed only while Pending',
  dest_zone VARCHAR(32) NOT NULL DEFAULT 'US_WEST',
  assigned_warehouse_id BIGINT UNSIGNED DEFAULT NULL,
  carrier_code VARCHAR(32) DEFAULT NULL COMMENT 'UPS_GROUND / FEDEX_HOME / USPS_GROUND / ML_FULL',
  shipping_fee_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  order_amount_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / EXCEPTION / ALLOCATED / SHIPPED',
  exception_type VARCHAR(32) DEFAULT NULL COMMENT 'STOCKOUT / SURCHARGE / UNMAPPED_SKU / NULL',
  version INT NOT NULL DEFAULT 0 COMMENT 'Optimistic lock version',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_no (order_no),
  UNIQUE KEY uk_platform_order (platform, platform_order_id),
  KEY idx_order_status (status, exception_type),
  KEY idx_order_wh (assigned_warehouse_id),
  CONSTRAINT fk_order_warehouse FOREIGN KEY (assigned_warehouse_id) REFERENCES wms_warehouse (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 4. OMS Order Line Items
CREATE TABLE IF NOT EXISTS oms_order_item (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  order_id BIGINT UNSIGNED NOT NULL,
  local_sku VARCHAR(64) DEFAULT NULL,
  platform_sku VARCHAR(64) NOT NULL,
  qty INT NOT NULL,
  weight_kg DECIMAL(10,3) NOT NULL DEFAULT 0.500,
  length_cm DECIMAL(10,2) NOT NULL DEFAULT 20.00,
  width_cm DECIMAL(10,2) NOT NULL DEFAULT 15.00,
  height_cm DECIMAL(10,2) NOT NULL DEFAULT 10.00,
  unit_price_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  unit_cost_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  PRIMARY KEY (id),
  KEY idx_item_order (order_id),
  KEY idx_item_local_sku (local_sku),
  CONSTRAINT fk_item_order FOREIGN KEY (order_id) REFERENCES oms_order (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 5. OMS Exception & HITL Approval Tickets (links business ticket to LangGraph thread_id & idempotency_key)
CREATE TABLE IF NOT EXISTS oms_exception_ticket (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  ticket_no VARCHAR(48) NOT NULL,
  order_no VARCHAR(48) DEFAULT NULL,
  platform VARCHAR(32) NOT NULL,
  ticket_type VARCHAR(32) NOT NULL COMMENT 'STOCKOUT / SURCHARGE / UNMAPPED_SKU / RECONCILIATION / INVENTORY_SCAN',
  title VARCHAR(160) NOT NULL,
  summary VARCHAR(255) NOT NULL,
  thread_id VARCHAR(64) DEFAULT NULL COMMENT 'LangGraph Redis Checkpointer thread_id',
  diagnosis_summary TEXT DEFAULT NULL,
  recommended_action_json JSON DEFAULT NULL,
  estimated_saving_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  approval_status VARCHAR(24) NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN / WAITING_APPROVAL / APPROVED / REJECTED / EXECUTED',
  idempotency_key VARCHAR(64) DEFAULT NULL,
  approved_by VARCHAR(64) DEFAULT NULL,
  resolved_ms INT DEFAULT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ticket_no (ticket_no),
  UNIQUE KEY uk_ticket_idem (idempotency_key),
  KEY idx_ticket_status (approval_status, ticket_type),
  KEY idx_ticket_order (order_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 6. WMS Multi-Warehouse Inventory Snapshots
CREATE TABLE IF NOT EXISTS wms_inventory (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  warehouse_id BIGINT UNSIGNED NOT NULL,
  local_sku VARCHAR(64) NOT NULL,
  sku_name VARCHAR(128) NOT NULL,
  category VARCHAR(32) NOT NULL COMMENT 'ELECTRONICS / FURNITURE / OUTDOOR',
  available_qty INT NOT NULL DEFAULT 0,
  reserved_qty INT NOT NULL DEFAULT 0,
  in_transit_qty INT NOT NULL DEFAULT 0,
  avg_daily_sales DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  age_days INT NOT NULL DEFAULT 30,
  safety_stock_days INT NOT NULL DEFAULT 14,
  unit_cost_usd DECIMAL(12,2) NOT NULL DEFAULT 10.00,
  unit_cbm DECIMAL(10,4) NOT NULL DEFAULT 0.0200,
  version INT NOT NULL DEFAULT 0,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_wh_sku (warehouse_id, local_sku),
  KEY idx_inv_sku (local_sku),
  KEY idx_inv_risk (age_days, available_qty),
  CONSTRAINT fk_inv_warehouse FOREIGN KEY (warehouse_id) REFERENCES wms_warehouse (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 7. WMS Replenishment & Overaged Liquidation Plans (coupled with 30-day financial net margin)
CREATE TABLE IF NOT EXISTS wms_replenishment_plan (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  warehouse_id BIGINT UNSIGNED NOT NULL,
  local_sku VARCHAR(64) NOT NULL,
  risk_level VARCHAR(32) NOT NULL COMMENT 'STOCKOUT_HIGH / NEGATIVE_MARGIN_BLOCKED / OVERAGED / HEALTHY',
  days_of_supply DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  net_margin_pct DECIMAL(6,2) NOT NULL DEFAULT 0.00,
  return_rate_pct DECIMAL(6,2) NOT NULL DEFAULT 0.00,
  suggested_air_qty INT NOT NULL DEFAULT 0,
  suggested_sea_qty INT NOT NULL DEFAULT 0,
  est_cost_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  est_saving_or_loss_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  rationale VARCHAR(255) NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / BLOCKED / EMAILED / APPROVED',
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_plan_wh_sku (warehouse_id, local_sku),
  KEY idx_plan_risk (risk_level),
  CONSTRAINT fk_plan_warehouse FOREIGN KEY (warehouse_id) REFERENCES wms_warehouse (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 8. TMS Carrier Rate & Surcharge Rules Table (Deterministic Shipping Calculator)
CREATE TABLE IF NOT EXISTS tms_carrier_rate (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  carrier_code VARCHAR(32) NOT NULL COMMENT 'UPS_GROUND / FEDEX_HOME / USPS_GROUND',
  origin_warehouse_code VARCHAR(32) NOT NULL,
  dest_zone VARCHAR(32) NOT NULL COMMENT 'US_WEST / US_EAST / US_REMOTE_AK / MX_METRO / EU_DE',
  weight_min_kg DECIMAL(10,3) NOT NULL DEFAULT 0.000,
  weight_max_kg DECIMAL(10,3) NOT NULL DEFAULT 50.000,
  base_fee_usd DECIMAL(12,2) NOT NULL,
  max_length_cm DECIMAL(10,2) NOT NULL DEFAULT 122.00 COMMENT 'Longest side threshold before oversize surcharge',
  oversize_surcharge_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  remote_zip_prefix VARCHAR(16) DEFAULT NULL COMMENT 'ZIP prefix triggering remote surcharge, e.g. 997',
  remote_surcharge_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  transit_days INT NOT NULL DEFAULT 4,
  PRIMARY KEY (id),
  KEY idx_rate_lookup (carrier_code, origin_warehouse_code, dest_zone)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 9. FIN Platform T+14 Settlement & Reconciliation Ledger
CREATE TABLE IF NOT EXISTS fin_platform_settlement (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  settlement_id VARCHAR(48) NOT NULL,
  transaction_id VARCHAR(64) NOT NULL,
  platform VARCHAR(32) NOT NULL COMMENT 'AMAZON / MERCADO_LIBRE / TIKTOK',
  marketplace VARCHAR(16) NOT NULL COMMENT 'US / MX / DE',
  order_no VARCHAR(48) DEFAULT NULL,
  local_sku VARCHAR(64) NOT NULL,
  fee_type VARCHAR(32) NOT NULL COMMENT 'PRINCIPAL / COMMISSION / FBA_FEE / REFUND / REFUND_COMMISSION / STORAGE_FEE / AD_SPEND / FX_DIFF / IVA_TAX',
  currency VARCHAR(8) NOT NULL DEFAULT 'USD',
  amount_original DECIMAL(12,2) NOT NULL,
  fx_rate_to_usd DECIMAL(10,6) NOT NULL DEFAULT 1.000000,
  amount_usd DECIMAL(12,2) NOT NULL,
  expected_usd DECIMAL(12,2) NOT NULL,
  variance_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  reconcile_status VARCHAR(24) NOT NULL DEFAULT 'MATCHED' COMMENT 'MATCHED / VARIANCE_OPEN / CLAIM_DRAFTED',
  variance_reason VARCHAR(255) DEFAULT NULL,
  settled_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_settlement_tx_fee (settlement_id, transaction_id, fee_type),
  KEY idx_fin_order (order_no),
  KEY idx_fin_sku (local_sku, fee_type),
  KEY idx_fin_status (reconcile_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 10. AI Agent Full-Chain Observability & Audit Trace
CREATE TABLE IF NOT EXISTS ai_agent_trace (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  trace_id VARCHAR(64) NOT NULL,
  thread_id VARCHAR(64) NOT NULL,
  ticket_no VARCHAR(48) DEFAULT NULL,
  agent_node VARCHAR(64) NOT NULL,
  model_used VARCHAR(64) NOT NULL,
  fallback_triggered TINYINT(1) NOT NULL DEFAULT 0,
  tool_calls_json JSON DEFAULT NULL,
  sql_executed TEXT DEFAULT NULL,
  sql_ast_passed TINYINT(1) DEFAULT NULL,
  rag_citations_json JSON DEFAULT NULL,
  prompt_tokens INT NOT NULL DEFAULT 0,
  completion_tokens INT NOT NULL DEFAULT 0,
  cost_usd DECIMAL(10,6) NOT NULL DEFAULT 0.000000,
  latency_ms INT NOT NULL DEFAULT 0,
  status VARCHAR(24) NOT NULL DEFAULT 'OK' COMMENT 'OK / FALLBACK / BLOCKED / ERROR',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_trace_id (trace_id),
  KEY idx_trace_thread (thread_id),
  KEY idx_trace_ticket (ticket_no),
  KEY idx_trace_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
