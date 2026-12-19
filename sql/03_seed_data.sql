-- =============================================================================
-- CrossBorder-Fulfill-Copilot Idempotent Seed & Sandbox Reset Dataset
-- 4 Warehouses | 16 SKUs (3C Electronics + Home/Furniture) | 5 Pending Tickets
-- Mathematically consistent across OMS, WMS, TMS, FIN, and Figma Prototypes
-- =============================================================================

SET NAMES utf8mb4;

USE crossborder_copilot;

SET FOREIGN_KEY_CHECKS = 0;
DELETE FROM ai_agent_trace;
DELETE FROM fin_platform_settlement;
DELETE FROM tms_carrier_rate;
DELETE FROM wms_replenishment_plan;
DELETE FROM wms_inventory;
DELETE FROM oms_exception_ticket;
DELETE FROM oms_order_item;
DELETE FROM oms_order;
DELETE FROM platform_sku_mapping;
DELETE FROM wms_warehouse;
SET FOREIGN_KEY_CHECKS = 1;

-- -----------------------------------------------------------------------------
-- 1. Warehouses (4 Overseas Warehouses: US West, US East, Mexico City, Hamburg)
-- -----------------------------------------------------------------------------
INSERT INTO wms_warehouse (id, warehouse_code, name, region, country, daily_storage_rate_cbm, sea_lead_days, air_lead_days, status) VALUES
(1, 'US_WEST_LA',  '美西洛杉矶仓', 'US_WEST',  'US', 0.8500, 32, 7, 'ACTIVE'),
(2, 'US_EAST_NJ',  '美东新泽西仓', 'US_EAST',  'US', 0.9200, 38, 8, 'ACTIVE'),
(3, 'MX_CDMX',     '墨西哥城海外仓', 'LATAM_MX', 'MX', 0.7000, 42, 9, 'ACTIVE'),
(4, 'DE_HAMBURG',  '德国汉堡仓',   'EU_DE',    'DE', 0.8800, 40, 8, 'ACTIVE');

