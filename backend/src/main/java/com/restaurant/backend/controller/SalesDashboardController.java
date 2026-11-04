package com.restaurant.backend.controller;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.SalesDashboardVO;
import com.restaurant.backend.service.SalesDashboardService;
import org.springframework.web.bind.annotation.*;

/** 商家专属只读接口，不返回用户或订单隐私信息。 */
@RestController
@RequestMapping("/api/analytics")
public class SalesDashboardController {
  private final SalesDashboardService service;

  public SalesDashboardController(SalesDashboardService service) {
    this.service = service;
  }

  @GetMapping("/sales")
  public Result<SalesDashboardVO> sales(@RequestParam(defaultValue = "1") int days) {
    return Result.success(service.getDashboard(days));
  }
}
