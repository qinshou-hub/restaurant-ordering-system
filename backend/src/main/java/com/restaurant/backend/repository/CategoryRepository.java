package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import org.springframework.data.jpa.repository.Query;

public interface CategoryRepository
        extends JpaRepository<Category, Long> {

    /**
     * 顾客查询启用分类，按照ID正序。
     */
    List<Category> findByStatusOrderBySortOrderAscIdAsc(
            Integer status
    );

    /**
     * 商家查询全部分类，按照ID正序。
     */
    List<Category> findAllByOrderBySortOrderAscIdAsc();

    @Query("select coalesce(max(c.sortOrder), -1) from Category c")
    Integer findMaxSortOrder();

    /**
     * 新增时判断分类名称是否存在。
     */
    boolean existsByNameIgnoreCase(
            String name
    );

    /**
     * 修改时判断名称是否被其他分类使用。
     */
    boolean existsByNameIgnoreCaseAndIdNot(
            String name,
            Long id
    );

}
