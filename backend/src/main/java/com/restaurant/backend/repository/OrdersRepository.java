package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Orders;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrdersRepository extends JpaRepository<Orders, Long> {

  /** 状态变更先锁定订单，防止付款、取消、接单互相覆盖。 */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select o from Orders o where o.id = :id")
  Optional<Orders> findByIdForUpdate(@Param("id") Long id);

  List<Orders> findTop5ByOrderByCreateTimeDesc();

  boolean existsByOrderCode(String orderCode);

  // 按照状态查询
  List<Orders> findByStatus(Integer status);

  // 根据标识查询订单
  Orders findByOrderCode(String orderCode);

  // 商家订单按照创建时间倒序
  List<Orders> findAllByOrderByCreateTimeDesc();

  // 统计状态数量
  long countByStatus(Integer status);

  // 待处理订单
  List<Orders> findByStatusOrderByCreateTimeDesc(Integer status);

  // 根据用户ID查询订单，按创建时间倒序
  List<Orders> findByUser_IdOrderByCreateTimeDesc(Long userId);

  // 根据订单ID和所属用户ID查询订单
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<Orders> findByIdAndUser_Id(Long orderId, Long userId);

  Optional<Orders> findByUser_IdAndClientRequestId(Long userId, String clientRequestId);
}
