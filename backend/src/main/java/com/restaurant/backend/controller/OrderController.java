package com.restaurant.backend.controller;


import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.OrderDTO;
import com.restaurant.backend.entity.Orders;
import com.restaurant.backend.service.OrderService;
import com.restaurant.backend.dto.OrderVO;
import com.restaurant.backend.dto.OrderStatisticsVO;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {


    private final OrderService orderService;


    public OrderController(OrderService orderService){

        this.orderService = orderService;

    }

    //当前登录顾客创建订单
    @PostMapping
    public Result<OrderVO> create(
            @RequestBody OrderDTO dto,
            Authentication authentication
    ){


        Long userId =
                (Long) authentication.getPrincipal();


        return Result.success(
                orderService.createOrder(
                        dto,
                        userId
                )
        );

    }

    //当前登录顾客查询自己的订单
    @GetMapping("/my")
    public Result<List<OrderVO>> myOrders(
            Authentication authentication
    ){


        Long userId =
                (Long) authentication.getPrincipal();


        return Result.success(
                orderService.getMyOrders(userId)
        );

    }

    //查询全部订单
    @GetMapping
    public Result<List<OrderVO>> getAll(){

        return Result.success(
                orderService.getAllOrders()
        );
    }

    //商家根据订单标识查询订单
    @GetMapping("/code/{orderCode}")
    public OrderVO getByCode(
            @PathVariable String orderCode
    ){

        return orderService.getOrderByCode(orderCode);

    }

    //商家查询全局最近订单
    @GetMapping("/recent")
    public List<OrderVO> recent(){

        return orderService.getRecentOrders();

    }

    // 商家查看全部订单
    @GetMapping("/manage")
    public List<OrderVO> manage(){

        return orderService.getManageOrders();

    }

    //商家查看待处理订单
    @GetMapping("/manage/wait")
    public List<OrderVO> waitOrders(){


        return orderService.getWaitOrders();

    }

    //商家查看制作中订单
    @GetMapping("/manage/making")
    public List<OrderVO> makingOrders(){


        return orderService.getMakingOrders();

    }

    //商家查看完成订单
    @GetMapping("/manage/finished")
    public List<OrderVO> finishedOrders(){


        return orderService.getFinishedOrders();

    }

    //商家查看取消订单
    @GetMapping("/manage/cancel")
    public List<OrderVO> cancelOrders(){


        return orderService.getCancelOrders();

    }

    //商家订单统计
    @GetMapping("/manage/statistics")
    public OrderStatisticsVO statistics(){

        return orderService.getOrderStatistics();

    }

    //根据状态查询订单
    @GetMapping("/status/{status}")
    public List<OrderVO> status(
            @PathVariable Integer status){

        return orderService.getOrdersByStatus(status);

    }

    //查询订单详情
    @GetMapping("/{id}")
    public OrderVO detail(
            @PathVariable Long id){

        return orderService.getOrderById(id);

    }

    //支付订单
    //当前登录顾客支付自己的订单
    @PutMapping("/{id}/pay")
    public OrderVO pay(
            @PathVariable Long id,
            Authentication authentication
    ){


        Long userId =
                (Long) authentication.getPrincipal();


        return orderService.payOrder(
                id,
                userId
        );

    }


    //商家接单
    @PutMapping("/{id}/accept")
    public OrderVO accept(
            @PathVariable Long id){

        return orderService.acceptOrder(id);

    }


    //完成订单
    @PutMapping("/{id}/finish")
    public OrderVO finish(
            @PathVariable Long id){

        return orderService.finishOrder(id);

    }


    //当前登录顾客取消自己的订单
    @PutMapping("/{id}/cancel")
    public OrderVO cancel(
            @PathVariable Long id,
            Authentication authentication
    ){


        Long userId =
                (Long) authentication.getPrincipal();


        return orderService.cancelOrder(
                id,
                userId
        );

    }

}