-- -----------------------------------------------------------------------------
-- 2. Upstream Platform SKU Mappings (16 SKUs across Amazon/ML/TikTok + 1 UNMAPPED)
-- -----------------------------------------------------------------------------
INSERT INTO platform_sku_mapping (platform, marketplace, asin, msku, fnsku, platform_sku, local_sku, mapping_status, sync_cursor) VALUES
('AMAZON',        'US', 'B0D9ERG009', 'AMZ-US1-CHAIR-ERG09', 'X003ERG009', 'AMZ-US1-CHAIR-ERG09', 'CHAIR-ERG-09',  'MAPPED',   'amz_cur_90421'),
('AMAZON',        'US', 'B0D9GAM002', 'AMZ-US1-CHAIR-GAMV2', 'X003GAM002', 'AMZ-US1-CHAIR-GAMV2', 'CHAIR-GAME-V2', 'MAPPED',   'amz_cur_90421'),
('TIKTOK',        'US', NULL,         NULL,                  NULL,         'TTS-SKU-8820140',     'HOME-DESK-140', 'MAPPED',   'tts_cur_88312'),
('AMAZON',        'US', 'B0D9DSK140', 'AMZ-US1-DESK140-BLK', 'X003DSK140', 'AMZ-US1-DESK140-BLK', 'HOME-DESK-140', 'MAPPED',   'amz_cur_90421'),
('AMAZON',        'US', 'B0D9SOF202', 'AMZ-US1-SOFAPAD-202', 'X003SOF202', 'AMZ-US1-SOFAPAD-202', 'SOFA-PAD-202',  'MAPPED',   'amz_cur_90421'),
('AMAZON',        'US', 'B0D9LMP001', 'AMZ-US1-LAMP-PRO',    'X003LMP001', 'AMZ-US1-LAMP-PRO',    'LAMP-LED-PRO',  'MAPPED',   'amz_cur_90421'),
('AMAZON',        'DE', 'B0D9TNT004', 'AMZ-DE1-TENT-4P',     'X003TNT004', 'AMZ-DE1-TENT-4P',     'TENT-CAMP-4P',  'MAPPED',   'amz_de_40112'),
('MERCADO_LIBRE', 'MX', NULL,         NULL,                  NULL,         'MLM-EARBUD-ANC-X1',   'EARBUD-ANC-X1', 'MAPPED',   'ml_mx_cur_08'),
('AMAZON',        'MX', 'B0D9EAR001', 'AMZ-MX1-EARBUD-X1',   'X003EAR001', 'AMZ-MX1-EARBUD-X1',   'EARBUD-ANC-X1', 'MAPPED',   'amz_mx_cur_04'),
('MERCADO_LIBRE', 'MX', NULL,         NULL,                  NULL,         'ML-MX-8821',          NULL,            'UNMAPPED', 'ml_mx_cur_09'),
('AMAZON',        'US', 'B0D9PBG100', 'AMZ-US1-PB-100W',     'X003PBG100', 'AMZ-US1-PB-100W',     'PB-GAN-100W',   'MAPPED',   'amz_cur_90421'),
('TIKTOK',        'US', NULL,         NULL,                  NULL,         'TTS-WATCH-S3',        'WATCH-FIT-S3',  'MAPPED',   'tts_cur_88312'),
('AMAZON',        'US', 'B0D9KBM075', 'AMZ-US1-KB-MECH75',   'X003KBM075', 'AMZ-US1-KB-MECH75',   'KB-MECH-75',    'MAPPED',   'amz_cur_90421'),
('AMAZON',        'US', 'B0D9CAM04K', 'AMZ-US1-CAM-4K',      'X003CAM04K', 'AMZ-US1-CAM-4K',      'CAM-HOME-4K',   'MAPPED',   'amz_cur_90421'),
('AMAZON',        'US', 'B0D9STD001', 'AMZ-US1-STAND-ALU',   'X003STD001', 'AMZ-US1-STAND-ALU',   'STAND-LAP-ALU', 'MAPPED',   'amz_cur_90421'),
('AMAZON',        'US', 'B0D9MAT0XL', 'AMZ-US1-YOGA-XL',     'X003MAT0XL', 'AMZ-US1-YOGA-XL',     'MAT-YOGA-XL',   'MAPPED',   'amz_cur_90421'),
('AMAZON',        'US', 'B0D9SHF05T', 'AMZ-US1-SHELF-5T',    'X003SHF05T', 'AMZ-US1-SHELF-5T',    'SHELF-BOOK-5T', 'MAPPED',   'amz_cur_90421'),
('TIKTOK',        'US', NULL,         NULL,                  NULL,         'TTS-MIC-USB-PRO',     'MIC-USB-PRO',   'MAPPED',   'tts_cur_88312'),
('MERCADO_LIBRE', 'MX', NULL,         NULL,                  NULL,         'MLM-HUB-11P',         'HUB-USBC-11P',  'MAPPED',   'ml_mx_cur_08');

