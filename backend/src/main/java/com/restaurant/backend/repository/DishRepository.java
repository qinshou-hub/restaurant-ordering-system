package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Dish;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DishRepository
        extends JpaRepository<Dish, Long> {

    /**
     * 顾客查询全部真正可见的菜品。
     *
     * 条件：
     * 菜品已上架
     * AND
     * 所属分类已启用
     */
    @Query("""
            select d
            from Dish d
            where d.status = 1
              and d.category.status = 1
            order by d.id asc
            """)
    List<Dish> findAvailableDishes();

    /**
     * 顾客查询指定分类下真正可见的菜品。
     *
     * 这里同时检查：
     * 菜品状态
     * 分类状态
     */
    @Query("""
            select d
            from Dish d
            where d.category.id = :categoryId
              and d.status = 1
              and d.category.status = 1
            order by d.id asc
            """)
    List<Dish> findAvailableDishesByCategory(
            @Param("categoryId")
            Long categoryId
    );

    /**
     * 顾客查询指定菜品详情。
     *
     * 同时校验菜品已上架、分类已启用，
     * 并一次性读取分类，避免详情转换时额外查询。
     */
    @Query("""
            select d
            from Dish d
            join fetch d.category c
            where d.id = :id
              and d.status = 1
              and c.status = 1
            """)
    Optional<Dish> findAvailableDetailById(
            @Param("id")
            Long id
    );

    /**
     * 下单时批量取得当前真正可售的菜品。
     *
     * 使用悲观读锁，使菜品状态和价格在订单事务完成前保持稳定，
     * 同时一次性读取分类，避免购物车逐项查询。
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
            select d
            from Dish d
            join fetch d.category c
            where d.id in :ids
              and d.status = 1
              and c.status = 1
            """)
    List<Dish> findAvailableForOrderByIdIn(
            @Param("ids")
            List<Long> ids
    );

    /**
     * 商家查询指定菜品完整资料。
     *
     * 商家可以读取下架菜品和停用分类中的菜品。
     */
    @Query("""
            select d
            from Dish d
            left join fetch d.category
            where d.id = :id
            """)
    Optional<Dish> findManagerDetailById(
            @Param("id")
            Long id
    );

    /**
     * 图片写操作锁定菜品，串行处理数量、顺序和封面。
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select d
            from Dish d
            where d.id = :id
            """)
    Optional<Dish> findByIdForImageUpdate(
            @Param("id")
            Long id
    );

    /**
     * 商家查询全部菜品。
     */
    List<Dish> findAllByOrderByIdAsc();

}
