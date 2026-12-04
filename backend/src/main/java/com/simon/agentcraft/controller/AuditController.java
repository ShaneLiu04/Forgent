package com.simon.agentcraft.controller;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.entity.dto.AuditExportRequestDTO;
import com.simon.agentcraft.entity.dto.AuditQueryDTO;
import com.simon.agentcraft.entity.vo.AuditMessageVO;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.service.AuditService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 统一审计中心控制器（管理员）
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/audit")
@RequiredArgsConstructor
public class AuditController {

    private final AuditService auditService;

    /**
     * 分页查询审计消息
     * GET /api/admin/audit/messages
     */
    @GetMapping("/messages")
    public Result<PageVO<AuditMessageVO>> queryMessages(@Valid AuditQueryDTO dto) {
        return Result.success(auditService.queryMessages(dto));
    }

    /**
     * 导出审计消息
     * POST /api/admin/audit/export
     */
    @PostMapping("/export")
    public ResponseEntity<byte[]> exportMessages(@Valid @RequestBody AuditExportRequestDTO dto) {
        byte[] data = auditService.exportMessages(dto);
        String format = dto.getFormat() == null ? "csv" : dto.getFormat().toLowerCase();
        String extension = "csv".equals(format) ? "csv" : "json";
        String filename = "audit_export_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
                + "." + extension;

        MediaType mediaType = "csv".equals(extension)
                ? MediaType.valueOf("text/csv; charset=UTF-8")
                : MediaType.APPLICATION_JSON;

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType);
        headers.setContentDisposition(
                ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build());

        return ResponseEntity.ok().headers(headers).body(data);
    }
}