-- -----------------------------------------------------------------------------
-- 3. WMS Inventory (Across 4 Warehouses, 16 SKUs)
-- -----------------------------------------------------------------------------
INSERT INTO wms_inventory (warehouse_id, local_sku, sku_name, category, available_qty, reserved_qty, in_transit_qty, avg_daily_sales, age_days, safety_stock_days, unit_cost_usd, unit_cbm) VALUES
-- US_WEST_LA (id=1)
(1, 'CHAIR-ERG-09',  '人体工学办公椅',   'FURNITURE',    68,  8,   0, 14.00,  34, 14, 72.00, 0.1450),
(1, 'CHAIR-GAME-V2', '电竞人体工学椅 V2', 'FURNITURE',     0,  2,  80,  5.50,  41, 14, 78.00, 0.1550),
(1, 'HOME-DESK-140', '1.4米电动升降书桌', 'FURNITURE',    42,  6, 120,  4.20,  28, 14, 118.00, 0.1900),
(1, 'SOFA-PAD-202',  '防滑加厚沙发垫',   'FURNITURE',    52,  5,   0, 16.00,  46, 14, 14.50, 0.0320),
(1, 'MAT-YOGA-XL',   '加宽防滑瑜伽垫 XL', 'OUTDOOR',     620, 18, 200, 18.00,  32, 14,  8.50, 0.0180),
(1, 'KB-MECH-75',    '75% 客制化机械键盘', 'ELECTRONICS', 95, 10, 150, 11.50,  29, 14, 24.00, 0.0085),
(1, 'CAM-HOME-4K',   '4K 智能安防摄像头', 'ELECTRONICS', 240,  9, 100,  7.20,  45, 14, 19.80, 0.0050),
(1, 'STAND-LAP-ALU', '铝合金笔记本支架', 'ELECTRONICS', 310,  4,   0,  3.10, 188, 14,  9.20, 0.0060),
(1, 'MIC-USB-PRO',   '心型指向 USB 麦克风', 'ELECTRONICS', 180,  6, 100,  6.40,  38, 14, 16.50, 0.0070),
-- US_EAST_NJ (id=2)
(2, 'CHAIR-ERG-09',  '人体工学办公椅',   'FURNITURE',    44,  4, 100,  6.50,  36, 14, 72.00, 0.1450),
(2, 'CHAIR-GAME-V2', '电竞人体工学椅 V2', 'FURNITURE',    35,  3,  60,  3.20,  42, 14, 78.00, 0.1550),
(2, 'HOME-DESK-140', '1.4米电动升降书桌', 'FURNITURE',    26,  2,  80,  2.80,  33, 14, 118.00, 0.1900),
(2, 'LAMP-LED-PRO',  '全光谱护眼台灯 Pro', 'ELECTRONICS', 430,  2,   0,  0.40, 214, 14, 15.00, 0.0140),
(2, 'SHELF-BOOK-5T', '五层工业风书架',   'FURNITURE',    92,  1,   0,  0.30, 192, 14, 34.00, 0.1100),
(2, 'WATCH-FIT-S3',  'AMOLED 运动手表 S3', 'ELECTRONICS', 148, 12, 200, 12.80,  26, 14, 18.20, 0.0028),
-- MX_CDMX (id=3)
(3, 'EARBUD-ANC-X1', '主动降噪蓝牙耳机 X1', 'ELECTRONICS', 190, 14, 120, 11.00,  31, 21, 14.20, 0.0022),
(3, 'PB-GAN-100W',   '100W 氮化镓快充电源', 'ELECTRONICS', 260, 11, 180,  9.50,  24, 21, 17.60, 0.0030),
(3, 'HUB-USBC-11P',  '11合1 Type-C 扩展坞', 'ELECTRONICS', 410,  5,   0,  4.80,  55, 21, 11.40, 0.0025),
-- DE_HAMBURG (id=4)
(4, 'TENT-CAMP-4P',  '四人防风露营帐篷',  'OUTDOOR',     185,  1,   0,  0.20, 196, 14, 42.00, 0.0680),
(4, 'PB-GAN-100W',   '100W 氮化镓快充电源', 'ELECTRONICS', 175,  6, 100,  5.20,  35, 14, 17.60, 0.0030);

-- -----------------------------------------------------------------------------
-- 4. WMS Replenishment & Overaged Liquidation Plans (Matches Tab 2 Prototype)
-- -----------------------------------------------------------------------------
INSERT INTO wms_replenishment_plan (warehouse_id, local_sku, risk_level, days_of_supply, net_margin_pct, return_rate_pct, suggested_air_qty, suggested_sea_qty, est_cost_usd, est_saving_or_loss_usd, rationale, status) VALUES
(1, 'CHAIR-ERG-09',  'STOCKOUT_HIGH',           4.86,  24.20,  4.10, 120, 600, 18400.00,  4200.00, '可售 4.8 天且净毛利率 +24.2%，空运应急 120 件保排名 + 海运常规 600 件补齐安全库存', 'PENDING'),
(1, 'SOFA-PAD-202',  'NEGATIVE_MARGIN_BLOCKED', 3.25,  -8.50, 28.00,   0,   0,     0.00, -1536.00, '退货率高达 28% 且 FBA 尺寸误测导致单件净亏 $3.20，系统自动阻断盲目补货并转财务索赔', 'BLOCKED'),
(3, 'EARBUD-ANC-X1', 'STOCKOUT_HIGH',          17.27,  19.50,  5.30, 150, 400,  6450.00,  1890.00, '墨西哥城海运头程长达 42 天，当前可售 17.2 天不足覆盖周期，建议空运应急 150 件 + 海运 400 件', 'PENDING'),
(2, 'LAMP-LED-PRO',  'OVERAGED',             1075.00,   6.40,  3.20,   0,   0,     0.00,  3870.00, '库龄 214 天，下月预计产生长期仓储费 $620；建议站内 6 折促销清仓预计净回款 $3,870', 'PENDING'),
(4, 'TENT-CAMP-4P',  'OVERAGED',              925.00,  11.00,  2.50,   0,   0,     0.00,  1420.00, '库龄 196 天，下月长期仓储费 $410；建议跨仓调拨至美东仓季节错峰消化，净收益优于销毁 $1,420', 'PENDING'),
(1, 'MAT-YOGA-XL',   'HEALTHY',                34.44,  28.60,  2.80,   0, 300,  2550.00,     0.00, '库存周转健康（可售 34.4 天），无需空运，按月度海运计划常规补货即可', 'APPROVED');

