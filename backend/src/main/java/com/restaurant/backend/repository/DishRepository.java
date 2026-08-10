package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Dish;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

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
     * 商家查询全部菜品。
     */
    List<Dish> findAllByOrderByIdAsc();

}