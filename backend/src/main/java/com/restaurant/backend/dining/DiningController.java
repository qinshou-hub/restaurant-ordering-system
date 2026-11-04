package com.restaurant.backend.dining;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.OrderDTO;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dining")
public class DiningController {
  private final DiningService service;
  private final com.restaurant.backend.reorder.BoughtService bought;

  public DiningController(
      DiningService service, com.restaurant.backend.reorder.BoughtService bought) {
    this.service = service;
    this.bought = bought;
  }

  private Long id(Authentication a) {
    return (Long) a.getPrincipal();
  }

  @PostMapping("/join")
  public Object join(@RequestBody DiningService.Join dto, Authentication a) {
    return Result.success(service.join(dto, id(a)));
  }

  @PostMapping("/location-challenge")
  public Object locationChallenge(@RequestBody DiningService.Join dto, Authentication a) {
    if (dto == null) throw new com.restaurant.backend.exception.BusinessException("请扫描有效餐桌二维码");
    return Result.success(service.locationChallenge(dto.tableId(), id(a)));
  }

  @GetMapping("/my")
  public Object mine(Authentication a) {
    return Result.success(service.mine(id(a)));
  }

  @GetMapping("/bills/{billId}/reorder-preview")
  public Object reorder(@PathVariable Long billId, Authentication a) {
    return Result.success(bought.diningPreview(id(a), billId));
  }

  @GetMapping("/bills/{billId}")
  public Object detail(@PathVariable Long billId, Authentication a) {
    return Result.success(service.detail(billId, id(a), false));
  }

  @PostMapping("/bills/{billId}/batches")
  public Object submit(@PathVariable Long billId, @RequestBody OrderDTO dto, Authentication a) {
    return Result.success(service.submit(billId, dto, id(a)));
  }

  @PutMapping("/bills/{billId}/checkout")
  public Object checkout(
      @PathVariable Long billId, @RequestBody DiningService.Change dto, Authentication a) {
    return Result.success(service.checkout(billId, dto, id(a), false));
  }

  @GetMapping("/manage/board")
  public Object board(Authentication a) {
    return Result.success(service.board(id(a)));
  }

  @PostMapping("/manage/bills/{billId}/batches")
  public Object submitForGuest(
      @PathVariable Long billId, @RequestBody OrderDTO dto, Authentication a) {
    return Result.success(service.submitForGuest(billId, dto, id(a)));
  }

  @PostMapping("/manage/open")
  public Object open(@RequestBody DiningService.Open dto, Authentication a) {
    return Result.success(service.open(dto, id(a)));
  }

  @GetMapping("/manage/bills/{billId}")
  public Object management(@PathVariable Long billId, Authentication a) {
    return Result.success(service.detail(billId, id(a), true));
  }

  @PutMapping("/manage/bills/{billId}/checkout")
  public Object checkoutManager(
      @PathVariable Long billId, @RequestBody DiningService.Change dto, Authentication a) {
    return Result.success(service.checkout(billId, dto, id(a), true));
  }

  @PutMapping("/manage/bills/{billId}/reopen")
  public Object reopen(
      @PathVariable Long billId, @RequestBody DiningService.Change dto, Authentication a) {
    return Result.success(service.reopen(billId, dto, id(a)));
  }

  @PutMapping("/manage/bills/{billId}/receive")
  public Object receive(
      @PathVariable Long billId, @RequestBody DiningService.Change dto, Authentication a) {
    return Result.success(service.receive(billId, dto, id(a)));
  }

  @PutMapping("/manage/bills/{billId}/close")
  public Object close(
      @PathVariable Long billId, @RequestBody DiningService.Change dto, Authentication a) {
    return Result.success(service.close(billId, dto, id(a), false));
  }

  @PutMapping("/manage/bills/{billId}/cancel")
  public Object cancel(
      @PathVariable Long billId, @RequestBody DiningService.Change dto, Authentication a) {
    return Result.success(service.close(billId, dto, id(a), true));
  }

  @PutMapping("/manage/bills/{billId}/batches/{batchId}/serve")
  public Object serve(
      @PathVariable Long billId,
      @PathVariable Long batchId,
      @RequestBody DiningService.Change dto,
      Authentication a) {
    return Result.success(service.serve(billId, batchId, dto, id(a)));
  }

  @PutMapping("/manage/bills/{billId}/batches/{batchId}/accept")
  public Object accept(
      @PathVariable Long billId,
      @PathVariable Long batchId,
      @RequestBody DiningService.Change dto,
      Authentication a) {
    return Result.success(service.review(billId, batchId, dto, id(a), true));
  }

  @PutMapping("/manage/bills/{billId}/batches/{batchId}/reject")
  public Object reject(
      @PathVariable Long billId,
      @PathVariable Long batchId,
      @RequestBody DiningService.Change dto,
      Authentication a) {
    return Result.success(service.review(billId, batchId, dto, id(a), false));
  }

  @PutMapping("/manage/bills/{billId}/batches/{batchId}/lines/{lineId}/return")
  public Object returned(
      @PathVariable Long billId,
      @PathVariable Long batchId,
      @PathVariable Long lineId,
      @RequestBody DiningService.Change dto,
      Authentication a) {
    return Result.success(service.returnLine(billId, batchId, lineId, dto, id(a)));
  }
}
