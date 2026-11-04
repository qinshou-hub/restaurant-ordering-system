package com.restaurant.backend.controller;

import com.restaurant.backend.audit.AdminQueryService;
import com.restaurant.backend.audit.ManagementAudit;
import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.AdminPage;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

/** 只读审计接口；/api/admin/** 由安全链严格限制为管理员。 */
@RestController
@RequestMapping("/api/admin/audit-logs")
public class AdminAuditController {
  private final AdminQueryService service;

  public AdminAuditController(AdminQueryService service) {
    this.service = service;
  }

  @GetMapping("/actions")
  public Result<List<String>> actions() {
    return Result.success(ManagementAudit.actions());
  }

  @GetMapping
  public Result<AdminPage<AdminQueryService.LogRow>> list(
      @RequestParam(required = false) Long actorId,
      @RequestParam(required = false) String action,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return Result.success(service.logs(actorId, action, from, to, page, size));
  }
}
