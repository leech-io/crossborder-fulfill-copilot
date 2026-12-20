package com.crossborder.copilot.application.service.impl;

import com.crossborder.copilot.application.service.SandboxResetAppService;
import com.crossborder.copilot.common.DomainException;
import com.crossborder.copilot.interfaces.dto.SandboxDtos.ResetResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Service;

/**
 * DDD 应用层实现 · 演示沙盒种子数据一键重置服务。
 */
@Service
public class SandboxResetAppServiceImpl implements SandboxResetAppService {

    private static final Logger log = LoggerFactory.getLogger(SandboxResetAppServiceImpl.class);

    private final DataSource dataSource;
    private final String seedSqlPath;

    public SandboxResetAppServiceImpl(
            DataSource dataSource,
            @Value("${copilot.sandbox.seed-sql-path:../../sql/03_seed_data.sql}") String seedSqlPath) {
        this.dataSource = dataSource;
        this.seedSqlPath = seedSqlPath;
    }

    @Override
    public ResetResult resetSandboxData() {
        Path path = resolveSeedPath();
        try {
            String rawSql = Files.readString(path, StandardCharsets.UTF_8);
            // 连接已绑定 crossborder_copilot 库，去掉脚本顶部的 USE 语句避免非必要切换
            String executableSql = rawSql.replaceAll("(?im)^\\s*USE\\s+crossborder_copilot\\s*;\\s*$", "");
            try (Connection connection = dataSource.getConnection()) {
                ScriptUtils.executeSqlScript(
                        connection,
                        new EncodedResource(
                                new ByteArrayResource(executableSql.getBytes(StandardCharsets.UTF_8)),
                                StandardCharsets.UTF_8));
            }
            log.info("sandbox_reset_completed seedPath={}", path.toAbsolutePath());
            return new ResetResult(true, "演示业务数据、库存、工单与财务流水已一键还原为初始快照", Instant.now());
        } catch (IOException | RuntimeException | SQLException ex) {
            log.error("sandbox_reset_failed path={}", path, ex);
            throw DomainException.conflict("Failed to reset sandbox seed data: " + ex.getMessage());
        }
    }

    private Path resolveSeedPath() {
        Path configured = Path.of(seedSqlPath);
        if (Files.exists(configured)) {
            return configured;
        }
        Path containerPath = Path.of("/app/sql/03_seed_data.sql");
        if (Files.exists(containerPath)) {
            return containerPath;
        }
        throw DomainException.notFound("Seed SQL file not found at " + seedSqlPath);
    }
}
