package com.restaurant.backend.repository;


import com.restaurant.backend.entity.Orders;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrdersRepository
        extends JpaRepository<Orders, Long> {


    //按照状态查询
    List<Orders> findByStatus(Integer status);

    //根据标识查询订单
    Orders findByOrderCode(String orderCode);

    //商家订单按照创建时间倒序
    List<Orders> findAllByOrderByCreateTimeDesc();


    //统计状态数量
    long countByStatus(Integer status);


    //待处理订单
    List<Orders> findByStatusOrderByCreateTimeDesc(Integer status);

    //查询最新订单（使取消订单后订单号不紊乱)
    Orders findTopByOrderCodeStartingWithOrderByIdDesc(
            String prefix
    );

    //根据用户ID查询订单，按创建时间倒序
    List<Orders> findByUser_IdOrderByCreateTimeDesc(Long userId);

    //根据订单ID和所属用户ID查询订单
    Optional<Orders> findByIdAndUser_Id(
            Long orderId,
            Long userId
    );

    Optional<Orders> findByUser_IdAndClientRequestId(
            Long userId,
            String clientRequestId
    );

}
