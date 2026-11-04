package com.restaurant.backend.controller;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.service.TableCodeService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tables/manage")
public class TableCodeController {
  private final TableCodeService codes;

  public TableCodeController(TableCodeService codes) {
    this.codes = codes;
  }

  @PostMapping("/{id}/code")
  public Result<TableCodeService.Code> generate(@PathVariable Long id) {
    return Result.success(codes.generate(id));
  }
}
