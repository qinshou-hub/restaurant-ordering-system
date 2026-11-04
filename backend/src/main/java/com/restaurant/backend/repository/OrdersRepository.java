package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Orders;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrdersRepository extends RestaurantOwnedRepository<Orders> {

  /** 状态变更先锁定订单，防止付款、取消、接单互相覆盖。 */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "select o from Orders o where o.id = :id and o.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()}")
  Optional<Orders> findByIdForUpdate(@Param("id") Long id);

  @Query(
      "select o from Orders o where o.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} order by o.createTime desc limit 5")
  List<Orders> findTop5ByOrderByCreateTimeDesc();

  @Query(
      "select (count(o)>0) from Orders o where o.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and o.orderCode=:orderCode")
  boolean existsByOrderCode(String orderCode);

  // 按照状态查询
  @Query(
      "select o from Orders o where o.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and o.status=:status")
  List<Orders> findByStatus(Integer status);

  // 根据标识查询订单
  @Query(
      "select o from Orders o where o.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and o.orderCode=:orderCode")
  Orders findByOrderCode(String orderCode);

  // 商家订单按照创建时间倒序
  @Query(
      "select o from Orders o where o.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} order by o.createTime desc")
  List<Orders> findAllByOrderByCreateTimeDesc();

  // 统计状态数量
  @Query(
      "select count(o) from Orders o where o.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and o.status=:status")
  long countByStatus(Integer status);

  // 待处理订单
  @Query(
      "select o from Orders o where o.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and o.status=:status order by o.createTime desc")
  List<Orders> findByStatusOrderByCreateTimeDesc(Integer status);

  // 根据用户ID查询订单，按创建时间倒序
  @Query(
      "select o from Orders o where o.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and o.user.id=:userId order by o.createTime desc")
  List<Orders> findByUser_IdOrderByCreateTimeDesc(Long userId);

  // 根据订单ID和所属用户ID查询订单
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "select o from Orders o where o.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and o.id=:orderId and o.user.id=:userId")
  Optional<Orders> findByIdAndUser_Id(Long orderId, Long userId);

  @Query(
      "select o from Orders o where o.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and o.user.id=:userId and o.clientRequestId=:clientRequestId")
  Optional<Orders> findByUser_IdAndClientRequestId(Long userId, String clientRequestId);
}