-- -----------------------------------------------------------------------------
-- 5. OMS Orders & Items (Active Exception Orders + Historical Reference Orders)
-- -----------------------------------------------------------------------------
INSERT INTO oms_order (id, order_no, platform, marketplace, platform_order_id, platform_updated_at, dest_country, dest_zip, dest_zone, assigned_warehouse_id, carrier_code, shipping_fee_usd, order_amount_usd, status, exception_type, version) VALUES
(1, 'AMZ-90421', 'AMAZON',        'US', '114-9042188-3310201', '2026-12-19 02:10:00', 'US', '90015', 'US_WEST',      1, 'UPS_GROUND',  46.30, 389.00, 'EXCEPTION', 'STOCKOUT',     0),
(2, 'TTS-88312', 'TIKTOK',        'US', 'TT-20261219-88312',   '2026-12-19 02:35:00', 'US', '99701', 'US_REMOTE_AK', 1, 'UPS_GROUND',  68.50, 299.00, 'EXCEPTION', 'SURCHARGE',    0),
(3, 'ML-88210',  'MERCADO_LIBRE', 'MX', 'MLM-20261219-88210',  '2026-12-19 03:00:00', 'MX', '06600', 'MX_METRO',     3, 'ML_FULL',     12.40,  58.00, 'EXCEPTION', 'UNMAPPED_SKU', 0),
(4, 'AMZ-89104', 'AMAZON',        'US', '114-8910422-1198004', '2026-12-04 14:20:00', 'US', '10001', 'US_EAST',      2, 'FEDEX_HOME',  18.50, 574.60, 'SHIPPED',   NULL,           2),
(5, 'AMZ-89215', 'AMAZON',        'US', '114-8921501-7721308', '2026-12-05 09:15:00', 'US', '94107', 'US_WEST',      1, 'FEDEX_HOME',  14.20, 189.00, 'SHIPPED',   NULL,           1),
(6, 'AMZ-89302', 'AMAZON',        'US', '114-8930299-4410982', '2026-12-06 16:40:00', 'US', '98101', 'US_WEST',      1, 'UPS_GROUND',  11.80,  37.60, 'SHIPPED',   NULL,           1),
(7, 'ML-88102',  'MERCADO_LIBRE', 'MX', 'MLM-20261205-88102',  '2026-12-05 18:10:00', 'MX', '01000', 'MX_METRO',     3, 'ML_FULL',      9.60,  49.90, 'SHIPPED',   NULL,           1);

