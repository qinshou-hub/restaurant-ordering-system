package com.restaurant.backend.controller;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.reorder.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
public class BoughtController {
  private final BoughtService service;

  public BoughtController(BoughtService service) {
    this.service = service;
  }

  @GetMapping("/bought")
  public Result<BoughtVO> history(Authentication authentication) {
    return Result.success(service.history((Long) authentication.getPrincipal()));
  }

  @GetMapping("/{orderId}/reorder-preview")
  public Result<BoughtVO.Preview> preview(
      @PathVariable Long orderId, Authentication authentication) {
    return Result.success(service.preview((Long) authentication.getPrincipal(), orderId));
  }
}
