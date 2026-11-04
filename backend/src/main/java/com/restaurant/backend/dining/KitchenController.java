package com.restaurant.backend.dining;

import com.restaurant.backend.common.Result;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dining/manage/kitchen")
public class KitchenController {
  private final KitchenService service;

  public KitchenController(KitchenService service) {
    this.service = service;
  }

  @GetMapping
  public Object list(@RequestParam(defaultValue = "1") int days, Authentication a) {
    return Result.success(service.queue((Long) a.getPrincipal(), days));
  }

  @PutMapping("/bills/{bill}/batches/{batch}/ready")
  public Object ready(@PathVariable Long bill, @PathVariable Long batch, Authentication a) {
    return Result.success(service.update(bill, batch, false, (Long) a.getPrincipal()));
  }

  @PutMapping("/bills/{bill}/batches/{batch}/returns-ack")
  public Object acknowledge(@PathVariable Long bill, @PathVariable Long batch, Authentication a) {
    return Result.success(service.update(bill, batch, true, (Long) a.getPrincipal()));
  }
}
