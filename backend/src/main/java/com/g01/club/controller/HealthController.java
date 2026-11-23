package com.g01.club.controller;

import com.g01.club.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 健康检查：供 Docker healthcheck / K8s readinessProbe & livenessProbe 使用。
 * 公开访问，不需要 Token。
 * 数据库不可用时返回 503，便于编排系统把流量摘掉。
 */
@Tag(name = "00-健康检查")
@RestController
@RequestMapping("/api/health")
@Slf4j
@RequiredArgsConstructor
public class HealthController {

    private final DataSource dataSource;

    @Operation(summary = "健康检查", description = "返回 {status, db}，DB 不可用时 HTTP 503")
    @GetMapping
    public ResponseEntity<Result<Map<String, Object>>> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        boolean dbUp = checkDb();
        body.put("status", dbUp ? "UP" : "DOWN");
        body.put("db", dbUp ? "UP" : "DOWN");
        body.put("service", "g01-club-platform");
        body.put("time", java.time.LocalDateTime.now().toString());
        if (dbUp) {
            return ResponseEntity.ok(Result.ok(body));
        }
        log.error("健康检查失败：数据库不可用");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new Result<>(503, "数据库不可用", body));
    }

    private boolean checkDb() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(2);
        } catch (Exception ex) {
            log.error("健康检查数据库连接异常: {}", ex.getMessage());
            return false;
        }
    }
}
