package com.restaurant.backend.controller;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.AdminPage;
import com.restaurant.backend.report.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

/** 经营报表复用 /manage 的商家专属权限，不向顾客或平台管理员开放。 */
@RestController
@RequestMapping("/api/orders/manage/report")
public class OrderReportController {
  private final OrderReportService service;

  public OrderReportController(OrderReportService service) {
    this.service = service;
  }

  @GetMapping
  public Result<AdminPage<OrderReportVO>> search(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) Integer status,
      @RequestParam(required = false) Long orderId,
      @RequestParam(required = false) String code,
      @RequestParam(required = false) Integer orderType,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return Result.success(
        service.search(
            new OrderQueryFilter(from, to, status, orderId, code, orderType), page, size));
  }

  @GetMapping("/export")
  public ResponseEntity<byte[]> export(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) Integer status,
      @RequestParam(required = false) Long orderId,
      @RequestParam(required = false) String code,
      @RequestParam(required = false) Integer orderType) {
    var filter = new OrderQueryFilter(from, to, status, orderId, code, orderType);
    byte[] file = service.export(filter);
    String name = OrderExportFileName.create(filter, LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
    return ResponseEntity.ok()
        .contentType(
            MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(name, StandardCharsets.UTF_8)
                .build()
                .toString())
        .header(
            "X-Export-Filename",
            org.springframework.web.util.UriUtils.encode(name, StandardCharsets.UTF_8))
        .header(HttpHeaders.CACHE_CONTROL, "no-store")
        .header("X-Content-Type-Options", "nosniff")
        .body(file);
  }
}
