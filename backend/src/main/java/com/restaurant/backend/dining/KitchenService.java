package com.restaurant.backend.dining;

import com.restaurant.backend.entity.*;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.restaurant.RestaurantContext;
import com.restaurant.backend.staff.StaffPermissions;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 专用 DTO 不包含金额、顾客或支付信息。 */
@Service
@Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
public class KitchenService {
  private final EntityManager em;
  private final AuditLogRepository logs;

  public KitchenService(EntityManager em, AuditLogRepository logs) {
    this.em = em;
    this.logs = logs;
  }

  public record Line(
      Long id, String name, int quantity, int returned, int remaining, String options) {}

  public record Task(
      Long billId,
      Long batchId,
      String tableCode,
      int number,
      String state,
      LocalDateTime sentAt,
      LocalDateTime readyAt,
      long waitingMinutes,
      String remark,
      boolean returnAlert,
      List<Line> lines) {}

  private User actor(Long id) {
    User u = em.find(User.class, id);
    if (u == null
        || !Integer.valueOf(1).equals(u.getRole())
        || Boolean.FALSE.equals(u.getStaffEnabled())
        || !Objects.equals(u.getRestaurantId(), RestaurantContext.requireId())
        || !StaffPermissions.actions(u.getStaffRole())
            .contains(StaffPermissions.Action.KITCHEN_VIEW))
      throw new BusinessException("没有后厨操作权限");
    return u;
  }

  @Transactional(readOnly = true)
  public List<Task> queue(Long id, int days) {
    actor(id);
    if (days != 1 && days != 7) throw new BusinessException("仅支持当天或近七天制作记录");
    LocalDateTime start =
        LocalDate.now(ZoneId.of("Asia/Shanghai")).minusDays(days - 1).atStartOfDay();
    return em
        .createQuery(
            "select b from DiningBatch b where b.bill.restaurantId=:r and b.state in ('MAKING','READY','SERVED','VOID') and (b.bill.state in ('OPEN','LOCKED') or b.submittedAt>=:start) order by case when b.state='MAKING' then 0 when b.state='READY' then 1 else 2 end,b.submittedAt,b.id",
            DiningBatch.class)
        .setParameter("r", RestaurantContext.requireId())
        .setParameter("start", start)
        .setMaxResults(200)
        .getResultList()
        .stream()
        .map(this::task)
        .toList();
  }

  public Task update(Long billId, Long batchId, boolean acknowledge, Long userId) {
    User u = actor(userId);
    DiningBill bill = em.find(DiningBill.class, billId, LockModeType.PESSIMISTIC_WRITE);
    if (bill == null || !Objects.equals(bill.getRestaurantId(), RestaurantContext.requireId()))
      throw new BusinessException("账单不存在");
    DiningBatch b = em.find(DiningBatch.class, batchId, LockModeType.PESSIMISTIC_WRITE);
    if (b == null
        || !b.getBill().getId().equals(billId)
        || !Set.of("MAKING", "READY", "SERVED", "VOID").contains(b.getState()))
      throw new BusinessException("制作批次不存在或尚未送厨");
    if (acknowledge) {
      b.setKitchenAcknowledgedReturns(
          b.getLines().stream().mapToInt(DiningLine::getReturnedQuantity).sum());
    } else {
      if ("READY".equals(b.getState()) || "SERVED".equals(b.getState())) return task(b);
      if (!"MAKING".equals(b.getState()) || !Set.of("OPEN", "LOCKED").contains(bill.getState()))
        throw new BusinessException("当前批次不能出餐");
      b.setState("READY");
      b.setReadyAt(LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
    }
    AuditLog log =
        new AuditLog(
            u.getId(),
            u.getNickname() == null ? "员工" : u.getNickname(),
            1,
            acknowledge ? "后厨确认退菜" : "后厨确认出餐",
            "堂食批次",
            batchId,
            "批次 #" + batchId,
            acknowledge ? "已知悉当前退菜数量" : "制作完成，等待服务员上菜",
            LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
    log.setRestaurantId(RestaurantContext.requireId());
    logs.save(log);
    return task(b);
  }

  private Task task(DiningBatch b) {
    LocalDateTime sent = b.getConfirmedAt() == null ? b.getSubmittedAt() : b.getConfirmedAt();
    int returned = b.getLines().stream().mapToInt(DiningLine::getReturnedQuantity).sum();
    return new Task(
        b.getBill().getId(),
        b.getId(),
        b.getBill().getTableCode(),
        b.getBatchNumber(),
        b.getState(),
        sent,
        b.getReadyAt(),
        Math.max(
            0, Duration.between(sent, LocalDateTime.now(ZoneId.of("Asia/Shanghai"))).toMinutes()),
        b.getRemark(),
        returned
            > (b.getKitchenAcknowledgedReturns() == null ? 0 : b.getKitchenAcknowledgedReturns()),
        b.getLines().stream()
            .map(
                l ->
                    new Line(
                        l.getId(),
                        l.getDishName(),
                        l.getQuantity(),
                        l.getReturnedQuantity(),
                        l.getQuantity() - l.getReturnedQuantity(),
                        l.getOptions().stream()
                            .map(
                                o ->
                                    o.getGroupName()
                                        + "："
                                        + o.getDishName()
                                        + " ×"
                                        + o.getQuantity())
                            .collect(java.util.stream.Collectors.joining("；"))))
            .toList());
  }
}
