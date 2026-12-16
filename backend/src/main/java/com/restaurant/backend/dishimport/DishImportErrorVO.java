package com.restaurant.backend.dishimport;

/** 行级校验错误；column 为空表示整行或工作表级问题。 */
public record DishImportErrorVO(int row, String column, String message) {}