INSERT INTO oms_order_item (order_id, local_sku, platform_sku, qty, weight_kg, length_cm, width_cm, height_cm, unit_price_usd, unit_cost_usd) VALUES
-- #AMZ-90421: 2 items (CHAIR-ERG-09 in stock at LA; CHAIR-GAME-V2 out of stock at LA, available at NJ)
(1, 'CHAIR-ERG-09',  'AMZ-US1-CHAIR-ERG09', 1, 11.000,  72.00, 62.00, 34.00, 189.00,  72.00),
(1, 'CHAIR-GAME-V2', 'AMZ-US1-CHAIR-GAMV2', 1, 14.000,  78.00, 65.00, 36.00, 200.00,  78.00),
-- #TTS-88312: 18.5kg, 128cm longest side -> triggers UPS >122cm ($24) + Remote 99701 ($24.50) = $48.50 surcharge
(2, 'HOME-DESK-140', 'TTS-SKU-8820140',     1, 18.500, 128.00, 62.00, 18.00, 299.00, 118.00),
-- #ML-88210: Unmapped SKU ML-MX-8821
(3, NULL,            'ML-MX-8821',          1,  0.650,  16.00, 10.00,  4.00,  58.00,  17.60),
-- Historical reference orders for T+14 financial reconciliation
(4, 'CHAIR-ERG-09',  'AMZ-US1-CHAIR-ERG09', 3, 33.000,  72.00, 62.00, 34.00, 191.53,  72.00),
(5, 'CHAIR-ERG-09',  'AMZ-US1-CHAIR-ERG09', 1, 11.000,  72.00, 62.00, 34.00, 189.00,  72.00),
(6, 'SOFA-PAD-202',  'AMZ-US1-SOFAPAD-202', 1,  2.100,  38.00, 30.00, 12.00,  37.60,  14.50),
(7, 'EARBUD-ANC-X1', 'MLM-EARBUD-ANC-X1',   1,  0.280,  12.00,  9.00,  5.00,  49.90,  14.20);

-- -----------------------------------------------------------------------------
-- 6. OMS Exception & Ops Tickets (5 Real Production Queue Items matching Figma)
-- -----------------------------------------------------------------------------
INSERT INTO oms_exception_ticket (ticket_no, order_no, platform, ticket_type, title, summary, thread_id, diagnosis_summary, recommended_action_json, estimated_saving_usd, approval_status, idempotency_key) VALUES
('AMZ-90421',   'AMZ-90421', 'AMAZON',        'STOCKOUT',       '美西 LA 仓缺货拦截（CHAIR-GAME-V2）',      '下单 2 件 · 美西可用 0 / 美东可用 35 · 待拆单或整单改仓', NULL, NULL, NULL, 14.80, 'OPEN',             NULL),
('TTS-88312',   'TTS-88312', 'TIKTOK',        'SURCHARGE',      '大件发偏远邮编 99701 附加费超阈值',         'HOME-DESK-140 (18.5kg) · UPS 触发 $48.50 附加费，待批换渠', NULL, NULL, NULL, 26.30, 'OPEN',             NULL),
('ML-88210',    'ML-88210',  'MERCADO_LIBRE', 'UNMAPPED_SKU',   '墨西哥站新品编码 ML-MX-8821 未映射',       '上游拉单已自动拦截 · 缺失 Local SKU 映射关系待补录',      NULL, NULL, NULL,  0.00, 'OPEN',             NULL),
('FIN-2026W49', NULL,        'AMAZON',        'RECONCILIATION', 'T+14 财务结算账实差 -$412.80 待核查',      'FBA 尺寸误测多扣费 2 笔 + 退款未返佣 1 笔 · 待生成索赔单', NULL, NULL, NULL, 412.80, 'OPEN',            NULL),
('WMS-1219',    NULL,        'ALL',           'INVENTORY_SCAN', '库存每日巡检：8 个高危 SKU 待处置',         '3 个断货预警 · 1 个负毛利已拦截 · 4 个库龄 >180 天滞销',   NULL, NULL, NULL, 5290.00, 'OPEN',           NULL);

