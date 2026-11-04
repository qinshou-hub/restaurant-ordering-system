package com.restaurant.backend.reorder;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
public class BoughtRepository {
  public record Summary(Long id, LocalDateTime createTime, Double total) {}

  public record Count(Long dishId, long boughtCount, LocalDateTime lastTime) {}

  public record Line(Long id, Long dishId, String name, Double price, Integer quantity) {}

  public record Option(
      Long itemId,
      Long groupId,
      Long dishId,
      String groupName,
      String name,
      java.math.BigDecimal additionalPrice,
      Integer quantity) {}

  private final EntityManager em;

  public BoughtRepository(EntityManager em) {
    this.em = em;
  }

  public Summary latest(Long userId) {
    return em
        .createQuery(
            "select new com.restaurant.backend.reorder.BoughtRepository$Summary(o.id,o.createTime,o.totalPrice) from Orders o where o.restaurantId=:restaurant and o.user.id=:user and o.status in (1,2,3) order by o.createTime desc,o.id desc",
            Summary.class)
        .setParameter("user", userId)
        .setMaxResults(1)
        .setParameter("restaurant", com.restaurant.backend.restaurant.RestaurantContext.requireId())
        .getResultList()
        .stream()
        .findFirst()
        .orElse(null);
  }

  public Summary owned(Long userId, Long orderId) {
    return em
        .createQuery(
            "select new com.restaurant.backend.reorder.BoughtRepository$Summary(o.id,o.createTime,o.totalPrice) from Orders o where o.restaurantId=:restaurant and o.id=:id and o.user.id=:user and o.status in (1,2,3)",
            Summary.class)
        .setParameter("id", orderId)
        .setParameter("user", userId)
        .setParameter("restaurant", com.restaurant.backend.restaurant.RestaurantContext.requireId())
        .getResultList()
        .stream()
        .findFirst()
        .orElse(null);
  }

  public List<Count> counts(Long userId) {
    return em.createQuery(
            "select new com.restaurant.backend.reorder.BoughtRepository$Count(d.id,count(distinct o.id),max(o.createTime)) from OrderItem i join i.orders o join i.dish d where o.restaurantId=:restaurant and o.user.id=:user and o.status in (1,2,3) group by d.id order by max(o.createTime) desc,count(distinct o.id) desc,d.id",
            Count.class)
        .setParameter("user", userId)
        .setMaxResults(30)
        .setParameter("restaurant", com.restaurant.backend.restaurant.RestaurantContext.requireId())
        .getResultList();
  }

  public List<Line> lines(Long orderId) {
    return em.createQuery(
            "select new com.restaurant.backend.reorder.BoughtRepository$Line(i.id,d.id,i.dishName,i.price,i.quantity) from OrderItem i left join i.dish d where i.orders.restaurantId=:restaurant and i.orders.id=:id order by i.id",
            Line.class)
        .setParameter("id", orderId)
        .setMaxResults(101)
        .setParameter("restaurant", com.restaurant.backend.restaurant.RestaurantContext.requireId())
        .getResultList();
  }

  public List<Option> options(Long orderId) {
    return em.createQuery(
            "select new com.restaurant.backend.reorder.BoughtRepository$Option(o.orderItem.id,o.packageGroupId,o.selectedDishId,o.groupName,o.selectedDishName,o.additionalPrice,o.quantity) from OrderItemOption o where o.orderItem.orders.restaurantId=:restaurant and o.orderItem.orders.id=:id order by o.orderItem.id,o.sortOrder,o.id",
            Option.class)
        .setParameter("id", orderId)
        .setMaxResults(1001)
        .setParameter("restaurant", com.restaurant.backend.restaurant.RestaurantContext.requireId())
        .getResultList();
  }
}
