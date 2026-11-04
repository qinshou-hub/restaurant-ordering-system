package com.restaurant.backend.restaurant;

/** 每次请求独立的餐厅范围；缺少上下文必须拒绝，绝不退回全库查询。 */
public final class RestaurantContext {
  private static final ThreadLocal<Long> CURRENT = new ThreadLocal<>();

  private RestaurantContext() {}

  public static Long current() {
    return CURRENT.get();
  }

  public static long requireId() {
    Long id = CURRENT.get();
    if (id == null || id <= 0)
      throw new com.restaurant.backend.exception.BusinessException("请先选择餐厅或联系管理员分配餐厅");
    return id;
  }

  public static void set(Long id) {
    if (id == null) CURRENT.remove();
    else CURRENT.set(id);
  }
}
