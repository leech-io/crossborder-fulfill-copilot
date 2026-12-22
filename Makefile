SHELL := /bin/zsh
COMPOSE_LOCAL := docker compose -f deploy/compose.local.yaml
COMPOSE_FULLSTACK := docker compose -f deploy/compose.fullstack.yaml
JAVA_HOME_21 := /Users/silent/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home
MVN_BIN := /Users/silent/tools/maven/bin/mvn

.PHONY: up-infra down-infra up-all down-all logs-all build-java-jar init-db reset-db verify-readonly logs-infra test-java run-java

up-infra:
	$(COMPOSE_LOCAL) up -d

down-infra:
	$(COMPOSE_LOCAL) down

build-java-jar:
	cd services/java-core && JAVA_HOME=$(JAVA_HOME_21) $(MVN_BIN) clean package -DskipTests

up-all: build-java-jar
	$(COMPOSE_FULLSTACK) up -d --build

down-all:
	$(COMPOSE_FULLSTACK) down

logs-all:
	$(COMPOSE_FULLSTACK) logs -f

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

test-java:
	cd services/java-core && JAVA_HOME=$(JAVA_HOME_21) $(MVN_BIN) test

run-java:
	cd services/java-core && JAVA_HOME=$(JAVA_HOME_21) $(MVN_BIN) spring-boot:run
