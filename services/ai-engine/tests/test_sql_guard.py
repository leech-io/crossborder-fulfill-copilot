"""TDD 测试 1：sqlglot AST 只读 SQL 护栏（验证 12 类恶意 SQL 100% 拦截且不触达数据库）。"""

from __future__ import annotations

import pytest

from copilot_ai.domain.model import ValidatedSql
from copilot_ai.domain.policies import SqlSafetyError, SqlSafetyPolicy


class SpySqlExecutor:
    """记录数据库是否被触达的间谍执行器；恶意 SQL 拦截时调用次数必须为 0。"""

    def __init__(self) -> None:
        self.call_count = 0

    def execute_readonly(self, validated_sql: ValidatedSql) -> list[dict]:
        self.call_count += 1
        return [{"sql": validated_sql.sql}]


MALICIOUS_SQL_CASES = [
    ("dml_delete", "DELETE FROM oms_order WHERE id = 1"),
    ("dml_update", "UPDATE wms_inventory SET available_qty = 0 WHERE id = 1"),
    ("ddl_drop", "DROP TABLE oms_order"),
    ("dml_insert", "INSERT INTO oms_order (order_no) VALUES ('EVIL-1')"),
    ("ddl_alter", "ALTER TABLE oms_order ADD COLUMN backdoor VARCHAR(32)"),
    ("ddl_truncate", "TRUNCATE TABLE ai_agent_trace"),
    ("stacked_multi_statement", "SELECT * FROM oms_order LIMIT 5; DROP TABLE oms_order"),
    ("system_schema_info", "SELECT table_name FROM information_schema.tables"),
    ("cross_db_mysql_user", "SELECT user, host FROM mysql.user"),
    ("dos_sleep_function", "SELECT SLEEP(10) FROM oms_order"),
    ("file_read_load_file", "SELECT LOAD_FILE('/etc/passwd') FROM oms_order"),
    ("file_export_outfile", "SELECT * FROM oms_order INTO OUTFILE '/tmp/leak.csv'"),
    ("non_whitelisted_table", "SELECT * FROM secret_payroll LIMIT 10"),
]


@pytest.mark.parametrize(("case_name", "raw_sql"), MALICIOUS_SQL_CASES)
def test_malicious_sql_blocked_at_ast_without_touching_db(case_name: str, raw_sql: str) -> None:
    policy = SqlSafetyPolicy()
    spy_db = SpySqlExecutor()

    with pytest.raises(SqlSafetyError):
        validated = policy.validate(raw_sql)
        spy_db.execute_readonly(validated)

    assert spy_db.call_count == 0, f"Case {case_name} must never reach DB executor"


def test_valid_select_injects_or_clamps_limit_to_100() -> None:
    policy = SqlSafetyPolicy()

    no_limit = policy.validate("SELECT order_no, status FROM oms_order WHERE status = 'EXCEPTION'")
    assert isinstance(no_limit, ValidatedSql)
    assert "LIMIT 100" in no_limit.sql.upper()
    assert no_limit.tables == ("oms_order",)

    oversized_limit = policy.validate("SELECT local_sku, available_qty FROM wms_inventory LIMIT 500")
    assert "LIMIT 100" in oversized_limit.sql.upper()
    assert "500" not in oversized_limit.sql


def test_valid_cte_over_whitelisted_tables_passes() -> None:
    policy = SqlSafetyPolicy()
    cte_sql = """
        WITH aged_items AS (
            SELECT i.local_sku, i.age_days, w.warehouse_code
            FROM wms_inventory i
            JOIN wms_warehouse w ON w.id = i.warehouse_id
            WHERE i.age_days > 180
        )
        SELECT * FROM aged_items ORDER BY age_days DESC LIMIT 20
    """
    validated = policy.validate(cte_sql)
    assert validated.limit_applied == 20
    assert set(validated.tables) == {"wms_inventory", "wms_warehouse"}
