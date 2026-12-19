-- =============================================================================
-- Least-Privilege Dual Database Accounts for CrossBorder-Fulfill-Copilot
-- 1. cb_app      : Read/Write ONLY on crossborder_copilot.* (used by Java Core)
-- 2. cb_readonly : Strict SELECT ONLY on crossborder_copilot.* (used by Python SQL Agent)
--
-- Note: For cloud production, rotate passwords before running against cost-cloud-mysql-1.
-- =============================================================================

CREATE USER IF NOT EXISTS 'cb_app'@'%' IDENTIFIED BY 'cb_app_local_pass';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE TEMPORARY TABLES, LOCK TABLES
  ON crossborder_copilot.* TO 'cb_app'@'%';

CREATE USER IF NOT EXISTS 'cb_readonly'@'%' IDENTIFIED BY 'cb_ro_local_pass';
REVOKE ALL PRIVILEGES, GRANT OPTION FROM 'cb_readonly'@'%';
GRANT SELECT ON crossborder_copilot.* TO 'cb_readonly'@'%';

FLUSH PRIVILEGES;
