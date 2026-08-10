package com.restaurant.backend.repository;

import com.restaurant.backend.entity.RestaurantTable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RestaurantTableRepository
        extends JpaRepository<
        RestaurantTable,
        Long
        > {

    /**
     * 根据标准化后的餐桌编号查询。
     */
    RestaurantTable findByTableCode(
            String tableCode
    );

    /**
     * 顾客查询已启用餐桌。
     */
    RestaurantTable findByTableCodeAndStatus(
            String tableCode,
            Integer status
    );

    /**
     * 商家按照ID正序查询全部餐桌。
     */
    List<RestaurantTable>
    findAllByOrderByIdAsc();

}