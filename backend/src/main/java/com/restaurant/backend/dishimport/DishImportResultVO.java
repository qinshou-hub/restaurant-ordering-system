package com.restaurant.backend.dishimport;

import java.util.List;

/** 批量导入结果；失败时 createdCategories 和 createdDishes 始终为 0。 */
public record DishImportResultVO(
    boolean success,
    int totalRows,
    int createdCategories,
    int createdDishes,
    List<DishImportErrorVO> errors) {}
