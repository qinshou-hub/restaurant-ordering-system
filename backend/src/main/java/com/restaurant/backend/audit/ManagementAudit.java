package com.restaurant.backend.audit;

import com.restaurant.backend.entity.*;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.AuditLogRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.aop.Advisor;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.StaticMethodMatcherPointcut;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 集中维护需要审计的写操作和字段白名单，不序列化请求、实体或响应。 拦截器在业务事务外层开启同一个事务，审计失败也回滚业务；原图片事务补偿仍然生效。 */
@Configuration(proxyBeanMethods = false)
public class ManagementAudit {
  public record Operation(
      String action, Class<?> entity, String type, String nameField, boolean create) {}

  private static final Map<String, Operation> OPERATIONS = operations();

  private static Map<String, Operation> operations() {
    Map<String, Operation> result = new LinkedHashMap<>();
    register(result, "DishService", Dish.class, "菜品", "名称", "addDish", "新增菜品", true);
    register(result, "DishService", Dish.class, "菜品", "名称", "updateDish", "修改菜品", false);
    register(result, "DishService", Dish.class, "菜品", "名称", "upDish", "上架菜品", false);
    register(result, "DishService", Dish.class, "菜品", "名称", "downDish", "下架菜品", false);
    register(result, "CategoryService", Category.class, "分类", "名称", "addCategory", "新增分类", true);
    register(
        result, "CategoryService", Category.class, "分类", "名称", "updateCategory", "修改分类", false);
    register(result, "CategoryService", Category.class, "分类", "名称", "upCategory", "启用分类", false);
    register(result, "CategoryService", Category.class, "分类", "名称", "downCategory", "停用分类", false);
    register(
        result, "CategoryService", Category.class, "分类", "名称", "sortCategories", "分类排序", false);
    register(
        result,
        "RestaurantTableService",
        RestaurantTable.class,
        "餐桌",
        "名称",
        "addTable",
        "新增餐桌",
        true);
    register(
        result,
        "RestaurantTableService",
        RestaurantTable.class,
        "餐桌",
        "名称",
        "updateTable",
        "修改餐桌",
        false);
    register(
        result,
        "RestaurantTableService",
        RestaurantTable.class,
        "餐桌",
        "名称",
        "upTable",
        "启用餐桌",
        false);
    register(
        result,
        "RestaurantTableService",
        RestaurantTable.class,
        "餐桌",
        "名称",
        "downTable",
        "停用餐桌",
        false);
    register(
        result,
        "RestaurantConfigService",
        RestaurantConfig.class,
        "餐厅设置",
        "名称",
        "updateConfig",
        "修改用餐模式",
        false);
    register(
        result, "DishPackageService", Dish.class, "套餐", "名称", "saveManagerConfig", "保存套餐配置", false);
    register(result, "DishImageService", Dish.class, "菜品图片", "名称", "uploadImage", "上传菜品图片", false);
    register(result, "DishImageService", Dish.class, "菜品图片", "名称", "deleteImage", "删除菜品图片", false);
    register(
        result, "DishImageService", Dish.class, "菜品图片", "名称", "reorderImages", "菜品图片排序", false);
    register(result, "OrderService", Orders.class, "订单", "订单编号", "acceptOrder", "商家接单", false);
    register(result, "OrderService", Orders.class, "订单", "订单编号", "finishOrder", "商家完成订单", false);
    register(result, "UserService", User.class, "用户", "昵称", "updateUserRole", "修改用户角色", false);
    return Collections.unmodifiableMap(result);
  }

  private static void register(
      Map<String, Operation> map,
      String service,
      Class<?> entity,
      String type,
      String name,
      String method,
      String action,
      boolean create) {
    map.put(
        "com.restaurant.backend.service." + service + "#" + method,
        new Operation(action, entity, type, name, create));
  }

