package com.restaurant.backend.layout;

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
import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional
public class DiningLayoutService {
  public record Element(
      String id,
      String kind,
      Long tableId,
      String label,
      double x,
      double y,
      double width,
      double height,
      int rotation,
      String shape) {}

  public record Floor(String id, String name, List<Element> elements) {}

  public record Plan(List<Floor> floors) {}

  public record Command(Long revision, Plan plan) {}

  public record Snapshot(long revision, Plan plan, boolean published) {}

  private final DiningLayoutRepository layouts;
  private final RestaurantTableRepository tables;
  private final UserRepository users;
  private final AuditLogRepository logs;
  private final EntityManager em;
  private final JsonMapper json = new JsonMapper();

  public DiningLayoutService(
      DiningLayoutRepository layouts,
      RestaurantTableRepository tables,
      UserRepository users,
      AuditLogRepository logs,
      EntityManager em) {
    this.layouts = layouts;
    this.tables = tables;
    this.users = users;
    this.logs = logs;
    this.em = em;
  }

  private User actor(Long id, boolean edit) {
    User u = users.findById(id).orElseThrow(() -> error("请重新登录"));
    if (!Integer.valueOf(1).equals(u.getRole())
        || !Objects.equals(u.getRestaurantId(), RestaurantContext.requireId())
        || Boolean.FALSE.equals(u.getStaffEnabled())) throw error("无权操作此餐厅布局");
    var a = edit ? StaffPermissions.Action.TABLE_MANAGE : StaffPermissions.Action.BILL_VIEW;
    if (!StaffPermissions.actions(u.getStaffRole()).contains(a)) throw error("当前岗位没有布局权限");
    if (edit) {
      var config = em.find(RestaurantConfig.class, RestaurantContext.requireId());
      if (config == null || !Integer.valueOf(0).equals(config.getOrderMode()))
        throw error("仅堂食模式可编辑餐厅布局");
    }
    return u;
  }

  public Snapshot read(Long userId, boolean draft) {
    actor(userId, draft);
    var doc = layouts.findById(RestaurantContext.requireId()).orElse(null);
    String raw = doc == null ? null : draft ? doc.getDraft() : doc.getPublished();
    return new Snapshot(
        doc == null ? 0 : doc.getRevision(),
        decode(raw),
        doc != null && doc.getPublished() != null);
  }

  public Snapshot save(Long userId, Command command, boolean publish) {
    User u = actor(userId, true);
    long restaurant = RestaurantContext.requireId();
    // 餐厅行锁也覆盖首次创建，避免两个空草稿同时覆盖。
    if (em.find(Restaurant.class, restaurant, LockModeType.PESSIMISTIC_WRITE) == null)
      throw error("餐厅不存在");
    var doc = em.find(DiningLayout.class, restaurant, LockModeType.PESSIMISTIC_WRITE);
    if (doc == null) {
      doc = new DiningLayout();
      doc.setRestaurantId(restaurant);
    }
    if (command == null || command.revision() == null || command.revision() != doc.getRevision())
      throw error("布局已被其他人修改，请先重新加载，避免覆盖");
    validate(
        command.plan(),
        tables.findAllByOrderByIdAsc().stream()
            .map(RestaurantTable::getId)
            .collect(java.util.stream.Collectors.toSet()));
    String value = json.writeValueAsString(command.plan());
    doc.setDraft(value);
    if (publish) doc.setPublished(value);
    doc.setRevision(doc.getRevision() + 1);
    layouts.saveAndFlush(doc);
    var log =
        new AuditLog(
            u.getId(),
            u.getNickname() == null ? "未命名员工" : u.getNickname(),
            u.getRole(),
            publish ? "餐厅布局发布" : "餐厅布局保存",
            "DINING_LAYOUT",
            restaurant,
            "餐厅平面布局",
            "布局版本 " + doc.getRevision() + "，楼层 " + command.plan().floors().size(),
            LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
    log.setRestaurantId(restaurant);
    logs.save(log);
    return new Snapshot(doc.getRevision(), command.plan(), doc.getPublished() != null);
  }

  private Plan decode(String raw) {
    return raw == null ? new Plan(List.of()) : json.readValue(raw, Plan.class);
  }

  static void validate(Plan p, Set<Long> ownTables) {
    if (p == null || p.floors() == null || p.floors().size() > 20) throw error("最多支持20个楼层");
    Set<String> floors = new HashSet<>(), names = new HashSet<>(), ids = new HashSet<>();
    Set<Long> used = new HashSet<>();
    int count = 0;
    for (var f : p.floors()) {
      if (f == null
          || !key(f.id())
          || !floors.add(f.id())
          || f.name() == null
          || f.name().isBlank()
          || f.name().length() > 30
          || !names.add(f.name().trim())
          || f.elements() == null) throw error("楼层名称或标识不正确、重复");
      for (var e : f.elements()) {
        if (++count > 1000) throw error("总图形数量不能超过1000");
        if (e == null
            || !key(e.id())
            || !ids.add(e.id())
            || !Set.of("TABLE", "WALL", "STAIRS", "ENTRY", "TEXT")
                .contains(e.kind() == null ? "" : e.kind())) throw error("布局图形类型或标识不正确");
        if (!Double.isFinite(e.x())
            || !Double.isFinite(e.y())
            || !Double.isFinite(e.width())
            || !Double.isFinite(e.height())
            || e.x() < 0
            || e.y() < 0
            || e.width() < 10
            || e.height() < 10
            || e.x() + e.width() > 1000
            || e.y() + e.height() > 700
            || !Set.of(0, 90, 180, 270).contains(e.rotation())) throw error("图形超出画布或尺寸不正确");
        if (e.label() != null && e.label().length() > 40) throw error("图形文字最多40字");
        if ("TABLE".equals(e.kind())) {
          if (e.tableId() == null || !ownTables.contains(e.tableId()) || !used.add(e.tableId()))
            throw error("餐桌不存在、属于其他餐厅或被重复布置");
          if (!Set.of("RECT", "ROUND").contains(e.shape() == null ? "" : e.shape()))
            throw error("餐桌形状不正确");
        } else if (e.tableId() != null) throw error("建筑元素不能绑定餐桌");
      }
    }
  }

  private static boolean key(String s) {
    return s != null && s.matches("[A-Za-z0-9_-]{1,60}");
  }

  private static BusinessException error(String s) {
    return new BusinessException(s);
  }
}
