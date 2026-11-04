package com.restaurant.backend.dining;

import com.restaurant.backend.common.Result;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dining/manage")
public class DiningReportController {
  private final DiningReportService service;

  public DiningReportController(DiningReportService service) {
    this.service = service;
  }

  @GetMapping("/reports")
  public Object search(
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "ALL") String state,
      @RequestParam(defaultValue = "0") int page,
      Authentication a) {
    return Result.success(service.search(from, to, state, page, (Long) a.getPrincipal()));
  }

  @GetMapping("/reports/export")
  public ResponseEntity<byte[]> export(
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "ALL") String state,
      Authentication a) {
    String name = "堂食账单_" + from + "至" + to + "_" + state + ".xlsx";
    return ResponseEntity.ok()
        .contentType(
            MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .header(HttpHeaders.CACHE_CONTROL, "no-store")
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(name, StandardCharsets.UTF_8)
                .build()
                .toString())
        .header(
            "X-Export-Filename",
            org.springframework.web.util.UriUtils.encode(name, StandardCharsets.UTF_8))
        .body(service.export(from, to, state, (Long) a.getPrincipal()));
  }

  @GetMapping("/analytics")
  public Object analytics(@RequestParam(defaultValue = "1") int days, Authentication a) {
    return Result.success(service.analytics(days, (Long) a.getPrincipal()));
  }

  @GetMapping("/bills/{billId}/batches/{batchId}/review-sheet")
  public ResponseEntity<byte[]> reviewSheet(
      @PathVariable Long billId, @PathVariable Long batchId, Authentication a) {
    byte[] content = service.reviewSheet(billId, batchId, (Long) a.getPrincipal());
    String name = "堂食核对单_账单" + billId + "_批次" + batchId + ".xlsx";
    return ResponseEntity.ok()
        .contentType(
            MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .header(HttpHeaders.CACHE_CONTROL, "no-store")
        .header(
            "X-Export-Filename",
            org.springframework.web.util.UriUtils.encode(name, StandardCharsets.UTF_8))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(name, StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(content);
  }
}
