package com.restaurant.backend.staff;

import com.restaurant.backend.common.Result;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class StaffController {
  private final StaffService service;

  public StaffController(StaffService service) {
    this.service = service;
  }

  @GetMapping("/api/staff")
  public Object list(Authentication a) {
    return Result.success(service.list((Long) a.getPrincipal()));
  }

  @PutMapping("/api/staff/{id}")
  public Object change(
      @PathVariable Long id, @RequestBody StaffService.Change dto, Authentication a) {
    return Result.success(service.change(id, dto, (Long) a.getPrincipal()));
  }

  @PutMapping("/api/admin/restaurants/{id}/owner")
  public Object owner(
      @PathVariable Long id, @RequestBody StaffService.Owner dto, Authentication a) {
    return Result.success(service.owner(id, dto, (Long) a.getPrincipal()));
  }
}
