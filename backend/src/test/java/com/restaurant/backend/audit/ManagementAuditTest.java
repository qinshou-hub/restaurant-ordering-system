package com.restaurant.backend.audit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.restaurant.backend.common.DishType;
import com.restaurant.backend.dto.*;
import com.restaurant.backend.entity.*;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.service.*;
import com.restaurant.backend.util.JwtUtil;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** 真实代理、事务和安全链；只使用 test 配置的内存数据库。 */
@SpringBootTest(
    properties = "spring.datasource.url=jdbc:h2:mem:audit-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ManagementAuditTest extends com.restaurant.backend.restaurant.RestaurantFixture {
  @Autowired MockMvc mvc;
  @Autowired JwtUtil jwt;
  @Autowired UserRepository users;
  @Autowired AuditLogRepository logs;
  @Autowired CategoryRepository categories;
  @Autowired DishRepository dishes;
  @Autowired OrdersRepository orders;
  @Autowired CategoryService categoryService;
  @Autowired DishService dishService;
  @Autowired OrderService orderService;
  @Autowired DishPackageService packageService;
  @Autowired AdminQueryService queries;
  @Autowired PlatformTransactionManager transactions;
  @Autowired EntityManager em;
  @Autowired RestaurantTableService tableService;
  @Autowired RestaurantConfigService configService;
  @Autowired RestaurantConfigRepository configs;
  @Autowired DishImageService imageService;
  @Autowired DishImageRepository images;
  @Autowired UserService userService;
  User admin;
  User merchant;
  User customer;

  @BeforeEach
  void setup() {
    admin = user(2);
    merchant = user(1);
    customer = user(0);
  }

  @AfterEach
  void clearIdentity() {
    SecurityContextHolder.clearContext();
  }

  User user(int role) {
    User user = new User();
    user.setOpenid("audit-" + UUID.randomUUID());
    user.setNickname("审计测试" + role);
    user.setRole(role);
    if (Integer.valueOf(1).equals(role))
      user.setStaffRole(com.restaurant.backend.staff.StaffPermissions.Role.OWNER);
    user.setRestaurantId(1L);
    return users.saveAndFlush(user);
  }

  void as(User user) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                user.getId(),
                null,
                List.of(
                    new SimpleGrantedAuthority(
                        "ROLE_" + (user.getRole() == 2 ? "ADMIN" : "MERCHANT")))));
  }

  String bearer(User user) {
    return "Bearer " + jwt.generateToken(user);
  }

  CategoryDTO categoryDTO(String name) {
    var dto = new CategoryDTO();
    dto.setName(name);
    return dto;
  }

  List<AuditLog> mine(User actor) {
    em.flush();
    return logs.findAll().stream().filter(log -> log.getActorId().equals(actor.getId())).toList();
  }

  Dish dish(Category category, DishType type) {
    Dish dish = new Dish();
    dish.setName("测试菜品");
    dish.setPrice(12.5);
    dish.setStatus(1);
    dish.setDishType(type);
    dish.setCategory(category);
    return dishes.saveAndFlush(dish);
  }

  Category category() {
    var category = new Category();
    category.setName("测试分类");
    category.setStatus(1);
    category.setSortOrder(0);
    return categories.saveAndFlush(category);
  }

  @Test
  void successfulMutationHasActorObjectAndBeforeAfterWithoutCredentials() {
    as(merchant);
    var added = categoryService.addCategory(categoryDTO("新品类"));
    categoryService.updateCategory(added.getId(), categoryDTO("改后分类"));
    var entries = mine(merchant);
    assertEquals(2, entries.size());
    var log = entries.get(1);
    assertEquals("修改分类", log.getAction());
    assertEquals(added.getId(), log.getObjectId());
    assertEquals("改后分类", log.getObjectName());
    assertEquals(1, log.getActorRole());
    assertTrue(log.getSummary().contains("新品类 → 改后分类"));
    assertFalse(log.getSummary().contains(merchant.getOpenid()));
    assertNotNull(log.getOccurredAt());
  }

  @Test
  void failedBusinessOperationDoesNotWriteSuccessLog() {
    as(merchant);
    var added = categoryService.addCategory(categoryDTO("重复分类"));
    assertThrows(BusinessException.class, () -> categoryService.addCategory(categoryDTO("重复分类")));
    assertThrows(
        BusinessException.class,
        () -> categoryService.updateCategory(added.getId(), categoryDTO("")));
    assertEquals(1, mine(merchant).size());
  }

  @Test
  void descriptionsAreComparedButNeverStoredInSummary() {
    Category category = category();
    Dish dish = dish(category, DishType.NORMAL);
    dish.setDescription("旧资料");
    dish.setDetailDescription("旧私密文本");
    dishes.saveAndFlush(dish);
    var dto = new DishDTO();
    dto.setName("修改菜品");
    dto.setCategoryId(category.getId());
    dto.setPrice(18.0);
    dto.setDescription("新资料");
    dto.setDetailDescription("不要写入日志的私密文本");
    as(merchant);
    dishService.updateDish(dish.getId(), dto);
    String summary = mine(merchant).getFirst().getSummary();
    assertTrue(summary.contains("12.5 → 18.0"));
    assertTrue(summary.contains("简介内容已变更（3字 → 3字）"));
    assertFalse(summary.contains("新资料"));
    assertFalse(summary.contains("私密文本"));
  }

  @Test
  void packageChildrenHaveNecessaryChangesAndOneLogPerSave() {
    Category category = category();
    Dish base = dish(category, DishType.PACKAGE);
    Dish option = dish(category, DishType.NORMAL);
    var optionDTO = new PackageOptionDTO();
    optionDTO.setDishId(option.getId());
    optionDTO.setAdditionalPrice(BigDecimal.ZERO);
    optionDTO.setStatus(1);
    var group = new PackageGroupDTO();
    group.setName("主食");
    group.setStatus(1);
    group.setRequiredQuantity(1);
    group.setOptions(List.of(optionDTO));
    var dto = new PackageConfigDTO();
    dto.setGroups(List.of(group));
    as(merchant);
    packageService.saveManagerConfig(base.getId(), dto);
    var log = mine(merchant).getFirst();
    assertEquals(1, mine(merchant).size());
    assertEquals("保存套餐配置", log.getAction());
    assertTrue(log.getSummary().contains("必选数量"));
    assertTrue(log.getSummary().contains("加价"));
    assertTrue(log.getSummary().contains("菜品ID"));
  }

  @Test
  void managementOrderTransitionsAreAuditedButCustomerRemarksAreNot() {
    var order = new Orders();
    order.setUser(customer);
    order.setTotalPrice(12.0);
    order.setStatus(1);
    order.setOrderType(1);
    order.setOrderCode("T099");
    order.setItems(new ArrayList<>());
    order.setRemark("私密订单备注");
    orders.saveAndFlush(order);
    as(merchant);
    orderService.acceptOrder(order.getId());
    orderService.finishOrder(order.getId());
    assertEquals(2, mine(merchant).size());
    assertTrue(mine(merchant).getFirst().getSummary().contains("1 → 2"));
    assertFalse(mine(merchant).getFirst().getSummary().contains("私密订单备注"));
  }

  @Test
  void logQueryIsAdminOnlyIncludingActionsAndCannotBeWritten() throws Exception {
    mvc.perform(get("/api/admin/audit-logs")).andExpect(status().isUnauthorized());
    for (User user : List.of(customer, merchant)) {
      mvc.perform(get("/api/admin/audit-logs").header("Authorization", bearer(user)))
          .andExpect(status().isForbidden());
      mvc.perform(get("/api/admin/audit-logs/actions").header("Authorization", bearer(user)))
          .andExpect(status().isForbidden());
    }
    mvc.perform(post("/api/admin/audit-logs").header("Authorization", bearer(admin)))
        .andExpect(status().isMethodNotAllowed());
    mvc.perform(delete("/api/admin/audit-logs/1").header("Authorization", bearer(admin)))
        .andExpect(status().is4xxClientError());
  }

  @Test
  void httpMutationRecordsActorFromAuthenticationNotRequest() throws Exception {
    mvc.perform(
            post("/api/categories")
                .header("Authorization", bearer(merchant))
                .contentType("application/json")
                .content("{\"name\":\"HTTP分类\",\"actorId\":999}"))
        .andExpect(status().isOk());
    assertEquals(merchant.getId(), mine(merchant).getFirst().getActorId());
    mvc.perform(
            get("/api/admin/audit-logs")
                .param("actorId", merchant.getId().toString())
                .header("Authorization", bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.items[0].action").value("新增分类"));
  }

  @Test
  void roleChangeIsAuditedSelfChangeRejectedAndOldTokenLosesAdminAccess() throws Exception {
    String token = bearer(admin);
    mvc.perform(
            put("/api/admin/users/" + customer.getId() + "/role")
                .header("Authorization", token)
                .contentType("application/json")
                .content("{\"role\":1,\"restaurantId\":1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.openid").doesNotExist());
    assertEquals("账号餐厅分配", mine(admin).getFirst().getAction());
    mvc.perform(
            put("/api/admin/users/" + admin.getId() + "/role")
                .header("Authorization", token)
                .contentType("application/json")
                .content("{\"role\":0}"))
        .andExpect(status().isBadRequest());
    assertEquals(1, mine(admin).size());
    admin.setRole(1);
    users.saveAndFlush(admin);
    mvc.perform(get("/api/admin/audit-logs").header("Authorization", token))
        .andExpect(status().isForbidden());
  }

  @Test
  void usersPageIsBoundedAndDoesNotExposeOpenidOrAvatar() throws Exception {
    mvc.perform(
            get("/api/admin/users/page")
                .param("userId", customer.getId().toString())
                .header("Authorization", bearer(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(1))
        .andExpect(jsonPath("$.data.items[0].openid").doesNotExist())
        .andExpect(jsonPath("$.data.items[0].avatar").doesNotExist());
    mvc.perform(
            get("/api/admin/users/page")
                .param("size", "1000")
                .header("Authorization", bearer(admin)))
        .andExpect(status().isBadRequest());
  }

  @Test
  void filtersIncludeFullDaysUseAndAndStablePagination() {
    LocalDate day = LocalDate.of(2026, 10, 22);
    for (LocalDateTime time :
        List.of(
            day.atStartOfDay(),
            day.atTime(23, 59, 59, 999999000),
            day.plusDays(1).atStartOfDay())) {
      logs.save(new AuditLog(merchant.getId(), "商家", 1, "修改菜品", "菜品", 1L, "测试", "状态变化", time));
    }
    logs.save(
        new AuditLog(admin.getId(), "管理员", 2, "修改分类", "分类", 1L, "测试", "名称变化", day.atTime(12, 0)));
    var page = queries.logs(merchant.getId(), "修改菜品", day, day, 0, 1);
    assertEquals(2, page.total());
    assertEquals(2, page.totalPages());
    assertEquals(day.atTime(23, 59, 59, 999999000), page.items().getFirst().occurredAt());
    assertEquals(
        day.atStartOfDay(),
        queries.logs(merchant.getId(), "修改菜品", day, day, 1, 1).items().getFirst().occurredAt());
    assertEquals(0, queries.logs(merchant.getId(), "修改分类", day, day, 0, 20).total());
    assertThrows(BusinessException.class, () -> queries.logs(null, "不存在", null, null, 0, 20));
    assertThrows(
        BusinessException.class, () -> queries.logs(null, null, day, day.minusDays(1), 0, 20));
    assertThrows(BusinessException.class, () -> queries.logs(-1L, null, null, null, 0, 20));
    assertThrows(BusinessException.class, () -> queries.logs(null, null, null, null, -1, 20));
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  void outerRollbackRemovesBothBusinessAndAuditRecord() {
    String name = "回滚测试";
    Long[] id = {null};
    try {
      as(merchant);
      assertThrows(
          IllegalStateException.class,
          () ->
              new TransactionTemplate(transactions)
                  .execute(
                      status -> {
                        id[0] = categoryService.addCategory(categoryDTO(name)).getId();
                        throw new IllegalStateException("模拟业务后续失败");
                      }));
      assertFalse(categories.existsById(id[0]));
      assertEquals(0, queries.logs(merchant.getId(), null, null, null, 0, 20).total());
    } finally {
      SecurityContextHolder.clearContext();
      users.deleteAll(List.of(admin, merchant, customer));
    }
  }

  @Test
  void summaryIsBoundedAndControlCharactersAreNeutralized() {
    assertEquals("a b", ManagementAudit.limit("a\nb", 20));
    assertEquals("保存成功，字段未变化", ManagementAudit.changes(Map.of("名称", "a"), Map.of("名称", "a")));
    var values = new LinkedHashMap<String, String>();
    for (int index = 0; index < 500; index++) values.put("分组" + index, "字".repeat(200));
    String summary = ManagementAudit.changes(Map.of(), values);
    assertTrue(summary.contains("已截断"));
    assertTrue(summary.length() < 12500);
  }

  @Test
  void categorySortingTableAndRestaurantSettingsAreAudited() {
    Category first = category();
    Category second = category();
    var allIds =
        new ArrayList<>(
            categories.findAllByOrderBySortOrderAscIdAsc().stream().map(Category::getId).toList());
    Collections.reverse(allIds);
    var sort = new CategorySortDTO();
    sort.setCategoryIds(allIds);
    as(merchant);
    categoryService.sortCategories(sort);
    var dto = new RestaurantTableDTO();
    dto.setTableCode("AUDIT01");
    dto.setTableName("审计餐桌");
    var table = tableService.addTable(dto);
    tableService.downTable(table.getId());
    if (configs.findById(1L).isEmpty()) {
      var config = new RestaurantConfig();
      config.setId(1L);
      config.setOrderMode(1);
      configs.saveAndFlush(config);
    }
    if (configs.findById(1L).isPresent()) {
      var configDTO = new RestaurantConfigDTO();
      configDTO.setOrderMode(2);
      assertThrows(BusinessException.class, () -> configService.updateConfig(configDTO));
      assertFalse(mine(merchant).stream().anyMatch(log -> log.getAction().equals("修改用餐模式")));
    }
    assertTrue(
        mine(merchant).stream()
            .anyMatch(log -> log.getAction().equals("分类排序") && log.getSummary().contains("顺序")));
    assertTrue(
        mine(merchant).stream()
            .anyMatch(log -> log.getAction().equals("停用餐桌") && log.getSummary().contains("1 → 0")));
  }

  @Test
  void imageReorderingRecordsIdsAndCoverChangeWithoutStoragePaths() {
    var dish = dish(category(), DishType.NORMAL);
    List<Long> ids = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      var image = new DishImage();
      image.setDish(dish);
      image.setSortOrder(i);
      image.setStorageKey(UUID.randomUUID() + ".png");
      image.setImageUrl("/uploads/dishes/secret-path-" + i + ".png");
      image.setContentType("image/png");
      image.setFileSize(20L);
      image.setContentHash(UUID.randomUUID().toString());
      ids.add(images.saveAndFlush(image).getId());
    }
    Collections.reverse(ids);
    var dto = new DishImageOrderDTO();
    dto.setImageIds(ids);
    as(merchant);
    imageService.reorderImages(dish.getId(), dto);
    var log = mine(merchant).getFirst();
    assertEquals("菜品图片排序", log.getAction());
    assertTrue(log.getSummary().contains(ids.toString()));
    assertFalse(log.getSummary().contains("secret-path"));
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  void concurrentAdminsCannotDemoteEachOtherAndLeaveNoAdmin() throws Exception {
    User other = user(2);
    var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
    var start = new java.util.concurrent.CountDownLatch(1);
    try {
      var first = executor.submit(() -> demote(start, admin, other));
      var second = executor.submit(() -> demote(start, other, admin));
      start.countDown();
      int successes =
          first.get(10, java.util.concurrent.TimeUnit.SECONDS)
              + second.get(10, java.util.concurrent.TimeUnit.SECONDS);
      assertEquals(1, successes);
      long remaining =
          users.findAllById(List.of(admin.getId(), other.getId())).stream()
              .filter(user -> user.getRole() == 2)
              .count();
      assertEquals(1, remaining);
    } finally {
      executor.shutdownNow();
      new TransactionTemplate(transactions)
          .executeWithoutResult(
              status -> {
                logs.deleteAll(
                    logs.findAll().stream()
                        .filter(
                            log ->
                                log.getActorId().equals(admin.getId())
                                    || log.getActorId().equals(other.getId()))
                        .toList());
                users.deleteAll(List.of(admin, other, merchant, customer));
              });
    }
  }

  @Test
  void platformAdminIsForbiddenFromAllMerchantOperations() throws Exception {
    for (String url :
        List.of(
            "/api/orders/manage",
            "/api/orders/manage/statistics",
            "/api/orders",
            "/api/orders/1",
            "/api/orders/status/1",
            "/api/dishes/manage",
            "/api/dishes/1/images",
            "/api/categories",
            "/api/tables/manage",
            "/api/analytics/sales")) {
      mvc.perform(get(url).header("Authorization", bearer(admin)))
          .andExpect(status().isForbidden());
    }
    for (String url :
        List.of(
            "/api/orders/1/accept",
            "/api/orders/1/finish",
            "/api/dishes/1",
            "/api/dishes/1/up",
            "/api/dishes/1/package",
            "/api/categories/1",
            "/api/categories/sort",
            "/api/tables/1",
            "/api/config")) {
      mvc.perform(
              put(url)
                  .header("Authorization", bearer(admin))
                  .contentType("application/json")
                  .content("{}"))
          .andExpect(status().isForbidden());
    }
    for (String url :
        List.of(
            "/api/dishes",
            "/api/categories",
            "/api/tables",
            "/api/ocr/recognize",
            "/api/dishes/1/images")) {
      mvc.perform(post(url).header("Authorization", bearer(admin)))
          .andExpect(status().isForbidden());
    }
    mvc.perform(delete("/api/dishes/1/images/1").header("Authorization", bearer(admin)))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/admin/users/page").header("Authorization", bearer(admin)))
        .andExpect(status().isOk());
    mvc.perform(get("/api/admin/audit-logs").header("Authorization", bearer(admin)))
        .andExpect(status().isOk());
    assertEquals(0, mine(admin).size());
  }

  @Test
  void platformAdminCannotBypassHttpBoundaryThroughAuditedBusinessService() {
    as(admin);
    assertThrows(BusinessException.class, () -> categoryService.addCategory(categoryDTO("不得介入")));
    assertEquals(0, mine(admin).size());
  }

  private int demote(java.util.concurrent.CountDownLatch start, User actor, User target)
      throws InterruptedException {
    start.await();
    as(actor);
    try {
      userService.updateUserRole(target.getId(), 1, actor.getId());
      return 1;
    } catch (BusinessException expected) {
      return 0;
    } finally {
      SecurityContextHolder.clearContext();
    }
  }
}
