-- =============================================================================
-- CrossBorder-Fulfill-Copilot Core Schema (MySQL 8.4, 10 Core Tables)
-- All timestamps stored in UTC; financial & shipping amounts use DECIMAL(12,2)
-- Every table and every column includes Chinese COMMENT metadata for DBA & Text-to-SQL
-- =============================================================================

SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS crossborder_copilot
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE crossborder_copilot;

-- 1. Upstream Platform SKU Mapping
CREATE TABLE IF NOT EXISTS platform_sku_mapping (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  platform VARCHAR(32) NOT NULL COMMENT '上游电商平台：AMAZON / MERCADO_LIBRE / TIKTOK',
  marketplace VARCHAR(16) NOT NULL COMMENT '销售站点国家码：US / MX / DE',
  asin VARCHAR(32) DEFAULT NULL COMMENT '亚马逊商品标准识别号（10位ASIN，非亚马逊平台为空）',
  msku VARCHAR(64) DEFAULT NULL COMMENT '卖家店铺自定义SKU（Seller SKU / MSKU）',
  fnsku VARCHAR(32) DEFAULT NULL COMMENT '亚马逊FBA仓库条码（X00开头，用于区分货主）',
  platform_sku VARCHAR(64) NOT NULL COMMENT '平台订单接口实际回传的商品SKU编码',
  local_sku VARCHAR(64) DEFAULT NULL COMMENT '公司内部唯一标准SKU（未映射时为NULL）',
  mapping_status VARCHAR(24) NOT NULL DEFAULT 'MAPPED' COMMENT '映射状态：MAPPED已映射 / UNMAPPED未映射',
  sync_cursor VARCHAR(128) DEFAULT NULL COMMENT '上游平台拉单断点游标（如Amazon NextToken）',
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间（UTC）',
  PRIMARY KEY (id),
  UNIQUE KEY uk_platform_sku (platform, marketplace, platform_sku),
  KEY idx_local_sku (local_sku),
  KEY idx_mapping_status (mapping_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='上游多平台商品编码映射表（ASIN/MSKU/FNSKU ↔ 本地SKU）';

-- 2. WMS Overseas Warehouses
CREATE TABLE IF NOT EXISTS wms_warehouse (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '仓库主键ID',
  warehouse_code VARCHAR(32) NOT NULL COMMENT '仓库唯一编码：US_WEST_LA / US_EAST_NJ / MX_CDMX / DE_HAMBURG',
  name VARCHAR(64) NOT NULL COMMENT '海外仓中文名称',
  region VARCHAR(32) NOT NULL COMMENT '所属物流大区：US_WEST / US_EAST / LATAM_MX / EU_DE',
  country VARCHAR(8) NOT NULL COMMENT '所在国家二字码：US / MX / DE',
  daily_storage_rate_cbm DECIMAL(10,4) NOT NULL DEFAULT 0.8500 COMMENT '日仓储费率（美元/立方米/天）',
  sea_lead_days INT NOT NULL DEFAULT 35 COMMENT '海运头程+清关入库平均周期（天）',
  air_lead_days INT NOT NULL DEFAULT 7 COMMENT '空运头程+清关入库平均周期（天）',
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT '仓库状态：ACTIVE启用 / INACTIVE停用',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  PRIMARY KEY (id),
  UNIQUE KEY uk_warehouse_code (warehouse_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='海外仓基础信息表';

-- 3. OMS Orders
CREATE TABLE IF NOT EXISTS oms_order (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '订单主键ID',
  order_no VARCHAR(48) NOT NULL COMMENT '系统内部唯一订单号（如AMZ-90421）',
  platform VARCHAR(32) NOT NULL COMMENT '来源平台：AMAZON / MERCADO_LIBRE / TIKTOK',
  marketplace VARCHAR(16) NOT NULL COMMENT '销售站点：US / MX / DE',
  platform_order_id VARCHAR(64) NOT NULL COMMENT '上游平台原始订单号',
  platform_updated_at TIMESTAMP NOT NULL COMMENT '上游平台最后更新时间（UTC，用于幂等更新防乱序覆盖）',
  dest_country VARCHAR(8) NOT NULL COMMENT '收件目的国二字码',
  dest_zip VARCHAR(24) DEFAULT NULL COMMENT '收件邮编（亚马逊Pending未扣款订单允许为空）',
  dest_zone VARCHAR(32) NOT NULL DEFAULT 'US_WEST' COMMENT '尾程物流计费分区（如US_WEST / US_REMOTE_AK / MX_METRO）',
  assigned_warehouse_id BIGINT UNSIGNED DEFAULT NULL COMMENT '当前分配发货的海外仓ID（关联wms_warehouse.id）',
  carrier_code VARCHAR(32) DEFAULT NULL COMMENT '当前分配承运商渠道：UPS_GROUND / FEDEX_HOME / USPS_GROUND / ML_FULL',
  shipping_fee_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '核定尾程运费（美元，含附加费）',
  order_amount_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '订单实付总金额（折合美元）',
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '订单状态机：PENDING待支付 / EXCEPTION异常拦截 / ALLOCATED已分配 / SHIPPED已发货',
  exception_type VARCHAR(32) DEFAULT NULL COMMENT '异常拦截类型：OUT_OF_STOCK缺货 / SURCHARGE附加费超阈 / UNMAPPED_SKU未映射',
  version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号（并发改仓防覆盖）',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（UTC）',
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间（UTC）',
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_no (order_no),
  UNIQUE KEY uk_platform_order (platform, platform_order_id),
  KEY idx_order_status (status, exception_type),
  KEY idx_order_wh (assigned_warehouse_id),
  CONSTRAINT fk_order_warehouse FOREIGN KEY (assigned_warehouse_id) REFERENCES wms_warehouse (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='OMS履约订单主表';

-- 4. OMS Order Line Items
CREATE TABLE IF NOT EXISTS oms_order_item (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '订单明细主键ID',
  order_id BIGINT UNSIGNED NOT NULL COMMENT '关联订单主表ID（oms_order.id）',
  local_sku VARCHAR(64) DEFAULT NULL COMMENT '映射后的本地标准SKU（未映射时为NULL）',
  platform_sku VARCHAR(64) NOT NULL COMMENT '平台原始商品SKU编码',
  qty INT NOT NULL COMMENT '购买数量（件）',
  weight_kg DECIMAL(10,3) NOT NULL DEFAULT 0.500 COMMENT '单件包装毛重（千克）',
  length_cm DECIMAL(10,2) NOT NULL DEFAULT 20.00 COMMENT '包装长度（厘米，用于超长附加费判断）',
  width_cm DECIMAL(10,2) NOT NULL DEFAULT 15.00 COMMENT '包装宽度（厘米）',
  height_cm DECIMAL(10,2) NOT NULL DEFAULT 10.00 COMMENT '包装高度（厘米）',
  unit_price_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '商品销售单价（美元）',
  unit_cost_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '商品采购+头程单件成本（美元）',
  PRIMARY KEY (id),
  KEY idx_item_order (order_id),
  KEY idx_item_local_sku (local_sku),
  CONSTRAINT fk_item_order FOREIGN KEY (order_id) REFERENCES oms_order (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='OMS订单商品明细与尺寸重量表';

-- 5. OMS Exception & HITL Approval Tickets
CREATE TABLE IF NOT EXISTS oms_exception_ticket (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '工单主键ID',
  ticket_no VARCHAR(48) NOT NULL COMMENT '异常工单唯一编号（如AMZ-90421 / FIN-2026W49）',
  order_no VARCHAR(48) DEFAULT NULL COMMENT '关联订单号（非单笔订单级巡检/对账工单可为空）',
  platform VARCHAR(32) NOT NULL COMMENT '涉及平台：AMAZON / MERCADO_LIBRE / TIKTOK / ALL',
  ticket_type VARCHAR(32) NOT NULL COMMENT '工单类型：OUT_OF_STOCK缺货 / SURCHARGE附加费 / UNMAPPED_SKU未映射 / RECONCILIATION对账 / INVENTORY_SCAN巡检',
  title VARCHAR(160) NOT NULL COMMENT '工单列表展示标题',
  summary VARCHAR(255) NOT NULL COMMENT '工单核心异常摘要说明',
  thread_id VARCHAR(64) DEFAULT NULL COMMENT '关联LangGraph Redis Checkpointer会话线程ID',
  diagnosis_summary TEXT DEFAULT NULL COMMENT 'AI智能体生成的完整诊断结论摘要',
  recommended_action_json JSON DEFAULT NULL COMMENT 'AI推荐执行方案JSON（目标仓、目标渠道、预计运费等）',
  estimated_saving_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '预计节省运费/止损/可索赔金额（美元）',
  approval_status VARCHAR(24) NOT NULL DEFAULT 'OPEN' COMMENT '审批状态：OPEN待诊断 / WAITING_APPROVAL待人工审批 / APPROVED已批准 / REJECTED已驳回 / EXECUTED已执行',
  idempotency_key VARCHAR(64) DEFAULT NULL COMMENT '审批执行幂等令牌（防止重复改仓扣库）',
  approved_by VARCHAR(64) DEFAULT NULL COMMENT '审批操作人标识',
  resolved_ms INT DEFAULT NULL COMMENT 'AI端到端诊断耗时（毫秒）',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '工单创建时间（UTC）',
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '工单最后更新时间（UTC）',
  PRIMARY KEY (id),
  UNIQUE KEY uk_ticket_no (ticket_no),
  UNIQUE KEY uk_ticket_idem (idempotency_key),
  KEY idx_ticket_status (approval_status, ticket_type),
  KEY idx_ticket_order (order_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='OMS异常工单与HITL人工审批记录表';

-- 6. WMS Multi-Warehouse Inventory Snapshots
CREATE TABLE IF NOT EXISTS wms_inventory (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '库存记录主键ID',
  warehouse_id BIGINT UNSIGNED NOT NULL COMMENT '所属海外仓ID（关联wms_warehouse.id）',
  local_sku VARCHAR(64) NOT NULL COMMENT '公司内部唯一标准SKU',
  sku_name VARCHAR(128) NOT NULL COMMENT '商品中文品名',
  category VARCHAR(32) NOT NULL COMMENT '商品大类：ELECTRONICS 3C电子 / FURNITURE 家居大件 / OUTDOOR 户外',
  available_qty INT NOT NULL DEFAULT 0 COMMENT '当前可用现货库存（件）',
  reserved_qty INT NOT NULL DEFAULT 0 COMMENT '已分配给未发订单的预占库存（件）',
  in_transit_qty INT NOT NULL DEFAULT 0 COMMENT '海运/空运在途库存（件）',
  avg_daily_sales DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '近30天日均销量（件/天）',
  age_days INT NOT NULL DEFAULT 30 COMMENT '当前批次平均库龄（天，>180天触发超龄预警）',
  safety_stock_days INT NOT NULL DEFAULT 14 COMMENT '目标安全库存天数（天）',
  unit_cost_usd DECIMAL(12,2) NOT NULL DEFAULT 10.00 COMMENT '单件采购+头程成本（美元）',
  unit_cbm DECIMAL(10,4) NOT NULL DEFAULT 0.0200 COMMENT '单件体积（立方米，用于仓储费核算）',
  version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号（并发预占防超卖）',
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '库存快照更新时间（UTC）',
  PRIMARY KEY (id),
  UNIQUE KEY uk_wh_sku (warehouse_id, local_sku),
  KEY idx_inv_sku (local_sku),
  KEY idx_inv_risk (age_days, available_qty),
  CONSTRAINT fk_inv_warehouse FOREIGN KEY (warehouse_id) REFERENCES wms_warehouse (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='WMS海外仓实时库存与库龄快照表';

-- 7. WMS Replenishment & Overaged Liquidation Plans
CREATE TABLE IF NOT EXISTS wms_replenishment_plan (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '补货计划主键ID',
  warehouse_id BIGINT UNSIGNED NOT NULL COMMENT '目标海外仓ID（关联wms_warehouse.id）',
  local_sku VARCHAR(64) NOT NULL COMMENT '公司内部唯一标准SKU',
  risk_level VARCHAR(32) NOT NULL COMMENT '库存风险等级：OUT_OF_STOCK_HIGH高危断货 / NEGATIVE_MARGIN_BLOCKED负毛利拦截 / AGED超龄滞销 / HEALTHY健康',
  days_of_supply DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '当前可售天数（可用库存÷日均销量）',
  net_margin_pct DECIMAL(6,2) NOT NULL DEFAULT 0.00 COMMENT '近30天已核销真实财务净毛利率（%）',
  return_rate_pct DECIMAL(6,2) NOT NULL DEFAULT 0.00 COMMENT '近30天平台真实退货率（%）',
  suggested_air_qty INT NOT NULL DEFAULT 0 COMMENT '建议空运应急补货件数（件）',
  suggested_sea_qty INT NOT NULL DEFAULT 0 COMMENT '建议海运常规补货件数（件）',
  est_cost_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '本次补货预计占用采购与头程资金（美元）',
  est_saving_or_loss_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '预计止损/净回款金额或负毛利风险额（美元）',
  rationale VARCHAR(255) NOT NULL COMMENT '补货测算依据、拦截原因或清仓调拨建议说明',
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '计划状态：PENDING待处理 / BLOCKED已拦截 / EMAILED已通知采购 / APPROVED已批准',
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '计划更新时间（UTC）',
  PRIMARY KEY (id),
  UNIQUE KEY uk_plan_wh_sku (warehouse_id, local_sku),
  KEY idx_plan_risk (risk_level),
  CONSTRAINT fk_plan_warehouse FOREIGN KEY (warehouse_id) REFERENCES wms_warehouse (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='WMS智能补货、负毛利拦截与超龄滞销处置计划表';

-- 8. TMS Carrier Rate & Surcharge Rules Table
CREATE TABLE IF NOT EXISTS tms_carrier_rate (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '费率规则主键ID',
  carrier_code VARCHAR(32) NOT NULL COMMENT '承运商渠道编码：UPS_GROUND / FEDEX_HOME / USPS_GROUND',
  origin_warehouse_code VARCHAR(32) NOT NULL COMMENT '起运海外仓编码（如US_WEST_LA）',
  dest_zone VARCHAR(32) NOT NULL COMMENT '目的地计费分区（如US_WEST / US_EAST / US_REMOTE_AK）',
  weight_min_kg DECIMAL(10,3) NOT NULL DEFAULT 0.000 COMMENT '适用重量段下限（千克，含）',
  weight_max_kg DECIMAL(10,3) NOT NULL DEFAULT 50.000 COMMENT '适用重量段上限（千克，含）',
  base_fee_usd DECIMAL(12,2) NOT NULL COMMENT '基础尾程运费（美元）',
  max_length_cm DECIMAL(10,2) NOT NULL DEFAULT 122.00 COMMENT '免超长附加费的最大单边长度阈值（厘米）',
  oversize_surcharge_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '超过单边长度阈值触发的超长附加费（美元）',
  remote_zip_prefix VARCHAR(16) DEFAULT NULL COMMENT '触发偏远地区附加费的邮编前缀（如997）',
  remote_surcharge_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '命中偏远邮编前缀加收的偏远附加费（美元）',
  transit_days INT NOT NULL DEFAULT 4 COMMENT '预计尾程妥投时效（工作日）',
  PRIMARY KEY (id),
  KEY idx_rate_lookup (carrier_code, origin_warehouse_code, dest_zone)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='TMS尾程物流渠道运费与附加费规则表';

-- 9. FIN Platform T+14 Settlement & Reconciliation Ledger
CREATE TABLE IF NOT EXISTS fin_platform_settlement (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '财务流水主键ID',
  settlement_id VARCHAR(48) NOT NULL COMMENT '平台结算批次号（如STL-2026W49-US）',
  transaction_id VARCHAR(64) NOT NULL COMMENT '平台原始交易流水ID（联合唯一防重账）',
  platform VARCHAR(32) NOT NULL COMMENT '来源平台：AMAZON / MERCADO_LIBRE / TIKTOK',
  marketplace VARCHAR(16) NOT NULL COMMENT '销售站点：US / MX / DE',
  order_no VARCHAR(48) DEFAULT NULL COMMENT '关联内部订单号（仓储费/广告费汇总项可为空）',
  local_sku VARCHAR(64) NOT NULL COMMENT '归属本地标准SKU',
  fee_type VARCHAR(32) NOT NULL COMMENT '费用明细项：PRINCIPAL货款 / COMMISSION佣金 / FBA_FEE配送费 / REFUND退款 / REFUND_COMMISSION退佣 / STORAGE_FEE仓储 / AD_SPEND广告 / FX_DIFF汇兑差 / IVA_TAX增值税',
  currency VARCHAR(8) NOT NULL DEFAULT 'USD' COMMENT '平台原始结算币种（如USD / MXN）',
  amount_original DECIMAL(12,2) NOT NULL COMMENT '原币种结算金额（收入为正，扣费为负）',
  fx_rate_to_usd DECIMAL(10,6) NOT NULL DEFAULT 1.000000 COMMENT '结算日原币种折算美元汇率',
  amount_usd DECIMAL(12,2) NOT NULL COMMENT '平台实际结算金额（折合美元）',
  expected_usd DECIMAL(12,2) NOT NULL COMMENT '系统按规则测算的应收/应付金额（美元）',
  variance_usd DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '账实差异金额（amount_usd - expected_usd，负数为平台多扣）',
  reconcile_status VARCHAR(24) NOT NULL DEFAULT 'MATCHED' COMMENT '对账状态：MATCHED已核平 / VARIANCE_OPEN存在差异 / CLAIM_DRAFTED已生成索赔',
  variance_reason VARCHAR(255) DEFAULT NULL COMMENT '对账差异归因说明（如FBA尺寸误测、退佣未返）',
  settled_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '平台正式结算时间（UTC）',
  PRIMARY KEY (id),
  UNIQUE KEY uk_settlement_tx_fee (settlement_id, transaction_id, fee_type),
  KEY idx_fin_order (order_no),
  KEY idx_fin_sku (local_sku, fee_type),
  KEY idx_fin_status (reconcile_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='FIN平台T+14财务结算流水与账实对账表';

-- 10. AI Agent Full-Chain Observability & Audit Trace
CREATE TABLE IF NOT EXISTS ai_agent_trace (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '追踪日志主键ID',
  trace_id VARCHAR(64) NOT NULL COMMENT '单次请求全链路追踪ID',
  thread_id VARCHAR(64) NOT NULL COMMENT 'LangGraph会话线程ID（用于断点恢复关联）',
  ticket_no VARCHAR(48) DEFAULT NULL COMMENT '关联异常工单号（自由查询时可为空）',
  agent_node VARCHAR(64) NOT NULL COMMENT '执行的智能体节点名（如decision_action_node / sql_guard_node）',
  model_used VARCHAR(64) NOT NULL COMMENT '实际调用的模型名称或护栏引擎名（如deepseek-chat / qwen-plus / sqlglot-ast）',
  fallback_triggered TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否触发主备模型自动故障降级：0否 / 1是',
  tool_calls_json JSON DEFAULT NULL COMMENT '本次调用的MCP工具清单及脱敏摘要JSON',
  sql_executed TEXT DEFAULT NULL COMMENT 'AI生成或被拦截的SQL语句原文',
  sql_ast_passed TINYINT(1) DEFAULT NULL COMMENT 'sqlglot AST只读安全校验是否通过：1通过 / 0拦截 / NULL未涉及SQL',
  rag_citations_json JSON DEFAULT NULL COMMENT 'Hybrid RAG命中的规则文档出处与页码JSON列表',
  prompt_tokens INT NOT NULL DEFAULT 0 COMMENT '输入提示词Token消耗数',
  completion_tokens INT NOT NULL DEFAULT 0 COMMENT '模型生成输出Token消耗数',
  cost_usd DECIMAL(10,6) NOT NULL DEFAULT 0.000000 COMMENT '本次调用折合美元成本（用于每日预算熔断统计）',
  latency_ms INT NOT NULL DEFAULT 0 COMMENT '端到端执行耗时（毫秒）',
  status VARCHAR(24) NOT NULL DEFAULT 'OK' COMMENT '执行状态：OK正常 / FALLBACK降级续跑 / BLOCKED安全拦截 / ERROR异常',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '日志记录时间（UTC）',
  PRIMARY KEY (id),
  KEY idx_trace_id (trace_id),
  KEY idx_trace_thread (thread_id),
  KEY idx_trace_ticket (ticket_no),
  KEY idx_trace_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='AI多智能体全链路可观测、安全拦截与成本审计表';
