package com.restaurant.backend.restaurant;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.restaurant.backend.entity.*;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.util.JwtUtil;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RestaurantIsolationTest {
  @Autowired MockMvc mvc;
  @Autowired JwtUtil jwt;
  @Autowired RestaurantAdminService adminService;
  @Autowired RestaurantRepository restaurants;
  @Autowired UserRepository users;
  @Autowired CategoryRepository categories;
  @Autowired DishRepository dishes;
  @Autowired OrdersRepository orders;
  @Autowired OrderItemRepository itemRepository;
  @Autowired RestaurantTableRepository tables;
  @Autowired com.restaurant.backend.service.RestaurantTableService tableService;
  @Autowired com.restaurant.backend.report.OrderReportRepository reports;
  @Autowired com.restaurant.backend.reorder.BoughtRepository bought;
  @Autowired com.restaurant.backend.service.OrderService orderService;
  User admin, merchant, second;
  Long a, b, categoryA, categoryB;

  @BeforeEach
  void setup() {
    admin = user(2, null);
    a =
        adminService
            .save(null, new RestaurantAdminService.RestaurantInput("A店", 1, 1), admin.getId())
            .id();
    b =
        adminService
            .save(null, new RestaurantAdminService.RestaurantInput("B店", 1, 0), admin.getId())
            .id();
    merchant = user(1, a);
    second = user(1, a);
    RestaurantContext.set(a);
    categoryA = category("A菜").getId();
    RestaurantContext.set(b);
    categoryB = category("B菜").getId();
    RestaurantContext.set(null);
  }

  @AfterEach
  void clear() {
    RestaurantContext.set(null);
  }

  @Test
  void tableCodesAreUniqueWithinRestaurantNotAcrossRestaurants() {
    var input = new com.restaurant.backend.dto.RestaurantTableDTO();
    input.setTableCode(" a01 ");
    input.setTableName("大厅一号桌");
    RestaurantContext.set(a);
    var first = tableService.addTable(input);
    org.junit.jupiter.api.Assertions.assertEquals("A01", first.getTableCode());
    RestaurantContext.set(b);
    var second = tableService.addTable(input);
    org.junit.jupiter.api.Assertions.assertNotEquals(first.getId(), second.getId());
    RestaurantContext.set(a);
    org.junit.jupiter.api.Assertions.assertThrows(
        com.restaurant.backend.exception.BusinessException.class,
        () -> tableService.addTable(input));
    org.junit.jupiter.api.Assertions.assertEquals(1, tables.findAllByOrderByIdAsc().size());
  }

  User user(int role, Long restaurant) {
    User u = new User();
    u.setOpenid(java.util.UUID.randomUUID().toString());
    u.setRole(role);
    if (Integer.valueOf(1).equals(role))
      u.setStaffRole(com.restaurant.backend.staff.StaffPermissions.Role.MANAGER);
    u.setNickname("测试");
    u.setRestaurantId(restaurant);
    return users.saveAndFlush(u);
  }

  Category category(String name) {
    Category c = new Category();
    c.setName(name);
    c.setStatus(1);
    c.setSortOrder(1);
    return categories.saveAndFlush(c);
  }

  String token(User u) {
    return "Bearer " + jwt.generateToken(u);
  }

  @Test
  void currentUserReturnsBoundRestaurantNameAndRefreshesAfterRenameOrReassignment()
      throws Exception {
    String bearer = token(merchant);
    mvc.perform(get("/api/users/me").header("Authorization", bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.restaurantId").value(a))
        .andExpect(jsonPath("$.data.restaurantName").value("A店"));
    mvc.perform(get("/api/users/me").header("Authorization", bearer))
        .andExpect(jsonPath("$.data.restaurantOrderMode").value(1));
    adminService.save(a, new RestaurantAdminService.RestaurantInput("A店新名称", 1, 1), admin.getId());
    mvc.perform(get("/api/users/me").header("Authorization", bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.restaurantName").value("A店新名称"));
    adminService.save(a, new RestaurantAdminService.RestaurantInput("A店新名称", 1, 0), admin.getId());
    mvc.perform(get("/api/users/me").header("Authorization", bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.restaurantOrderMode").value(0));
    adminService.assign(merchant.getId(), 1, b, admin.getId());
    mvc.perform(get("/api/users/me").header("Authorization", bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.restaurantId").value(b))
        .andExpect(jsonPath("$.data.restaurantName").value("B店"));
    mvc.perform(get("/api/users/me").header("Authorization", bearer))
        .andExpect(jsonPath("$.data.restaurantOrderMode").value(0));
    mvc.perform(get("/api/users/me").header("Authorization", token(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.restaurantName").isEmpty());
  }

  Dish dish(Long restaurant, Long category, String name) {
    RestaurantContext.set(restaurant);
    Dish d = new Dish();
    d.setCategory(categories.findById(category).orElseThrow());
    d.setName(name);
    d.setPrice(10d);
    d.setStatus(1);
    return dishes.saveAndFlush(d);
  }

  Orders sale(Dish dish, User customer) {
    RestaurantContext.set(dish.getRestaurantId());
    Orders o = new Orders();
    o.setUser(customer);
    o.setOrderType(1);
    o.setOrderCode("T" + java.util.UUID.randomUUID().toString().substring(0, 8));
    o.setStatus(1);
    o.setTotalPrice(10d);
    o.setClientRequestId("same-request-across-stores");
    OrderItem i = new OrderItem();
    i.setDish(dish);
    i.setDishName(dish.getName());
    i.setPrice(10d);
    i.setQuantity(1);
    i.setOrders(o);
    i.setCategoryIdSnapshot(dish.getCategory().getId());
    i.setCategoryNameSnapshot(dish.getCategory().getName());
    o.setItems(new java.util.ArrayList<>(java.util.List.of(i)));
    return orders.saveAndFlush(o);
  }

  @Test
  void explicitScopeAppliesToIdsListsCountsAndWrites() {
    RestaurantContext.set(a);
    assertTrue(categories.findById(categoryB).isEmpty());
    assertEquals(1, categories.count());
    assertEquals("A菜", categories.findAll().getFirst().getName());
    Category wrong = new Category();
    wrong.setName("越权");
    wrong.setStatus(1);
    wrong.setRestaurantId(b);
    assertThrows(RuntimeException.class, () -> categories.saveAndFlush(wrong));
  }

  @Test
  void merchantCannotSpoofHeaderAndColleaguesShareRestaurant() throws Exception {
    for (User u : java.util.List.of(merchant, second))
      mvc.perform(
              get("/api/categories").header("Authorization", token(u)).header("X-Restaurant-Id", b))
          .andExpect(status().isOk())
          .andExpect(content().string(org.hamcrest.Matchers.containsString("A菜")))
          .andExpect(
              content()
                  .string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("B菜"))));
    mvc.perform(
            put("/api/categories/" + categoryB + "/down").header("Authorization", token(merchant)))
        .andExpect(status().isBadRequest());
    assertNull(RestaurantContext.current());
  }

  @Test
  void missingScopeFailsClosedAndAdminCannotOperateMerchant() throws Exception {
    mvc.perform(get("/api/categories/menu")).andExpect(status().isBadRequest());
    mvc.perform(get("/api/categories")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/categories").header("Authorization", token(admin)))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/categories/menu").header("X-Restaurant-Id", b))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("B菜")));
  }

  @Test
  void assignmentIsAtomicAndOldTokenUsesNewBinding() throws Exception {
    String old = token(merchant);
    adminService.assign(merchant.getId(), 1, b, admin.getId());
    mvc.perform(get("/api/categories").header("Authorization", old))
        .andExpect(status().isForbidden());
    merchant.setStaffRole(com.restaurant.backend.staff.StaffPermissions.Role.MANAGER);
    users.saveAndFlush(merchant);
    mvc.perform(get("/api/categories").header("Authorization", old).header("X-Restaurant-Id", a))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("B菜")));
    assertThrows(
        RuntimeException.class, () -> adminService.assign(second.getId(), 1, null, admin.getId()));
    assertThrows(
        RuntimeException.class, () -> adminService.assign(admin.getId(), 0, null, admin.getId()));
    adminService.assign(merchant.getId(), 0, null, admin.getId());
    assertNull(users.findById(merchant.getId()).orElseThrow().getRestaurantId());
    mvc.perform(get("/api/categories").header("Authorization", old))
        .andExpect(status().isForbidden());
  }

  @Test
  void pendingOrdersBlockModeChangeOnlyForTheirRestaurant() {
    RestaurantContext.set(a);
    Orders o = new Orders();
    o.setUser(user(0, null));
    o.setStatus(0);
    o.setTotalPrice(1d);
    orders.saveAndFlush(o);
    assertThrows(
        RuntimeException.class,
        () ->
            adminService.save(
                a, new RestaurantAdminService.RestaurantInput("A", 1, 0), admin.getId()));
    assertEquals(
        1,
        adminService
            .save(b, new RestaurantAdminService.RestaurantInput("B", 1, 1), admin.getId())
            .orderMode());
  }

  @Test
  void ordersReportsHistorySalesAndExportStayInsideRestaurant() throws Exception {
    User customer = user(0, null);
    Dish da = dish(a, categoryA, "A专属商品"), db = dish(b, categoryB, "B专属商品");
    Orders oa = sale(da, customer), ob = sale(db, customer);
    // 同一顾客在两店使用相同幂等编号不冲突。
    RestaurantContext.set(a);
    assertEquals(1, orders.count());
    assertTrue(orders.findById(ob.getId()).isEmpty());
    assertEquals(
        oa.getId(),
        orders
            .findByUser_IdAndClientRequestId(customer.getId(), "same-request-across-stores")
            .orElseThrow()
            .getId());
    var filter =
        new com.restaurant.backend.report.OrderQueryFilter(null, null, null, null, null, null);
    assertEquals(1, reports.count(filter));
    assertEquals(
        java.util.List.of("A专属商品"),
        reports.items(java.util.List.of(oa.getId(), ob.getId())).stream()
            .map(com.restaurant.backend.report.OrderReportRepository.ItemLine::name)
            .toList());
    assertEquals(oa.getId(), bought.latest(customer.getId()).id());
    assertNull(bought.owned(customer.getId(), ob.getId()));
    assertTrue(bought.lines(ob.getId()).isEmpty());
    assertEquals(1, bought.counts(customer.getId()).size());
    assertEquals(
        1,
        itemRepository
            .findSalesLines(
                java.time.LocalDateTime.now().minusDays(1),
                java.time.LocalDateTime.now().plusDays(1))
            .size());
    RestaurantContext.set(null);
    mvc.perform(
            get("/api/orders/my")
                .header("Authorization", token(customer))
                .header("X-Restaurant-Id", a))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.length()").value(1))
        .andExpect(jsonPath("$.data[0].id").value(oa.getId()));
    mvc.perform(get("/api/orders/" + ob.getId()).header("Authorization", token(merchant)))
        .andExpect(status().isBadRequest());
    mvc.perform(
            put("/api/orders/" + ob.getId() + "/accept").header("Authorization", token(merchant)))
        .andExpect(status().isBadRequest());
    byte[] file =
        mvc.perform(
                get("/api/orders/manage/report/export")
                    .header("Authorization", token(merchant))
                    .header("X-Restaurant-Id", b))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    try (var book =
        org.apache.poi.ss.usermodel.WorkbookFactory.create(
            new java.io.ByteArrayInputStream(file))) {
      assertTrue(book.getNumberOfSheets() >= 2);
      var all = new StringBuilder();
      for (var sheet : book) for (var row : sheet) for (var cell : row) all.append(cell.toString());
      assertTrue(all.toString().contains("A专属商品"));
      assertFalse(all.toString().contains("B专属商品"));
    }
    assertNull(RestaurantContext.current());
  }

  @Test
  void customersCannotOrderOtherStoresDishAndTableCodesAreLocal() throws Exception {
    User customer = user(0, null);
    Dish da = dish(a, categoryA, "A菜品"), db = dish(b, categoryB, "B菜品");
    for (Long r : java.util.List.of(a, b)) {
      RestaurantContext.set(r);
      RestaurantTable t = new RestaurantTable();
      t.setTableCode("A01");
      t.setTableName("一号桌");
      t.setStatus(1);
      tables.saveAndFlush(t);
    }
    RestaurantContext.set(a);
    assertEquals(a, tables.findByTableCode("A01").getRestaurantId());
    RestaurantContext.set(null);
    mvc.perform(
            post("/api/orders")
                .header("Authorization", token(customer))
                .header("X-Restaurant-Id", a)
                .contentType("application/json")
                .content(
                    "{\"clientRequestId\":\"foreign-dish\",\"orderType\":1,\"items\":[{\"dishId\":"
                        + db.getId()
                        + ",\"quantity\":1}]}"))
        .andExpect(status().isBadRequest());
    mvc.perform(get("/api/dishes/" + db.getId() + "/detail").header("X-Restaurant-Id", a))
        .andExpect(status().isBadRequest());
  }

  @Test
  void adminEndpointsAndModeWritesEnforcePlatformBoundary() throws Exception {
    mvc.perform(get("/api/admin/restaurants")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/admin/restaurants").header("Authorization", token(merchant)))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/admin/restaurants").header("Authorization", token(admin)))
        .andExpect(status().isOk());
    mvc.perform(
            put("/api/config")
                .header("Authorization", token(merchant))
                .contentType("application/json")
                .content("{\"orderMode\":0}"))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/categories").header("Authorization", token(user(1, null))))
        .andExpect(status().isForbidden());
    adminService.save(b, new RestaurantAdminService.RestaurantInput("B停用", 0, 0), admin.getId());
    mvc.perform(get("/api/categories/menu").header("X-Restaurant-Id", b))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/restaurants"))
        .andExpect(status().isOk())
        .andExpect(
            content()
                .string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("B停用"))));
  }

  @Test
  void tableCodeEndpointRejectsCustomersAndForeignTables() throws Exception {
    RestaurantContext.set(b);
    RestaurantTable t = new RestaurantTable();
    t.setTableCode("QR-FOREIGN");
    t.setTableName("隔离测试桌");
    t.setStatus(1);
    Long foreignId = tables.saveAndFlush(t).getId();
    RestaurantContext.set(null);
    String url = "/api/tables/manage/" + foreignId + "/code";
    mvc.perform(post(url).header("X-Restaurant-Id", a)).andExpect(status().isUnauthorized());
    mvc.perform(
            post(url).header("Authorization", token(user(0, null))).header("X-Restaurant-Id", a))
        .andExpect(status().isForbidden());
    mvc.perform(post(url).header("Authorization", token(merchant)).header("X-Restaurant-Id", b))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("餐桌不存在或不属于当前餐厅"));
  }
}
