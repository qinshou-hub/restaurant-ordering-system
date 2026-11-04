package com.restaurant.backend.staff;

import static com.restaurant.backend.staff.StaffPermissions.*;

import com.restaurant.backend.entity.*;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.restaurant.RestaurantContext;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class StaffService {
  private final EntityManager em;
  private final AuditLogRepository logs;

  public StaffService(EntityManager em, AuditLogRepository logs) {
    this.em = em;
    this.logs = logs;
  }

  public record Row(
      Long id,
      String nickname,
      Role staffRole,
      String staffRoleName,
      boolean enabled,
      boolean delegated) {
    static Row of(User u) {
      return new Row(
          u.getId(),
          u.getNickname(),
          u.getStaffRole(),
          name(u.getStaffRole()),
          !Boolean.FALSE.equals(u.getStaffEnabled()),
          Boolean.TRUE.equals(u.getStaffManageDelegated()));
    }
  }

  public record Change(Role staffRole, Boolean enabled, Boolean delegated, String reason) {}

  public record Owner(Long userId, String reason) {}

  private User actor(Long id) {
    User u = em.find(User.class, id);
    if (u == null
        || !Integer.valueOf(1).equals(u.getRole())
        || !Objects.equals(u.getRestaurantId(), RestaurantContext.requireId())
        || Boolean.FALSE.equals(u.getStaffEnabled())) throw error("员工身份无效");
    return u;
  }

  private boolean manages(User u) {
    return u.getStaffRole() == Role.OWNER
        || u.getStaffRole() == Role.MANAGER
        || u.getStaffRole() == Role.CASHIER && Boolean.TRUE.equals(u.getStaffManageDelegated());
  }

  public List<Row> list(Long id) {
    User u = actor(id);
    if (!manages(u)) throw error("当前岗位没有人员管理权限");
    return em
        .createQuery(
            "select u from User u where u.role=1 and u.restaurantId=:r order by u.id", User.class)
        .setParameter("r", u.getRestaurantId())
        .setMaxResults(200)
        .getResultList()
        .stream()
        .map(Row::of)
        .toList();
  }

  public Row change(Long targetId, Change dto, Long actorId) {
    long restaurant = RestaurantContext.requireId();
    em.find(Restaurant.class, restaurant, LockModeType.PESSIMISTIC_WRITE);
    User a = actor(actorId);
    if (targetId == null || targetId.equals(actorId)) throw error("不能修改自己的岗位或状态");
    User target = em.find(User.class, targetId, LockModeType.PESSIMISTIC_WRITE);
    if (target == null
        || !Integer.valueOf(1).equals(target.getRole())
        || !Objects.equals(target.getRestaurantId(), restaurant)) throw error("目标员工不属于本餐厅");
    if (dto == null || dto.enabled() == null || dto.delegated() == null) throw error("请填写岗位和员工状态");
    if (!canManage(
        a.getStaffRole(),
        Boolean.TRUE.equals(a.getStaffManageDelegated()),
        target.getStaffRole(),
        dto.staffRole())) throw error("不能任命、调整或撤销同级与上级岗位");
    if (dto.delegated() && dto.staffRole() != Role.CASHIER) throw error("仅前台岗位可以单独授权管理人员");
    if (a.getStaffRole() != Role.OWNER
        && !Objects.equals(Boolean.TRUE.equals(target.getStaffManageDelegated()), dto.delegated()))
      throw error("只有店长可以调整前台人员管理授权");
    String why = reason(dto.reason());
    String before = Row.of(target).toString();
    target.setStaffRole(dto.staffRole());
    target.setStaffEnabled(dto.enabled());
    target.setStaffManageDelegated(dto.delegated());
    audit(a, "员工岗位调整", target, restaurant, before + " → " + Row.of(target) + "；原因：" + why);
    return Row.of(target);
  }

  public Row owner(Long restaurant, Owner dto, Long actorId) {
    User a = em.find(User.class, actorId);
    if (a == null || !Integer.valueOf(2).equals(a.getRole())) throw error("仅平台管理员可指定或交接店长");
    if (dto == null || dto.userId() == null) throw error("请选择本餐厅员工");
    String why = reason(dto.reason());
    Restaurant r = em.find(Restaurant.class, restaurant, LockModeType.PESSIMISTIC_WRITE);
    if (r == null || !Integer.valueOf(1).equals(r.getStatus())) throw error("餐厅不存在或已停用");
    var owners =
        em.createQuery(
                "select u from User u where u.role=1 and u.restaurantId=:r and u.staffRole=:role",
                User.class)
            .setParameter("r", restaurant)
            .setParameter("role", Role.OWNER)
            .setLockMode(LockModeType.PESSIMISTIC_WRITE)
            .getResultList();
    User target = em.find(User.class, dto.userId(), LockModeType.PESSIMISTIC_WRITE);
    if (target == null
        || !Integer.valueOf(1).equals(target.getRole())
        || !Objects.equals(target.getRestaurantId(), restaurant)
        || Boolean.FALSE.equals(target.getStaffEnabled())) throw error("请选择本餐厅已启用的员工账号");
    for (User old : owners)
      if (!old.getId().equals(target.getId())) {
        old.setStaffRole(null);
        old.setStaffManageDelegated(false);
        audit(a, "店长交接", old, restaurant, "撤销原店长，待重新分配岗位；" + why);
      }
    target.setStaffRole(Role.OWNER);
    target.setStaffManageDelegated(false);
    audit(a, "店长任命", target, restaurant, "指定本餐厅店长；" + why);
    return Row.of(target);
  }

  private String reason(String s) {
    if (s == null || s.isBlank() || s.length() > 200) throw error("请填写200字以内操作原因");
    return s.trim();
  }

  private void audit(User a, String action, User target, Long r, String summary) {
    AuditLog l =
        new AuditLog(
            a.getId(),
            a.getNickname() == null ? "用户" : a.getNickname(),
            a.getRole(),
            action,
            "员工",
            target.getId(),
            target.getNickname() == null ? "员工" : target.getNickname(),
            summary,
            LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
    l.setRestaurantId(r);
    logs.save(l);
  }

  private BusinessException error(String m) {
    return new BusinessException(m);
  }
}