  public static List<String> actions() {
    return java.util.stream.Stream.concat(
            OPERATIONS.values().stream().map(Operation::action),
            java.util.stream.Stream.of(
                "员工岗位调整", "店长交接", "店长任命", "后厨确认出餐", "后厨确认退菜", "餐厅定位配置", "餐厅配置", "账号餐厅分配", "堂食代点",
                "堂食核对接单", "堂食拒绝批次", "堂食开台", "堂食入桌", "堂食加菜", "堂食申请结账", "堂食完成批次", "堂食退菜", "堂食解除结账",
                "堂食确认收款", "堂食取消开台", "堂食结束用餐", "餐厅布局保存", "餐厅布局发布"))
        .toList();
  }

  @Bean
  Advisor managementAuditAdvisor(
      org.springframework.beans.factory.ObjectProvider<jakarta.persistence.EntityManagerFactory>
          factories,
      org.springframework.beans.factory.ObjectProvider<AuditLogRepository> repositories,
      org.springframework.beans.factory.ObjectProvider<PlatformTransactionManager> managers) {
    var pointcut =
        new StaticMethodMatcherPointcut() {
          @Override
          public boolean matches(Method method, Class<?> targetClass) {
            return OPERATIONS.containsKey(targetClass.getName() + "#" + method.getName());
          }
        };
    var advisor =
        new DefaultPointcutAdvisor(
            pointcut,
            (org.aopalliance.intercept.MethodInterceptor)
                invocation -> {
                  var authentication = SecurityContextHolder.getContext().getAuthentication();
                  // 无会话的内部调用/测试不冒充商家。公开写入口仍必须通过 SecurityConfig。
                  if (authentication == null
                      || !authentication.isAuthenticated()
                      || !(authentication.getPrincipal() instanceof Long actorId))
                    return invocation.proceed();
                  var operation =
                      OPERATIONS.get(
                          invocation.getThis().getClass().getName()
                              + "#"
                              + invocation.getMethod().getName());
                  // Advisor 在容器早期注册，持久层依赖必须延迟到真正调用时获取。
                  EntityManager em =
                      org.springframework.orm.jpa.SharedEntityManagerCreator
                          .createSharedEntityManager(factories.getObject());
                  return new TransactionTemplate(managers.getObject())
                      .execute(
                          status -> {
                            // 角色变更按ID顺序锁住双方并重新核对管理员身份，防止两个管理员
                            // 同时互相降权，或请求通过认证后仍使用已经被撤销的权限。
                            if (operation.entity() == User.class) {
                              Long target = targetId(operation, invocation);
                              var ids = new TreeSet<Long>();
                              ids.add(actorId);
                              if (target != null) ids.add(target);
                              for (Long userId : ids) {
                                User locked =
                                    em.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE);
                                if (locked != null)
                                  em.refresh(locked, LockModeType.PESSIMISTIC_WRITE);
                              }
                            }
                            User actor = em.find(User.class, actorId);
                            if (actor == null || (actor.getRole() != 1 && actor.getRole() != 2))
                              throw new BusinessException("当前身份不允许执行管理操作");
                            if (operation.entity() == User.class && actor.getRole() != 2)
                              throw new BusinessException("只有管理员可以修改用户角色");
                            if (operation.entity() != User.class && actor.getRole() != 1)
                              throw new BusinessException("平台管理员不能执行商家经营操作");
                            Long id = targetId(operation, invocation);
                            Map<String, String> before =
                                operation.create() ? Map.of() : snapshot(em, operation, id, true);
                            Object result = proceed(invocation);
                            if (operation.create()) id = resultId(result);
                            // 查询前显式刷新，使批量删除、排序、新建子项都被准确捕获。
                            em.flush();
                            Map<String, String> after = snapshot(em, operation, id, false);
                            AuditLog entry =
                                new AuditLog(
                                    actorId,
                                    limit(actor.getNickname(), 100),
                                    actor.getRole(),
                                    operation.action(),
                                    operation.type(),
                                    id,
                                    limit(after.getOrDefault(operation.nameField(), "全部分类"), 200),
                                    changes(before, after),
                                    LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
                            entry.setRestaurantId(
                                com.restaurant.backend.restaurant.RestaurantContext.current());
                            repositories.getObject().save(entry);
                            return result;
                          });
                });
    // 必须先于 @Transactional advice：两者使用 REQUIRED，数据库改动与日志一起提交。
    advisor.setOrder(-100);
    return advisor;
  }