-- -----------------------------------------------------------------------------
-- 7. TMS Carrier Rate Table (Exact deterministic pricing)
-- -----------------------------------------------------------------------------
INSERT INTO tms_carrier_rate (carrier_code, origin_warehouse_code, dest_zone, weight_min_kg, weight_max_kg, base_fee_usd, max_length_cm, oversize_surcharge_usd, remote_zip_prefix, remote_surcharge_usd, transit_days) VALUES
-- US_WEST_LA -> US_REMOTE_AK (Scenario #TTS-88312: 18.5kg, 128cm, zip 99701)
('UPS_GROUND',  'US_WEST_LA', 'US_REMOTE_AK', 10.000, 30.000, 20.00, 122.00, 24.00, '997', 24.50, 4),
('FEDEX_HOME',  'US_WEST_LA', 'US_REMOTE_AK', 10.000, 30.000, 42.20, 132.00, 18.00, NULL,   0.00, 4),
('USPS_GROUND', 'US_WEST_LA', 'US_REMOTE_AK', 10.000, 30.000, 41.80, 105.00, 18.00, NULL,   0.00, 5),
-- US_WEST_LA & US_EAST_NJ -> US_WEST (Scenario #AMZ-90421: split 11kg+14kg=$46.30 vs NJ consolidated 25kg=$31.50 -> saves $14.80)
('UPS_GROUND',  'US_WEST_LA', 'US_WEST',       0.000, 15.000, 16.50, 122.00, 24.00, NULL,   0.00, 2),
('UPS_GROUND',  'US_EAST_NJ', 'US_WEST',       0.000, 15.000, 29.80, 122.00, 24.00, NULL,   0.00, 4),
('UPS_GROUND',  'US_EAST_NJ', 'US_WEST',      15.001, 35.000, 31.50, 122.00, 24.00, NULL,   0.00, 4),
('FEDEX_HOME',  'US_EAST_NJ', 'US_WEST',      15.001, 35.000, 34.20, 132.00, 18.00, NULL,   0.00, 4),
('USPS_GROUND', 'US_EAST_NJ', 'US_WEST',      15.001, 35.000, 39.90, 105.00, 18.00, NULL,   0.00, 5),
-- Standard US_EAST & MX_METRO rates
('FEDEX_HOME',  'US_EAST_NJ', 'US_EAST',       0.000, 35.000, 18.50, 132.00, 18.00, NULL,   0.00, 2),
('UPS_GROUND',  'US_WEST_LA', 'US_EAST',       0.000, 35.000, 32.00, 122.00, 24.00, NULL,   0.00, 5);

-- -----------------------------------------------------------------------------
-- 8. FIN T+14 Platform Settlement Ledger (Total Open Variance = -$412.80)
-- -----------------------------------------------------------------------------
INSERT INTO fin_platform_settlement (settlement_id, transaction_id, platform, marketplace, order_no, local_sku, fee_type, currency, amount_original, fx_rate_to_usd, amount_usd, expected_usd, variance_usd, reconcile_status, variance_reason, settled_at) VALUES
-- 3 Open Variances totaling -$412.80 (-298.40 + -86.20 + -28.20)
('STL-2026W49-US', 'TX-FBA-89302-A', 'AMAZON',        'US', 'AMZ-89302', 'SOFA-PAD-202',  'FBA_FEE',           'USD', -418.40, 1.000000, -418.40, -120.00, -298.40, 'VARIANCE_OPEN', 'FBA 仓库 Cubiscan 误测长度 52cm（实测 38cm），按大件多扣配送费 $298.40（涉及近 30 天 46 笔）', '2026-12-18 08:00:00'),
('STL-2026W49-US', 'TX-REF-89104-B', 'AMAZON',        'US', 'AMZ-89104', 'CHAIR-ERG-09',  'REFUND_COMMISSION', 'USD',  -86.20, 1.000000,  -86.20,    0.00,  -86.20, 'VARIANCE_OPEN', '订单 #AMZ-89104 买家全额退款，但 Referral Commission 未按比例返还',                         '2026-12-18 08:05:00'),
('STL-2026W49-MX', 'TX-FX-88102-C',  'MERCADO_LIBRE', 'MX', 'ML-88102',  'EARBUD-ANC-X1', 'FX_DIFF',           'MXN', -564.00, 0.050000,  -28.20,    0.00,  -28.20, 'VARIANCE_OPEN', '墨西哥站 MXN->USD 结算日牌价波动叠加当地 IVA 增值税口径差异',                              '2026-12-18 09:00:00'),
-- Matched settlement rows for realistic 30-day SKU profitability queries
('STL-2026W49-US', 'TX-PRI-89215',   'AMAZON',        'US', 'AMZ-89215', 'CHAIR-ERG-09',  'PRINCIPAL',         'USD',  189.00, 1.000000,  189.00,  189.00,    0.00, 'MATCHED',       NULL, '2026-12-18 08:00:00'),
('STL-2026W49-US', 'TX-COM-89215',   'AMAZON',        'US', 'AMZ-89215', 'CHAIR-ERG-09',  'COMMISSION',        'USD',  -28.35, 1.000000,  -28.35,  -28.35,    0.00, 'MATCHED',       NULL, '2026-12-18 08:00:00'),
('STL-2026W49-US', 'TX-FBA-89215',   'AMAZON',        'US', 'AMZ-89215', 'CHAIR-ERG-09',  'FBA_FEE',           'USD',  -24.80, 1.000000,  -24.80,  -24.80,    0.00, 'MATCHED',       NULL, '2026-12-18 08:00:00'),
('STL-2026W49-US', 'TX-AD-89215',    'AMAZON',        'US', 'AMZ-89215', 'CHAIR-ERG-09',  'AD_SPEND',          'USD',  -18.10, 1.000000,  -18.10,  -18.10,    0.00, 'MATCHED',       NULL, '2026-12-18 08:00:00'),
('STL-2026W49-US', 'TX-PRI-89302',   'AMAZON',        'US', 'AMZ-89302', 'SOFA-PAD-202',  'PRINCIPAL',         'USD',   37.60, 1.000000,   37.60,   37.60,    0.00, 'MATCHED',       NULL, '2026-12-18 08:00:00'),
('STL-2026W49-US', 'TX-RFD-89302',   'AMAZON',        'US', 'AMZ-89302', 'SOFA-PAD-202',  'REFUND',            'USD',  -10.53, 1.000000,  -10.53,  -10.53,    0.00, 'MATCHED',       NULL, '2026-12-18 08:00:00'),
('STL-2026W49-MX', 'TX-PRI-88102',   'MERCADO_LIBRE', 'MX', 'ML-88102',  'EARBUD-ANC-X1', 'PRINCIPAL',         'MXN',  998.00, 0.050000,   49.90,   49.90,    0.00, 'MATCHED',       NULL, '2026-12-18 09:00:00'),
('STL-2026W49-MX', 'TX-IVA-88102',   'MERCADO_LIBRE', 'MX', 'ML-88102',  'EARBUD-ANC-X1', 'IVA_TAX',           'MXN', -159.68, 0.050000,   -7.98,   -7.98,    0.00, 'MATCHED',       NULL, '2026-12-18 09:00:00');

-- -----------------------------------------------------------------------------
-- 9. Initial Historical AI Agent Traces (Populates Tab 3 Observability Table)
-- -----------------------------------------------------------------------------
INSERT INTO ai_agent_trace (trace_id, thread_id, ticket_no, agent_node, model_used, fallback_triggered, tool_calls_json, sql_executed, sql_ast_passed, rag_citations_json, prompt_tokens, completion_tokens, cost_usd, latency_ms, status, created_at) VALUES
('tr_9821a', 'th_88312', 'TTS-88312',   'decision_action_node', 'deepseek-chat', 0, JSON_ARRAY('get_order_fulfillment_context', 'search_logistics_policy_rag', 'compare_shipping_channels'), NULL, NULL, JSON_ARRAY('UPS_2026_US_Surcharge_Guide.md · P14 §3.2'), 980, 440, 0.003800, 13800, 'OK',       '2026-12-19 06:15:00'),
('tr_9818f', 'th_fin49', 'FIN-2026W49', 'sql_reconcile_node',   'qwen-plus',     1, JSON_ARRAY('readonly_sql_query', 'get_reconciliation_variances'), 'SELECT fee_type, SUM(variance_usd) FROM fin_platform_settlement WHERE reconcile_status = ''VARIANCE_OPEN'' GROUP BY fee_type LIMIT 50', 1, NULL, 1120, 560, 0.004500, 15100, 'FALLBACK', '2026-12-19 06:02:00'),
('tr_9812c', 'th_sec01', NULL,          'sql_guard_node',       'sqlglot-ast',   0, JSON_ARRAY('readonly_sql_query'), 'UPDATE oms_order SET status=''SHIPPED'' WHERE order_no=''10086''; DROP TABLE wms_inventory;', 0, NULL, 0, 0, 0.000000, 4, 'BLOCKED', '2026-12-19 05:50:00');
