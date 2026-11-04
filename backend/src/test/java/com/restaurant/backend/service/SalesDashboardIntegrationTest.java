package com.restaurant.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.restaurant.backend.entity.*;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.util.JwtUtil;
import java.time.LocalDateTime;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** 使用真实JPQL、安全链和内存数据库验证时间边界及权限。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SalesDashboardIntegrationTest extends com.restaurant.backend.restaurant.RestaurantFixture {
  @Autowired OrdersRepository orders;
  @Autowired OrderItemRepository items;
  @Autowired DishRepository dishes;
  @Autowired CategoryRepository categories;
  @Autowired UserRepository users;
  @Autowired JwtUtil jwt;
  @Autowired MockMvc mvc;

  @Test
  void queryExcludesUnpaidCancelledFutureAndOutOfRangeOrders() {
    LocalDateTime end = LocalDateTime.of(2026, 10, 22, 12, 0);
    LocalDateTime start = end.minusDays(1);
    sale(start, 1);
    sale(start.plusHours(1), 2);
    sale(start.plusHours(2), 3);
    sale(start.plusHours(3), 0);
    sale(start.plusHours(4), 4);
    sale(start.minusNanos(1000000), 1);
    sale(end, 1);
    sale(end.plusHours(1), 1);
    orders.flush();
    var result = items.findSalesLines(start, end);
    assertEquals(3, result.size());
    assertTrue(result.stream().allMatch(row -> row.categoryIdSnapshot() != null));
  }

  @Test
  void endpointRequiresOnlyMerchantAndValidRange() throws Exception {
    mvc.perform(get("/api/analytics/sales")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/analytics/sales").header("Authorization", token(0)))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/analytics/sales").header("Authorization", token(2)))
        .andExpect(status().isForbidden());
    String token = token(1);
    mvc.perform(get("/api/analytics/sales?days=7").header("Authorization", token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.days").value(7));
    mvc.perform(get("/api/analytics/sales?days=365").header("Authorization", token))
        .andExpect(status().isBadRequest());
  }

  private String token(int role) {
    User user = new User();
    user.setOpenid("dashboard-" + role);
    user.setRole(role);
    if (Integer.valueOf(1).equals(role))
      user.setStaffRole(com.restaurant.backend.staff.StaffPermissions.Role.OWNER);
    user.setRestaurantId(1L);
    return "Bearer " + jwt.generateToken(users.saveAndFlush(user));
  }

  private void sale(LocalDateTime time, int status) {
    Category category = new Category();
    category.setName("测试分类");
    category.setStatus(0);
    categories.saveAndFlush(category);
    Dish dish = new Dish();
    dish.setName("测试菜品");
    dish.setCategory(category);
    dish.setPrice(99.0);
    dish.setStatus(0);
    dishes.saveAndFlush(dish);
    Orders order = new Orders();
    order.setStatus(status);
    order.setOrderType(1);
    order.setTotalPrice(20.0);
    order.setItems(new ArrayList<>());
    OrderItem item = new OrderItem();
    item.setDish(dish);
    item.setOrders(order);
    item.setDishName("成交时名称");
    item.setPrice(10.0);
    item.setQuantity(2);
    item.setCategoryIdSnapshot(category.getId());
    item.setCategoryNameSnapshot("成交时分类");
    order.getItems().add(item);
    orders.saveAndFlush(order);
    order.setCreateTime(time);
    orders.saveAndFlush(order);
  }
}
