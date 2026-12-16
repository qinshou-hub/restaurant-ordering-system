package com.restaurant.backend.dishimport;

import com.restaurant.backend.common.DishType;
import java.util.List;

/** 一行已通过格式校验的菜品导入数据；rowNumber 为 Excel 中从 1 开始的行号。 */
public record DishImportRow(
    int rowNumber,
    String categoryName,
    String dishName,
    Double price,
    String description,
    String detailDescription,
    String imageUrl,
    DishType dishType) {}

record DishImportParseResult(
    List<DishImportRow> rows, List<DishImportErrorVO> errors, int totalRows) {}
