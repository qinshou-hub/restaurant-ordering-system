package com.restaurant.backend.restaurant;

import com.restaurant.backend.entity.*;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.*;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 平台管理只修改档案、模式和账号归属，不获得商家经营操作权限。 */
@Service
@Transactional
public class RestaurantAdminService {
  private final RestaurantRepository restaurants;
  private final RestaurantConfigRepository configs;
  private final UserRepository users;
  private final AuditLogRepository logs;
  private final EntityManager em;

  public record RestaurantRow(Long id, String name, Integer status, Integer orderMode) {}

  public record RestaurantInput(String name, Integer status, Integer orderMode) {}

  public RestaurantAdminService(
      RestaurantRepository restaurants,
      RestaurantConfigRepository configs,
      UserRepository users,
      AuditLogRepository logs,
      EntityManager em) {
    this.restaurants = restaurants;
    this.configs = configs;
    this.users = users;
    this.logs = logs;
    this.em = em;
  }

  @Transactional(readOnly = true)
  public List<RestaurantRow> list() {
    return restaurants.findAllByOrderByIdAsc().stream()
        .map(
            r ->
                new RestaurantRow(
                    r.getId(),
                    r.getName(),
                    r.getStatus(),
                    configs.findById(r.getId()).map(RestaurantConfig::getOrderMode).orElse(null)))
        .toList();
  }

  public RestaurantRow save(Long id, RestaurantInput dto, Long actorId) {
    User actor = requireAdmin(actorId);
    if (dto == null
        || dto.name() == null
        || dto.name().isBlank()
        || dto.name().trim().length() > 100
        || !Set.of(0, 1).contains(dto.status() == null ? -1 : dto.status())
        || !Set.of(0, 1).contains(dto.orderMode() == null ? -1 : dto.orderMode()))
      throw new BusinessException("请填写餐厅名称、有效状态和经营模式");
    Restaurant r =
        id == null
            ? new Restaurant()
            : em.find(Restaurant.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (r == null) throw new BusinessException("餐厅不存在");
    RestaurantConfig c =
        id == null
            ? new RestaurantConfig()
            : configs.findById(id).orElseThrow(() -> new BusinessException("餐厅配置缺失"));
    if (id != null && (!Objects.equals(c.getOrderMode(), dto.orderMode()) || dto.status() == 0)) {
      // 锁定读取使用数据库最新状态，不受 MySQL REPEATABLE READ 旧快照影响。
      var pending =
          em.createQuery(
                  "select o from Orders o where o.restaurantId=:r and o.status in (0,1,2)",
                  Orders.class)
              .setParameter("r", id)
              .setLockMode(LockModeType.PESSIMISTIC_WRITE)
              .setMaxResults(1)
              .getResultList();
      if (!pending.isEmpty()) throw new BusinessException("存在未完成订单，不能切换经营模式或停用餐厅");
      var activeDining =
          em.createQuery(
                  "select b from DiningBill b where b.restaurantId=:r and b.state in ('OPEN','LOCKED','SETTLED')",
                  com.restaurant.backend.dining.DiningBill.class)
              .setParameter("r", id)
              .setLockMode(LockModeType.PESSIMISTIC_WRITE)
              .setMaxResults(1)
              .getResultList();
      if (!activeDining.isEmpty()) throw new BusinessException("存在尚未结束的堂食用餐，不能切换经营模式或停用餐厅");
    }
    String before =
        id == null ? "新建" : r.getName() + " / 状态 " + r.getStatus() + " / 模式 " + c.getOrderMode();
    r.setName(dto.name().trim());
    r.setStatus(dto.status());
    r = restaurants.saveAndFlush(r);
    c.setId(r.getId());
    c.setOrderMode(dto.orderMode());
    configs.save(c);
    log(
        actor,
        "餐厅配置",
        "餐厅",
        r.getId(),
        r.getName(),
        r.getId(),
        before + " → " + r.getName() + " / 状态 " + r.getStatus() + " / 模式 " + c.getOrderMode());
    return new RestaurantRow(r.getId(), r.getName(), r.getStatus(), c.getOrderMode());
  }

  public User assign(Long targetId, Integer role, Long restaurantId, Long actorId) {
    if (targetId == null || targetId.equals(actorId)) throw new BusinessException("不能修改自己的角色或餐厅归属");
    if (role == null || !Set.of(0, 1, 2).contains(role)) throw new BusinessException("用户角色参数错误");
    for (Long id : new TreeSet<>(List.of(actorId, targetId))) {
      User u = em.find(User.class, id, LockModeType.PESSIMISTIC_WRITE);
      if (u != null) em.refresh(u, LockModeType.PESSIMISTIC_WRITE);
    }
    User actor = requireAdmin(actorId);
    User target = users.findById(targetId).orElseThrow(() -> new BusinessException("用户不存在"));
    if (role == 1) {
      if (restaurantId == null) throw new BusinessException("商家必须分配所属餐厅");
      Restaurant r = em.find(Restaurant.class, restaurantId, LockModeType.PESSIMISTIC_READ);
      if (r == null || !Integer.valueOf(1).equals(r.getStatus()))
        throw new BusinessException("请选择已启用的餐厅");
    } else if (restaurantId != null) throw new BusinessException("顾客与管理员不能绑定餐厅");
    String before = "角色 " + target.getRole() + " / 餐厅 " + target.getRestaurantId();
    target.setRole(role);
    if (role != 1 || !Objects.equals(target.getRestaurantId(), restaurantId)) {
      if (target.getStaffRole() == com.restaurant.backend.staff.StaffPermissions.Role.OWNER)
        throw new BusinessException("请先办理店长交接或撤销店长岗位，再修改账号餐厅归属");
      target.setStaffRole(null);
      target.setStaffManageDelegated(false);
      target.setStaffEnabled(true);
    }
    target.setRestaurantId(role == 1 ? restaurantId : null);
    users.save(target);
    log(
        actor,
        "账号餐厅分配",
        "用户",
        targetId,
        target.getNickname(),
        restaurantId,
        before + " → 角色 " + role + " / 餐厅 " + target.getRestaurantId());
    return target;
  }

  private User requireAdmin(Long id) {
    User u = users.findById(id).orElseThrow(() -> new BusinessException("管理员不存在"));
    if (!Integer.valueOf(2).equals(u.getRole())) throw new BusinessException("只有平台管理员可以操作");
    return u;
  }

  private void log(
      User actor,
      String action,
      String type,
      Long id,
      String name,
      Long restaurantId,
      String summary) {
    AuditLog log =
        new AuditLog(
            actor.getId(),
            actor.getNickname() == null ? "管理员" : actor.getNickname(),
            actor.getRole(),
            action,
            type,
            id,
            name == null ? "" : name,
            summary,
            LocalDateTime.now());
    log.setRestaurantId(restaurantId);
    logs.save(log);
  }
}
