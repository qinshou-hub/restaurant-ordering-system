package com.restaurant.backend.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.restaurant.backend.common.OrderStatus;
import com.restaurant.backend.common.UserRole;
import com.restaurant.backend.dto.OrderDTO;
import com.restaurant.backend.dto.OrderItemDTO;
import com.restaurant.backend.entity.*;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.service.OrderService;
import com.restaurant.backend.util.JwtUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 使用真实安全链和独立数据库验证越权、状态规则及金额，所有数据随测试回滚。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SecurityRegressionTest extends com.restaurant.backend.restaurant.RestaurantFixture {
  @Autowired MockMvc mvc;
  @Autowired JwtUtil jwt;
  @Autowired UserRepository users;
  @Autowired OrdersRepository orders;
  @Autowired CategoryRepository categories;
  @Autowired DishRepository dishes;
  @Autowired DishPackageGroupRepository groups;
  @Autowired DishPackageOptionRepository options;
  @Autowired OrderService orderService;
  @Autowired RestaurantConfigRepository configs;
  private User customer;
  private User merchant;

  @BeforeAll
  void initializeRestaurant() {
    RestaurantConfig config = new RestaurantConfig();
    config.setId(1L);
    config.setOrderMode(1);
    assertEquals(1L, configs.saveAndFlush(config).getId());
  }

  @BeforeEach
  void setup() {
    customer = user("test-customer", UserRole.CUSTOMER);
    merchant = user("test-merchant", UserRole.MERCHANT);
  }

  @Test
  void publicMenuDoesNotRequireLogin() throws Exception {
    mvc.perform(get("/api/categories/menu")).andExpect(status().isOk());
  }

  @Test
  void managementRequiresLogin() throws Exception {
    mvc.perform(get("/api/dishes/manage")).andExpect(status().isUnauthorized());
  }

  @Test
  void customerCannotReadMerchantOrdersOrOcr() throws Exception {
    mvc.perform(get("/api/orders/manage").header("Authorization", bearer(customer)))
        .andExpect(status().isForbidden());
    mvc.perform(post("/api/ocr/recognize").header("Authorization", bearer(customer)))
        .andExpect(status().isForbidden());
  }

  @Test
  void merchantCannotGrantRoles() throws Exception {
    mvc.perform(get("/api/admin/users").header("Authorization", bearer(merchant)))
        .andExpect(status().isForbidden());
  }

  @Test
  void changedDatabaseRoleOverridesOldToken() throws Exception {
    String oldToken = bearer(merchant);
    merchant.setRole(UserRole.CUSTOMER);
    users.saveAndFlush(merchant);
    mvc.perform(get("/api/orders/manage").header("Authorization", oldToken))
        .andExpect(status().isForbidden());
  }

  @Test
  void invalidTokenDoesNotCauseServerError() throws Exception {
    mvc.perform(get("/api/users/me").header("Authorization", "Bearer malformed"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void mockLoginAbsentOutsideDevelopment() throws Exception {
    mvc.perform(
            post("/api/users/mock-login")
                .contentType("application/json")
                .content("{\"openid\":\"test-merchant\"}"))
        .andExpect(status().isNotFound());
  }

  @Test
  void malformedJsonIsBadRequest() throws Exception {
    mvc.perform(
            post("/api/orders")
                .header("Authorization", bearer(customer))
                .contentType("application/json")
                .content("{"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void customerCannotCancelAnotherCustomersOrder() throws Exception {
    Orders order = order(user("another-customer", UserRole.CUSTOMER), OrderStatus.WAIT_PAY);
    mvc.perform(
            put("/api/orders/" + order.getId() + "/cancel")
                .header("Authorization", bearer(customer)))
        .andExpect(status().isBadRequest());
    assertEquals(OrderStatus.WAIT_PAY, orders.findById(order.getId()).orElseThrow().getStatus());
  }

  @Test
  void mockPaymentCannotMarkOrderPaidInTestOrProduction() throws Exception {
    Orders order = order(customer, OrderStatus.WAIT_PAY);
    mvc.perform(
            put("/api/orders/" + order.getId() + "/pay").header("Authorization", bearer(customer)))
        .andExpect(status().isBadRequest());
    assertEquals(OrderStatus.WAIT_PAY, order.getStatus());
  }

  @Test
  void makingOrderCannotBeCancelled() {
    Orders order = order(customer, OrderStatus.MAKING);
    assertThrows(
        BusinessException.class, () -> orderService.cancelOrder(order.getId(), customer.getId()));
    assertEquals(OrderStatus.MAKING, order.getStatus());
  }

  @Test
  void unpaidOrderCannotBeAccepted() {
    Orders order = order(customer, OrderStatus.WAIT_PAY);
    assertThrows(BusinessException.class, () -> orderService.acceptOrder(order.getId()));
  }

  @Test
  void pricesAreRecalculatedAndCreationIsIdempotent() {
    Dish dish = dish(0.1);
    OrderDTO request = request(dish, "price-regression", 3);
    var first = orderService.createOrder(request, customer.getId());
    var snapshot = orders.findById(first.getId()).orElseThrow().getItems().get(0);
    assertEquals(dish.getCategory().getId(), snapshot.getCategoryIdSnapshot());
    assertEquals(dish.getCategory().getName(), snapshot.getCategoryNameSnapshot());
    assertEquals(0.3, first.getTotalPrice());
    assertEquals(first.getId(), orderService.createOrder(request, customer.getId()).getId());
    assertEquals(String.format("T%03d", first.getId()), first.getOrderCode());
  }

  @Test
  void pickupNumbersAreUniqueAcrossCustomers() {
    Dish dish = dish(12.0);
    var first = orderService.createOrder(request(dish, "pickup-one", 1), customer.getId());
    var second =
        orderService.createOrder(request(dish, "pickup-two", 1), user("third-customer", 0).getId());
    assertNotEquals(first.getOrderCode(), second.getOrderCode());
  }

  @Test
  void historicalPickupNumberDoesNotCollideWithNewOrder() {
    Dish dish = dish(12.0);
    Orders historical = order(customer, OrderStatus.FINISHED);
    historical.setOrderCode(String.format("T%03d", historical.getId() + 1));
    orders.saveAndFlush(historical);
    var created = orderService.createOrder(request(dish, "historical-code", 1), customer.getId());
    assertNotEquals(historical.getOrderCode(), created.getOrderCode());
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  void concurrentAcceptsCannotBothSucceed() throws Exception {
    Orders order = order(customer, OrderStatus.PAID);
    var executor = Executors.newFixedThreadPool(2);
    CountDownLatch start = new CountDownLatch(1);
    java.util.concurrent.Callable<Boolean> accept =
        () -> {
          com.restaurant.backend.restaurant.RestaurantContext.set(1L);
          assertTrue(start.await(10, TimeUnit.SECONDS));
          try {
            orderService.acceptOrder(order.getId());
            return true;
          } catch (BusinessException error) {
            return false;
          }
        };
    try {
      var first = executor.submit(accept);
      var second = executor.submit(accept);
      start.countDown();
      int successes =
          (first.get(15, TimeUnit.SECONDS) ? 1 : 0) + (second.get(15, TimeUnit.SECONDS) ? 1 : 0);
      assertEquals(1, successes);
      assertEquals(OrderStatus.MAKING, orders.findById(order.getId()).orElseThrow().getStatus());
    } finally {
      executor.shutdownNow();
      orders.deleteById(order.getId());
      users.deleteById(customer.getId());
      users.deleteById(merchant.getId());
    }
  }

  @Test
  void rejectsOverlongRemarkAndUnavailableDish() {
    Dish dish = dish(12.0);
    OrderDTO request = request(dish, "invalid-order", 1);
    request.setRemark("x".repeat(201));
    assertThrows(
        BusinessException.class, () -> orderService.createOrder(request, customer.getId()));
    request.setRemark("");
    dish.setStatus(0);
    dishes.saveAndFlush(dish);
    assertThrows(
        BusinessException.class, () -> orderService.createOrder(request, customer.getId()));
  }

  @Test
  void packagePriceUsesServerConfigurationAndRejectsIncompleteSelection() {
    Dish packageDish = dish(25.0);
    packageDish.setDishType(com.restaurant.backend.common.DishType.PACKAGE);
    dishes.saveAndFlush(packageDish);
    Dish optionDish = dish(10.0);
    DishPackageGroup group = new DishPackageGroup();
    group.setPackageDish(packageDish);
    group.setName("主食");
    group.setRequiredQuantity(2);
    groups.saveAndFlush(group);
    DishPackageOption option = new DishPackageOption();
    option.setGroup(group);
    option.setOptionDish(optionDish);
    option.setAdditionalPrice(new java.math.BigDecimal("5.00"));
    options.saveAndFlush(option);
    var selected = new com.restaurant.backend.dto.OrderItemOptionDTO();
    selected.setGroupId(group.getId());
    selected.setOptionId(option.getId());
    selected.setQuantity(2);
    OrderDTO request = request(packageDish, "package-price", 1);
    request.getItems().get(0).setPackageSelections(List.of(selected));
    assertEquals(35.0, orderService.createOrder(request, customer.getId()).getTotalPrice());
    request.setClientRequestId("package-incomplete");
    selected.setQuantity(1);
    assertThrows(
        BusinessException.class, () -> orderService.createOrder(request, customer.getId()));
  }

  @Test
  void publicMenuKeepsExistingPackageJsonField() throws Exception {
    Dish dish = dish(12.0);
    mvc.perform(get("/api/categories/menu"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].dishes[0].id").value(dish.getId()))
        .andExpect(jsonPath("$.data[0].dishes[0].package").value(false));
  }

  private User user(String openid, int role) {
    User user = new User();
    user.setOpenid(openid);
    user.setRole(role);
    if (Integer.valueOf(1).equals(role))
      user.setStaffRole(com.restaurant.backend.staff.StaffPermissions.Role.OWNER);
    user.setRestaurantId(1L);
    return users.saveAndFlush(user);
  }

  private String bearer(User user) {
    return "Bearer " + jwt.generateToken(user);
  }

  private Orders order(User owner, int status) {
    Orders order = new Orders();
    order.setUser(owner);
    order.setStatus(status);
    order.setOrderType(1);
    order.setTotalPrice(12.0);
    order.setItems(new ArrayList<>());
    return orders.saveAndFlush(order);
  }

  private Dish dish(double price) {
    Category category = new Category();
    category.setName("测试分类");
    category.setStatus(1);
    categories.saveAndFlush(category);
    Dish dish = new Dish();
    dish.setName("测试菜品");
    dish.setPrice(price);
    dish.setStatus(1);
    dish.setCategory(category);
    return dishes.saveAndFlush(dish);
  }

  private OrderDTO request(Dish dish, String id, int quantity) {
    OrderItemDTO item = new OrderItemDTO();
    item.setDishId(dish.getId());
    item.setQuantity(quantity);
    item.setPrice(0.01); // 客户端伪造的价格必须被忽略。
    OrderDTO dto = new OrderDTO();
    dto.setOrderType(1);
    dto.setClientRequestId(id);
    dto.setItems(List.of(item));
    return dto;
  }
}
