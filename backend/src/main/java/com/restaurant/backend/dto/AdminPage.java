package com.restaurant.backend.dto;

import java.util.List;
import org.springframework.data.domain.Page;

/** 稳定的分页响应，不直接暴露 Spring 内部分页结构。 */
public record AdminPage<T>(List<T> items, int page, int size, long total, int totalPages) {
  public static <T> AdminPage<T> of(Page<T> page) {
    return new AdminPage<>(
        page.getContent(),
        page.getNumber(),
        page.getSize(),
        page.getTotalElements(),
        page.getTotalPages());
  }
}