  private static Object proceed(MethodInvocation invocation) {
    try {
      return invocation.proceed();
    } catch (RuntimeException | Error e) {
      throw e;
    } catch (Throwable e) {
      throw new IllegalStateException("管理操作执行失败", e);
    }
  }

  private static Long targetId(Operation op, MethodInvocation call) {
    if (op.create() || op.action().equals("分类排序")) return null;
    if (op.entity() == RestaurantConfig.class)
      return com.restaurant.backend.restaurant.RestaurantContext.requireId();
    return call.getArguments()[0] instanceof Long id ? id : null;
  }

  private static Long resultId(Object result) {
    try {
      return (Long) result.getClass().getMethod("getId").invoke(result);
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException("审计对象没有ID", e);
    }
  }

  /** 所有快照均显式列出字段；用户身份凭据、手机号、订单备注、文件路径绝不读取。 */
  private static Map<String, String> snapshot(
      EntityManager em, Operation op, Long id, boolean lock) {
    Map<String, String> fields = new LinkedHashMap<>();
    if (op.action().equals("分类排序")) {
      var categories =
          em.createQuery(
                  "select c from Category c where c.restaurantId=:restaurant order by c.id",
                  Category.class)
              .setParameter(
                  "restaurant", com.restaurant.backend.restaurant.RestaurantContext.requireId())
              .getResultList();
      for (Category c : categories) {
        if (lock) em.refresh(c, LockModeType.PESSIMISTIC_WRITE);
        put(fields, "分类#" + c.getId() + "顺序", c.getSortOrder());
      }
      return fields;
    }
    if (id == null) return fields;
    Object entity;
    if (com.restaurant.backend.restaurant.RestaurantOwned.class.isAssignableFrom(op.entity())) {
      var query =
          em.createQuery(
                  "select e from "
                      + op.entity().getSimpleName()
                      + " e where e.id=:id and e.restaurantId=:restaurant",
                  op.entity())
              .setParameter("id", id)
              .setParameter(
                  "restaurant", com.restaurant.backend.restaurant.RestaurantContext.requireId());
      if (lock) query.setLockMode(LockModeType.PESSIMISTIC_WRITE);
      entity = query.getResultList().stream().findFirst().orElse(null);
      if (entity == null) throw new BusinessException("对象不存在或不属于当前餐厅");
    } else {
      entity =
          lock
              ? em.find(op.entity(), id, LockModeType.PESSIMISTIC_WRITE)
              : em.find(op.entity(), id);
    }
    if (entity == null) return fields; // 参数错误由原业务校验；失败不落日志。
    if (entity instanceof com.restaurant.backend.restaurant.RestaurantOwned owned
        && !Objects.equals(
            owned.getRestaurantId(),
            com.restaurant.backend.restaurant.RestaurantContext.requireId()))
      throw new BusinessException("对象不存在或不属于当前餐厅");
    if (entity instanceof Dish d) {
      put(fields, "名称", d.getName());
      put(fields, "价格", d.getPrice());
      put(fields, "状态", d.getStatus());
      put(fields, "商品类型", d.getDishType());
      put(fields, "分类ID", d.getCategory() == null ? null : d.getCategory().getId());
      put(fields, "简介内容", d.getDescription());
      put(fields, "详细描述内容", d.getDetailDescription());
      put(fields, "封面内容", d.getImageUrl());
      if (op.type().equals("套餐")) packageFields(em, id, fields);
      if (op.type().equals("菜品图片")) {
        var images =
            em.createQuery(
                    "select i from DishImage i where i.dish.id = :id order by i.sortOrder, i.id",
                    DishImage.class)
                .setParameter("id", id)
                .getResultList();
        put(fields, "图片顺序（首张为封面）", images.stream().map(DishImage::getId).toList());
      }
    } else if (entity instanceof Category c) {
      put(fields, "名称", c.getName());
      put(fields, "状态", c.getStatus());
      put(fields, "排序", c.getSortOrder());
    } else if (entity instanceof RestaurantTable t) {
      put(fields, "名称", t.getTableName());
      put(fields, "桌号", t.getTableCode());
      put(fields, "状态", t.getStatus());
    } else if (entity instanceof RestaurantConfig c) {
      put(fields, "名称", "餐厅设置");
      put(fields, "用餐模式", c.getOrderMode());
    } else if (entity instanceof Orders o) {
      put(fields, "订单编号", o.getOrderCode());
      put(fields, "状态", o.getStatus());
    } else if (entity instanceof User u) {
      put(fields, "昵称", u.getNickname());
      put(fields, "角色", u.getRole());
      put(fields, "餐厅ID", u.getRestaurantId());
    }
    return fields;
  }

