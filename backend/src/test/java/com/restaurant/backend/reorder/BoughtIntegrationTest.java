package com.restaurant.backend.reorder;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.restaurant.backend.common.DishType;
import com.restaurant.backend.entity.*;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.util.JwtUtil;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = "spring.datasource.url=jdbc:h2:mem:bought-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class BoughtIntegrationTest extends com.restaurant.backend.restaurant.RestaurantFixture {
  @Autowired MockMvc mvc;
  @Autowired JwtUtil jwt;
  @Autowired UserRepository users;
  @Autowired OrdersRepository orders;
  @Autowired DishRepository dishes;
  @Autowired CategoryRepository categories;
  @Autowired OrderItemRepository items;
  @Autowired EntityManager em;
  @Autowired BoughtService service;
  User customer, other, merchant, admin;
  Category category;

  @BeforeEach
  void setup() {
    customer = user(0);
    other = user(0);
    merchant = user(1);
    admin = user(2);
    category = new Category();
    category.setName("测试菜类");
    category.setStatus(1);
    category.setSortOrder(0);
    categories.saveAndFlush(category);
  }

  User user(int role) {
    var user = new User();
    user.setOpenid("bought-private-" + UUID.randomUUID());
    user.setNickname("购买测试");
    user.setRole(role);
    if (Integer.valueOf(1).equals(role))
      user.setStaffRole(com.restaurant.backend.staff.StaffPermissions.Role.OWNER);
    user.setRestaurantId(1L);
    return users.saveAndFlush(user);
  }

  String bearer(User user) {
    return "Bearer " + jwt.generateToken(user);
  }

  Dish dish(String name, double price) {
    var dish = new Dish();
    dish.setName(name);
    dish.setPrice(price);
    dish.setCategory(category);
    dish.setStatus(1);
    return dishes.saveAndFlush(dish);
  }

  Orders order(User user, int status, int minute) {
    var order = new Orders();
    order.setUser(user);
    order.setStatus(status);
    order.setOrderType(1);
    order.setTotalPrice(25.0);
    order.setItems(new ArrayList<>());
    orders.saveAndFlush(order);
    order.setCreateTime(LocalDateTime.of(2026, 10, 22, 12, minute));
    return orders.saveAndFlush(order);
  }

  OrderItem line(Orders order, Dish dish, String name, double price, int quantity) {
    var line = new OrderItem();
    line.setOrders(order);
    line.setDish(dish);
    line.setDishName(name);
    line.setPrice(price);
    line.setQuantity(quantity);
    return items.saveAndFlush(line);
  }

  @Test
  void latestPaidOrderAndDistinctOrderCountsExcludeUnpaidCancelledAndOtherUsers() {
    var d = dish("当前菜名", 12.0);
    var first = order(customer, 1, 1);
    line(first, d, "旧菜名", 12.0, 3);
    line(first, d, "旧菜名", 12.0, 2);
    var latest = order(customer, 3, 2);
    line(latest, d, "旧菜名", 12.0, 1);
    line(order(customer, 0, 5), d, "未支付", 12, 1);
    line(order(customer, 4, 6), d, "已取消", 12, 1);
    line(order(other, 3, 9), d, "其他人的菜", 12, 1);
    var result = service.history(customer.getId());
    assertEquals(latest.getId(), result.latest().orderId());
    assertEquals(1, result.latest().items().size());
    assertEquals(2, result.dishes().getFirst().boughtCount());
    assertEquals("当前菜名", result.dishes().getFirst().name());
    assertEquals("旧菜名", result.latest().items().getFirst().historicalName());
  }

  @Test
  void emptyHistoryIsEmptyAndVirtualCategoryIsNotStoredInMerchantCategories() throws Exception {
    assertNull(service.history(customer.getId()).latest());
    assertTrue(service.history(customer.getId()).dishes().isEmpty());
    mvc.perform(
            post("/api/categories")
                .header("Authorization", bearer(merchant))
                .contentType("application/json")
                .content("{\"name\":\"买过\"}"))
        .andExpect(status().isBadRequest());
    mvc.perform(get("/api/categories/menu"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].name").value("测试菜类"));
    assertEquals(1, categories.count());
  }

  @Test
  void changedPricesAndUnavailableDishesProduceSafePreviewWithoutCreatingOrder() {
    var current = dish("现菜名", 18);
    var down = dish("下架菜", 15);
    var latest = order(customer, 2, 1);
    var old = line(latest, current, "原菜名", 12, 2);
    line(latest, down, "下架菜", 15, 1);
    line(latest, null, "已移除菜品", 8, 1);
    down.setStatus(0);
    dishes.saveAndFlush(down);
    long before = orders.count();
    var result = service.preview(customer.getId(), latest.getId());
    assertEquals(new BigDecimal("36.00"), result.currentTotal());
    assertTrue(result.items().getFirst().available());
    assertEquals(new BigDecimal("18.00"), result.items().getFirst().price());
    assertFalse(result.items().get(1).available());
    assertFalse(result.items().get(2).available());
    assertTrue(
        result.differences().stream()
            .anyMatch(text -> text.contains("12.00") && text.contains("18.00")));
    assertEquals(before, orders.count());
    assertEquals(12.0, items.findById(old.getId()).orElseThrow().getPrice());
  }

  @Test
  void disabledCategoryBlocksReorderEvenIfDishIsStillOnSale() {
    var d = dish("仍上架", 12);
    var order = order(customer, 3, 1);
    line(order, d, "仍上架", 12, 1);
    category.setStatus(0);
    categories.saveAndFlush(category);
    assertFalse(service.preview(customer.getId(), order.getId()).items().getFirst().available());
    assertFalse(service.history(customer.getId()).dishes().getFirst().available());
  }

  @Test
  void packageReusesExactHistoricalDishAndGroupButUsesCurrentOptionIdAndPrice() {
    var base = dish("套餐", 20);
    base.setDishType(DishType.PACKAGE);
    dishes.saveAndFlush(base);
    var selected = dish("当前配菜", 10);
    var group = new DishPackageGroup();
    group.setPackageDish(base);
    group.setName("主食");
    group.setStatus(1);
    group.setRequiredQuantity(1);
    em.persist(group);
    var option = new DishPackageOption();
    option.setGroup(group);
    option.setOptionDish(selected);
    option.setStatus(1);
    option.setAdditionalPrice(new BigDecimal("2.00"));
    em.persist(option);
    em.flush();
    // 在售套餐必须至少有一个启用的0元选项，历史加价选项不一定是默认选项。
    var freeDish = dish("默认配菜", 8);
    var free = new DishPackageOption();
    free.setGroup(group);
    free.setOptionDish(freeDish);
    free.setStatus(1);
    free.setAdditionalPrice(BigDecimal.ZERO);
    em.persist(free);
    em.flush();
    var order = order(customer, 3, 1);
    var old = line(order, base, "套餐", 21.5, 2);
    var snapshot = new OrderItemOption();
    snapshot.setOrderItem(old);
    snapshot.setPackageGroupId(group.getId());
    snapshot.setSelectedDishId(selected.getId());
    snapshot.setGroupName("主食");
    snapshot.setSelectedDishName("历史配菜");
    snapshot.setAdditionalPrice(new BigDecimal("1.50"));
    snapshot.setQuantity(1);
    snapshot.setSortOrder(0);
    em.persist(snapshot);
    em.flush();
    var preview = service.preview(customer.getId(), order.getId());
    var entry = preview.items().getFirst();
    assertTrue(entry.available());
    assertEquals(new BigDecimal("22.00"), entry.price());
    assertEquals(new BigDecimal("44.00"), preview.currentTotal());
    assertEquals(option.getId(), entry.selections().getFirst().optionId());
    assertEquals(selected.getId(), entry.selections().getFirst().dishId());
    assertTrue(preview.differences().stream().anyMatch(text -> text.contains("加价")));
    group.setRequiredQuantity(2);
    em.flush();
    var changed = service.preview(customer.getId(), order.getId()).items().getFirst();
    assertFalse(changed.available());
    assertTrue(changed.reason().contains("数量"));
    group.setRequiredQuantity(1);
    option.setStatus(0);
    em.flush();
    assertFalse(service.preview(customer.getId(), order.getId()).items().getFirst().available());
  }

  @Test
  void privateEndpointsRequireCustomerAndCannotReadSomeoneElsesOrders() throws Exception {
    var foreign = order(other, 3, 1);
    line(foreign, dish("他人的菜", 12), "他人的菜", 12, 1);
    for (String url :
        List.of("/api/orders/bought", "/api/orders/" + foreign.getId() + "/reorder-preview")) {
      mvc.perform(get(url)).andExpect(status().isUnauthorized());
      for (User denied : List.of(merchant, admin))
        mvc.perform(get(url).header("Authorization", bearer(denied)))
            .andExpect(status().isForbidden());
    }
    mvc.perform(
            get("/api/orders/" + foreign.getId() + "/reorder-preview")
                .header("Authorization", bearer(customer)))
        .andExpect(status().isBadRequest());
    mvc.perform(
            get("/api/orders/bought?userId=" + other.getId())
                .header("Authorization", bearer(customer)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.latest").doesNotExist())
        .andExpect(jsonPath("$.data.dishes").isEmpty());
  }

  @Test
  void unpaidAndCancelledOrdersCannotBeUsedAsReorderSources() throws Exception {
    for (int state : new int[] {0, 4}) {
      var order = order(customer, state, state);
      line(order, dish("测试", 12), "测试", 12, 1);
      mvc.perform(
              get("/api/orders/" + order.getId() + "/reorder-preview")
                  .header("Authorization", bearer(customer)))
          .andExpect(status().isBadRequest());
    }
  }
}
