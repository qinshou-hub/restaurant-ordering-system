package com.restaurant.backend.layout;

import com.restaurant.backend.common.Result;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dining/manage/layout")
public class DiningLayoutController {
  private final DiningLayoutService service;

  public DiningLayoutController(DiningLayoutService service) {
    this.service = service;
  }

  @GetMapping
  public Object published(Authentication a) {
    return Result.success(service.read((Long) a.getPrincipal(), false));
  }

  @GetMapping("/draft")
  public Object draft(Authentication a) {
    return Result.success(service.read((Long) a.getPrincipal(), true));
  }

  @PutMapping("/draft")
  public Object save(Authentication a, @RequestBody DiningLayoutService.Command c) {
    return Result.success(service.save((Long) a.getPrincipal(), c, false));
  }

  @PutMapping("/publish")
  public Object publish(Authentication a, @RequestBody DiningLayoutService.Command c) {
    return Result.success(service.save((Long) a.getPrincipal(), c, true));
  }
}
