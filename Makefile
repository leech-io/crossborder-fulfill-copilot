SHELL := /bin/zsh
COMPOSE_LOCAL := docker compose -f deploy/compose.local.yaml

.PHONY: up-infra down-infra init-db reset-db verify-readonly logs-infra

up-infra:
	$(COMPOSE_LOCAL) up -d

down-infra:
	$(COMPOSE_LOCAL) down

init-db:
	docker exec -i cb-local-mysql mysql --default-character-set=utf8mb4 -uroot -p"$${MYSQL_ROOT_PASSWORD:-cb_root_local_pass}" < sql/01_schema.sql
	docker exec -i cb-local-mysql mysql --default-character-set=utf8mb4 -uroot -p"$${MYSQL_ROOT_PASSWORD:-cb_root_local_pass}" < sql/02_users_readonly.sql
	docker exec -i cb-local-mysql mysql --default-character-set=utf8mb4 -uroot -p"$${MYSQL_ROOT_PASSWORD:-cb_root_local_pass}" < sql/03_seed_data.sql

reset-db:
	docker exec -i cb-local-mysql mysql --default-character-set=utf8mb4 -ucb_app -pcb_app_local_pass crossborder_copilot < sql/03_seed_data.sql

verify-readonly:
	@echo "-> Testing SELECT as cb_readonly (should succeed):"
	docker exec -i cb-local-mysql mysql --default-character-set=utf8mb4 -ucb_readonly -pcb_ro_local_pass crossborder_copilot -e "SELECT COUNT(*) AS ticket_count FROM oms_exception_ticket;"
	@echo "-> Testing UPDATE as cb_readonly (should FAIL with permission denied):"
	@if docker exec -i cb-local-mysql mysql --default-character-set=utf8mb4 -ucb_readonly -pcb_ro_local_pass crossborder_copilot -e "UPDATE oms_order SET status='SHIPPED' LIMIT 1;" 2>&1; then \
		echo "ERROR: cb_readonly was able to UPDATE!"; exit 1; \
	else \
		echo "PASS: cb_readonly write attempt rejected by MySQL."; \
	fi

logs-infra:
	$(COMPOSE_LOCAL) logs -f
