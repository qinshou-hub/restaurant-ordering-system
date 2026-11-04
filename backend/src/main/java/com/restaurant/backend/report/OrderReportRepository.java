package com.restaurant.backend.report;

import com.restaurant.backend.entity.Orders;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.*;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.stereotype.Repository;

/** 标量投影避免加载顾客实体；先限制订单数量，再批量读取商品和套餐快照，禁止集合分页。 */
@Repository
public class OrderReportRepository {
  public record Summary(
      Long id,
      LocalDateTime createTime,
      Integer status,
      Double totalPrice,
      Integer orderType,
      String orderCode,
      String tableCode) {}

  public record ItemLine(Long orderId, Long id, String name, Double price, Integer quantity) {}

  public record OptionLine(
      Long itemId,
      String groupName,
      String dishName,
      java.math.BigDecimal price,
      Integer quantity) {}

  private final EntityManager em;

  public OrderReportRepository(EntityManager em) {
    this.em = em;
  }

  public long count(OrderQueryFilter filter) {
    var cb = em.getCriteriaBuilder();
    var query = cb.createQuery(Long.class);
    var root = query.from(Orders.class);
    query.select(cb.count(root)).where(conditions(cb, root, filter));
    return em.createQuery(query).getSingleResult();
  }

  public List<Summary> summaries(OrderQueryFilter filter, int offset, int size) {
    var cb = em.getCriteriaBuilder();
    var query = cb.createQuery(Summary.class);
    var root = query.from(Orders.class);
    query
        .select(
            cb.construct(
                Summary.class,
                root.get("id"),
                root.get("createTime"),
                root.get("status"),
                root.get("totalPrice"),
                root.get("orderType"),
                root.get("orderCode"),
                root.get("tableCode")))
        .where(conditions(cb, root, filter))
        .orderBy(cb.desc(root.get("createTime")), cb.desc(root.get("id")));
    return em.createQuery(query).setFirstResult(offset).setMaxResults(size).getResultList();
  }

  private Predicate[] conditions(CriteriaBuilder cb, Root<Orders> root, OrderQueryFilter f) {
    List<Predicate> conditions = new ArrayList<>();
    conditions.add(
        cb.equal(
            root.get("restaurantId"),
            com.restaurant.backend.restaurant.RestaurantContext.requireId()));
    if (f.from() != null)
      conditions.add(cb.greaterThanOrEqualTo(root.get("createTime"), f.from().atStartOfDay()));
    if (f.to() != null)
      conditions.add(cb.lessThan(root.get("createTime"), f.to().plusDays(1).atStartOfDay()));
    if (f.status() != null) conditions.add(cb.equal(root.get("status"), f.status()));
    if (f.orderType() != null) conditions.add(cb.equal(root.get("orderType"), f.orderType()));
    if (f.orderId() != null) conditions.add(cb.equal(root.get("id"), f.orderId()));
    // 桌号以订单快照为准；只兼容旧堂食订单缺少 tableCode 的情况，不读取餐桌当前名称。
    Expression<String> displayCode =
        cb.<String>selectCase()
            .when(
                cb.and(
                    cb.equal(root.get("orderType"), 0),
                    cb.isNotNull(root.get("tableCode")),
                    cb.notEqual(root.get("tableCode"), "")),
                root.get("tableCode"))
            .otherwise(root.get("orderCode"));
    if (!f.code().isEmpty()) conditions.add(cb.equal(displayCode, f.code()));
    return conditions.toArray(Predicate[]::new);
  }

  public long itemCount(List<Long> orderIds) {
    return em.createQuery(
            "select count(i) from OrderItem i where i.orders.restaurantId = :restaurant and i.orders.id in :ids",
            Long.class)
        .setParameter("restaurant", com.restaurant.backend.restaurant.RestaurantContext.requireId())
        .setParameter("ids", orderIds)
        .getSingleResult();
  }

  public List<ItemLine> items(List<Long> orderIds) {
    return em.createQuery(
            "select new com.restaurant.backend.report.OrderReportRepository$ItemLine(i.orders.id, i.id, i.dishName, i.price, i.quantity) from OrderItem i where i.orders.restaurantId = :restaurant and i.orders.id in :ids order by i.orders.id, i.id",
            ItemLine.class)
        .setParameter("restaurant", com.restaurant.backend.restaurant.RestaurantContext.requireId())
        .setParameter("ids", orderIds)
        .getResultList();
  }

  public List<OptionLine> options(List<Long> orderIds) {
    return em.createQuery(
            "select new com.restaurant.backend.report.OrderReportRepository$OptionLine(o.orderItem.id, o.groupName, o.selectedDishName, o.additionalPrice, o.quantity) from OrderItemOption o where o.orderItem.orders.restaurantId = :restaurant and o.orderItem.orders.id in :ids order by o.orderItem.id, o.sortOrder, o.id",
            OptionLine.class)
        .setParameter("restaurant", com.restaurant.backend.restaurant.RestaurantContext.requireId())
        .setParameter("ids", orderIds)
        .getResultList();
  }

  public long optionCount(List<Long> orderIds) {
    return em.createQuery(
            "select count(o) from OrderItemOption o where o.orderItem.orders.restaurantId = :restaurant and o.orderItem.orders.id in :ids",
            Long.class)
        .setParameter("restaurant", com.restaurant.backend.restaurant.RestaurantContext.requireId())
        .setParameter("ids", orderIds)
        .getSingleResult();
  }
}