  private static void packageFields(EntityManager em, Long id, Map<String, String> fields) {
    var groups =
        em.createQuery(
                "select g from DishPackageGroup g where g.packageDish.id = :id order by g.id",
                DishPackageGroup.class)
            .setParameter("id", id)
            .getResultList();
    for (var g : groups) {
      String prefix = "分组#" + g.getId();
      put(fields, prefix + "名称", g.getName());
      put(fields, prefix + "状态", g.getStatus());
      put(fields, prefix + "必选数量", g.getRequiredQuantity());
      put(fields, prefix + "排序", g.getSortOrder());
    }
    var options =
        em.createQuery(
                "select o from DishPackageOption o where o.group.packageDish.id = :id order by o.id",
                DishPackageOption.class)
            .setParameter("id", id)
            .getResultList();
    for (var o : options) {
      String prefix = "选项#" + o.getId();
      put(fields, prefix + "分组ID", o.getGroup().getId());
      put(fields, prefix + "菜品ID", o.getOptionDish().getId());
      put(fields, prefix + "加价", o.getAdditionalPrice());
      put(fields, prefix + "状态", o.getStatus());
      put(fields, prefix + "排序", o.getSortOrder());
    }
  }

  private static void put(Map<String, String> map, String key, Object value) {
    map.put(key, value == null ? "" : String.valueOf(value));
  }

  static String changes(Map<String, String> before, Map<String, String> after) {
    Set<String> keys = new LinkedHashSet<>(before.keySet());
    keys.addAll(after.keySet());
    List<String> lines = new ArrayList<>();
    for (String key : keys) {
      String oldValue = before.get(key), newValue = after.get(key);
      if (Objects.equals(oldValue, newValue)) continue;
      if (key.endsWith("内容")) {
        lines.add(
            key
                + "已变更（"
                + (oldValue == null ? 0 : oldValue.length())
                + "字 → "
                + (newValue == null ? 0 : newValue.length())
                + "字）");
      } else lines.add(key + "：" + limit(oldValue, 200) + " → " + limit(newValue, 200));
    }
    if (lines.isEmpty()) return "保存成功，字段未变化";
    String summary = String.join("\n", lines);
    // MySQL TEXT 最多 65535 字节；控制字符数并明确标记截断，避免大套餐导致业务保存失败。
    return summary.length() <= 12000
        ? summary
        : summary.substring(0, 12000) + "\n（摘要过长，已截断；共" + lines.size() + "项变更）";
  }

  static String limit(String value, int max) {
    if (value == null || value.isBlank()) return "（无）";
    String safe = value.replaceAll("[\\p{Cntrl}]", " ");
    return safe.length() > max ? safe.substring(0, max - 1) + "…" : safe;
  }
}
