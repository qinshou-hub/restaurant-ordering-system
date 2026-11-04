package com.restaurant.backend.restaurant;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.restaurant.backend.dining.*;
import com.restaurant.backend.dto.*;
import com.restaurant.backend.entity.*;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.util.JwtUtil;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = "spring.datasource.url=jdbc:h2:mem:dining-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DiningFlowTest {
  @Autowired DiningService service;
  @Autowired DiningLocationService locations;
  @Autowired DiningMemberRepository diningMembers;
  @Autowired RestaurantAdminService adminService;
  @Autowired UserRepository users;
  @Autowired RestaurantTableRepository tables;
  @Autowired CategoryRepository categories;
  @Autowired DishRepository dishes;
  @Autowired OrdersRepository oldOrders;
  @Autowired AuditLogRepository audit;
  @Autowired MockMvc mvc;
  @Autowired JwtUtil jwt;
  @Autowired com.restaurant.backend.service.OrderService oldService;
  @Autowired DiningReportService report;
  @Autowired KitchenService kitchen;
  @Autowired com.restaurant.backend.staff.StaffService staff;
  @Autowired com.restaurant.backend.reorder.BoughtService bought;
  User admin, merchant, customer, other;
  Long restaurant;
  RestaurantTable table;
  Dish dish;

  @Test
  void kitchenOnlySeesReviewedProductionAndReadyStillCountsMoney() throws Exception {
    User cook = user(1, restaurant), waiter = user(1, restaurant);
    cook.setStaffRole(com.restaurant.backend.staff.StaffPermissions.Role.KITCHEN);
    waiter.setStaffRole(com.restaurant.backend.staff.StaffPermissions.Role.WAITER);
    users.saveAndFlush(cook);
    users.saveAndFlush(waiter);
    var bill = open();
    var pending = service.submitForGuest(bill.id(), items(2), waiter.getId());
    Long batch = pending.batches().getFirst().id();
    assertTrue(kitchen.queue(cook.getId(), 1).isEmpty());
    service.review(bill.id(), batch, change(), waiter.getId(), true);
    assertEquals(1, kitchen.queue(cook.getId(), 1).size());
    assertThrows(
        BusinessException.class, () -> service.serve(bill.id(), batch, change(), waiter.getId()));
    assertEquals("READY", kitchen.update(bill.id(), batch, false, cook.getId()).state());
    assertEquals(new BigDecimal("0.20"), service.detail(bill.id(), merchant.getId(), true).total());
    assertEquals("READY", kitchen.update(bill.id(), batch, false, cook.getId()).state());
    mvc.perform(
            get("/api/dining/manage/board")
                .header("Authorization", "Bearer " + jwt.generateToken(cook)))
        .andExpect(status().isForbidden());
    mvc.perform(
            get("/api/dining/manage/bills/" + bill.id())
                .header("Authorization", "Bearer " + jwt.generateToken(cook)))
        .andExpect(status().isForbidden());
    mvc.perform(
            get("/api/dining/manage/kitchen")
                .header("Authorization", "Bearer " + jwt.generateToken(cook)))
        .andExpect(status().isOk())
        .andExpect(
            content()
                .string(
                    org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("paidAmount"))))
        .andExpect(
            content()
                .string(
                    org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("unitPrice"))));
    service.serve(bill.id(), batch, change(), waiter.getId());
    var line =
        service.detail(bill.id(), merchant.getId(), true).batches().getFirst().lines().getFirst();
    service.returnLine(bill.id(), batch, line.id(), change(), merchant.getId());
    assertTrue(kitchen.queue(cook.getId(), 1).getFirst().returnAlert());
    kitchen.update(bill.id(), batch, true, cook.getId());
    assertFalse(kitchen.queue(cook.getId(), 1).getFirst().returnAlert());
  }

  @Test
  void staffEndpointsEnforceRankSelfAndLiveRevocation() throws Exception {
    var manager = user(1, restaurant);
    manager.setStaffRole(com.restaurant.backend.staff.StaffPermissions.Role.MANAGER);
    var waiter = user(1, restaurant);
    waiter.setStaffRole(com.restaurant.backend.staff.StaffPermissions.Role.WAITER);
    users.saveAndFlush(manager);
    users.saveAndFlush(waiter);
    String oldToken = "Bearer " + jwt.generateToken(waiter);
    mvc.perform(get("/api/dining/manage/board").header("Authorization", oldToken))
        .andExpect(status().isOk());
    mvc.perform(
            put("/api/dining/manage/bills/1/receive")
                .header("Authorization", oldToken)
                .contentType("application/json")
                .content("{}"))
        .andExpect(status().isForbidden());
    assertThrows(
        BusinessException.class,
        () ->
            staff.change(
                manager.getId(),
                new com.restaurant.backend.staff.StaffService.Change(null, true, false, "撤职"),
                manager.getId()));
    assertThrows(
        BusinessException.class,
        () ->
            staff.change(
                merchant.getId(),
                new com.restaurant.backend.staff.StaffService.Change(null, true, false, "越权"),
                manager.getId()));
    staff.change(
        waiter.getId(),
        new com.restaurant.backend.staff.StaffService.Change(
            com.restaurant.backend.staff.StaffPermissions.Role.WAITER, false, false, "测试停用"),
        manager.getId());
    mvc.perform(get("/api/dining/manage/board").header("Authorization", oldToken))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/users/me").header("Authorization", oldToken))
        .andExpect(status().isForbidden());
  }

  @Test
  void ownerAppointmentAndCashierDelegationStayInRestaurant() {
    var cashier = user(1, restaurant);
    cashier.setStaffRole(com.restaurant.backend.staff.StaffPermissions.Role.CASHIER);
    users.saveAndFlush(cashier);
    var worker = user(1, restaurant);
    worker.setStaffRole(null);
    users.saveAndFlush(worker);
    var change =
        new com.restaurant.backend.staff.StaffService.Change(
            com.restaurant.backend.staff.StaffPermissions.Role.WAITER, true, false, "入职");
    assertThrows(
        BusinessException.class, () -> staff.change(worker.getId(), change, cashier.getId()));
    staff.change(
        cashier.getId(),
        new com.restaurant.backend.staff.StaffService.Change(
            com.restaurant.backend.staff.StaffPermissions.Role.CASHIER, true, true, "授权管理"),
        merchant.getId());
    staff.change(worker.getId(), change, cashier.getId());
    assertEquals(com.restaurant.backend.staff.StaffPermissions.Role.WAITER, worker.getStaffRole());
    assertThrows(
        BusinessException.class,
        () ->
            staff.owner(
                restaurant,
                new com.restaurant.backend.staff.StaffService.Owner(worker.getId(), "越权交接"),
                merchant.getId()));
    staff.owner(
        restaurant,
        new com.restaurant.backend.staff.StaffService.Owner(worker.getId(), "管理员交接"),
        admin.getId());
    assertEquals(com.restaurant.backend.staff.StaffPermissions.Role.OWNER, worker.getStaffRole());
    assertNull(merchant.getStaffRole());
    var foreignRestaurant =
        adminService
            .save(null, new RestaurantAdminService.RestaurantInput("其他餐厅", 1, 0), admin.getId())
            .id();
    var foreign = user(1, foreignRestaurant);
    assertThrows(
        BusinessException.class, () -> staff.change(foreign.getId(), change, worker.getId()));
  }

  @BeforeEach
  void setup() {
    admin = user(2, null);
    restaurant =
        adminService
            .save(null, new RestaurantAdminService.RestaurantInput("堂食店", 1, 0), admin.getId())
            .id();
    RestaurantContext.set(restaurant);
    locations.configure(
        restaurant,
        new DiningLocationService.Configuration(31.2304, 121.4737, 150, "gcj02"),
        admin.getId());
    merchant = user(1, restaurant);
    customer = user(0, null);
    other = user(0, null);
    table = new RestaurantTable();
    table.setTableCode("A01");
    table.setTableName("大厅一号桌");
    table.setStatus(1);
    tables.saveAndFlush(table);
    Category c = new Category();
    c.setName("分类");
    c.setStatus(1);
    c.setSortOrder(0);
    categories.saveAndFlush(c);
    dish = new Dish();
    dish.setCategory(c);
    dish.setName("测试菜");
    dish.setPrice(0.10d);
    dish.setStatus(1);
    dishes.saveAndFlush(dish);
  }

  @AfterEach
  void clear() {
    RestaurantContext.set(null);
  }

  User user(int role, Long restaurant) {
    User u = new User();
    u.setOpenid(UUID.randomUUID().toString());
    u.setRole(role);
    if (Integer.valueOf(1).equals(role))
      u.setStaffRole(com.restaurant.backend.staff.StaffPermissions.Role.OWNER);
    u.setRestaurantId(restaurant);
    u.setNickname("测试账号");
    return users.saveAndFlush(u);
  }

  DiningService.Bill submitAccepted(Long billId, OrderDTO dto, Long actor) {
    var b = service.submit(billId, dto, actor);
    for (var batch : b.batches())
      if ("PENDING".equals(batch.state()))
        service.review(billId, batch.id(), change(), merchant.getId(), true);
    return service.detail(billId, actor, false);
  }

  String req() {
    return UUID.randomUUID().toString();
  }

  DiningService.Change change() {
    return new DiningService.Change(req(), "测试原因", 1, null, null);
  }

  DiningService.Bill open() {
    return service.open(new DiningService.Open(table.getId(), req()), merchant.getId());
  }

  OrderDTO items(int count) {
    OrderDTO d = new OrderDTO();
    d.setClientRequestId(req());
    d.setOrderType(0);
    d.setTableCode(table.getTableCode());
    OrderItemDTO i = new OrderItemDTO();
    i.setDishId(dish.getId());
    i.setQuantity(count);
    d.setItems(List.of(i));
    return d;
  }

  void join(DiningService.Bill b, User u) {
    var c = service.locationChallenge(table.getId(), u.getId());
    service.join(
        new DiningService.Join(
            table.getId(),
            null,
            new DiningLocationService.Proof(c.ticket(), 31.2304, 121.4737, 10d)),
        u.getId());
  }

  @Test
  void oldMembersNeedLocationAndNewBatchesCannotUseExpiredGrants() throws Exception {
    var b = open();
    assertThrows(
        BusinessException.class,
        () -> service.join(new DiningService.Join(table.getId(), null), customer.getId()));
    var old = new DiningMember();
    old.setBillId(b.id());
    old.setUserId(customer.getId());
    diningMembers.saveAndFlush(old);
    assertTrue(service.detail(b.id(), customer.getId(), false).locationVerificationRequired());
    assertThrows(BusinessException.class, () -> service.submit(b.id(), items(1), customer.getId()));
    assertThrows(
        BusinessException.class,
        () ->
            locations.configure(
                restaurant,
                new DiningLocationService.Configuration(31d, 121d, 150, "gcj02"),
                merchant.getId()));
    assertThrows(
        BusinessException.class,
        () ->
            locations.configure(
                restaurant,
                new DiningLocationService.Configuration(31d, 121d, 49, "gcj02"),
                admin.getId()));
    join(b, customer);
    assertFalse(service.detail(b.id(), customer.getId(), false).locationVerificationRequired());
    var dto = items(1);
    service.submit(b.id(), dto, customer.getId());
    var m = diningMembers.findByBillIdAndUserId(b.id(), customer.getId()).orElseThrow();
    m.setLocationVerifiedUntil(java.time.Instant.now().minusSeconds(1));
    diningMembers.saveAndFlush(m);
    assertThrows(
        BusinessException.class, () -> service.checkout(b.id(), change(), customer.getId(), false));
    assertThrows(BusinessException.class, () -> service.submit(b.id(), items(1), customer.getId()));
    assertEquals(1, service.submit(b.id(), dto, customer.getId()).batches().size());
    RestaurantContext.set(null);
    mvc.perform(
            get("/api/admin/restaurants/" + restaurant + "/location")
                .header("Authorization", "Bearer " + jwt.generateToken(merchant)))
        .andExpect(status().isForbidden());
    mvc.perform(
            get("/api/admin/restaurants/" + restaurant + "/location")
                .header("Authorization", "Bearer " + jwt.generateToken(admin)))
        .andExpect(status().isOk());
    RestaurantContext.set(restaurant);
  }

  @Test
  void fullMealMultipleGuestsAndBatchesSettleExactlyWithoutLegacyOrders() {
    var bill = open();
    join(bill, customer);
    join(bill, other);
    var first = submitAccepted(bill.id(), items(2), customer.getId());
    var second = submitAccepted(bill.id(), items(1), other.getId());
    assertEquals(new BigDecimal("0.30"), second.total());
    assertEquals(2, second.batches().size());
    assertEquals(0, oldOrders.count());
    assertEquals("MAKING", first.batches().getFirst().state());
    service.checkout(bill.id(), change(), customer.getId(), false);
    assertThrows(BusinessException.class, () -> submitAccepted(bill.id(), items(1), other.getId()));
    assertThrows(
        BusinessException.class,
        () ->
            service.receive(
                bill.id(),
                new DiningService.Change(req(), null, null, new BigDecimal("0.30"), "CASH"),
                merchant.getId()));
    for (var batch : second.batches())
      service.serve(bill.id(), batch.id(), change(), merchant.getId());
    assertThrows(
        BusinessException.class,
        () ->
            service.receive(
                bill.id(),
                new DiningService.Change(req(), null, null, new BigDecimal("0.20"), "CASH"),
                merchant.getId()));
    var receipt = new DiningService.Change(req(), null, null, new BigDecimal("0.30"), "CASH");
    assertEquals("SETTLED", service.receive(bill.id(), receipt, merchant.getId()).state());
    assertEquals("SETTLED", service.receive(bill.id(), receipt, merchant.getId()).state());
    assertThrows(
        BusinessException.class,
        () ->
            service.returnLine(
                bill.id(),
                first.batches().getFirst().id(),
                first.batches().getFirst().lines().getFirst().id(),
                change(),
                merchant.getId()));
    assertEquals("CLOSED", service.close(bill.id(), change(), merchant.getId(), false).state());
    assertNull(tables.findById(table.getId()).orElseThrow().getActiveDiningBillId());
    assertTrue(audit.findAll().stream().anyMatch(l -> l.getAction().equals("堂食确认收款")));
  }

  @Test
  void retrySubmissionAndReturnsAreIdempotentAndPayloadChangesRejected() {
    var b = open();
    join(b, customer);
    var dto = items(3);
    var first = submitAccepted(b.id(), dto, customer.getId());
    submitAccepted(b.id(), dto, customer.getId());
    assertEquals(1, service.detail(b.id(), merchant.getId(), true).batches().size());
    dto.getItems().getFirst().setQuantity(4);
    assertThrows(BusinessException.class, () -> submitAccepted(b.id(), dto, customer.getId()));
    var batch = first.batches().getFirst();
    var line = batch.lines().getFirst();
    var returned = change();
    service.returnLine(b.id(), batch.id(), line.id(), returned, merchant.getId());
    assertEquals(
        new BigDecimal("0.20"),
        service.returnLine(b.id(), batch.id(), line.id(), returned, merchant.getId()).total());
  }

  @Test
  void membershipsAndNewSessionCodePreventNextTableLeak() {
    var first = open();
    join(first, customer);
    assertThrows(BusinessException.class, () -> service.detail(first.id(), other.getId(), false));
    join(first, other);
    assertNull(service.detail(first.id(), customer.getId(), false).joinCode());
    service.close(first.id(), change(), merchant.getId(), true);
    var next = open();
    assertNotEquals(first.id(), next.id());

    assertThrows(BusinessException.class, () -> service.detail(next.id(), customer.getId(), false));
  }

  @Test
  void pendingRequiresReviewAndRejectionNeverBecomesRevenue() throws Exception {
    var b = open();
    join(b, customer);
    var pending = service.submit(b.id(), items(3), customer.getId());
    var batch = pending.batches().getFirst();
    assertEquals("PENDING", batch.state());
    assertEquals(new BigDecimal("0.00"), pending.total());
    assertEquals(new BigDecimal("0.30"), pending.pendingTotal());
    assertThrows(
        BusinessException.class,
        () -> service.serve(b.id(), batch.id(), change(), merchant.getId()));
    assertThrows(
        BusinessException.class,
        () -> service.review(b.id(), batch.id(), change(), customer.getId(), true));
    assertTrue(report.reviewSheet(b.id(), batch.id(), merchant.getId()).length > 0);
    service.checkout(b.id(), change(), customer.getId(), false);
    assertThrows(
        BusinessException.class,
        () ->
            service.receive(
                b.id(),
                new DiningService.Change(req(), null, null, BigDecimal.ZERO, "NO_CHARGE"),
                merchant.getId()));
    var command = change();
    var rejected = service.review(b.id(), batch.id(), command, merchant.getId(), false);
    assertEquals("REJECTED", rejected.batches().getFirst().state());
    assertEquals("测试原因", rejected.batches().getFirst().rejectionReason());
    assertEquals(new BigDecimal("0.00"), rejected.pendingTotal());
    service.review(b.id(), batch.id(), command, merchant.getId(), false);
    assertThrows(
        BusinessException.class,
        () -> service.review(b.id(), batch.id(), change(), merchant.getId(), true));
    service.receive(
        b.id(),
        new DiningService.Change(req(), null, null, BigDecimal.ZERO, "NO_CHARGE"),
        merchant.getId());
    assertTrue(bought.history(customer.getId()).dishes().isEmpty());
  }

  @Test
  void waiterCanOrderButCannotBypassReviewOrAttributeItemsToCustomer() {
    var b = open();
    join(b, customer);
    var dto = items(2);
    var submitted = service.submitForGuest(b.id(), dto, merchant.getId());
    assertEquals("PENDING", submitted.batches().getFirst().state());
    assertEquals(1, service.submitForGuest(b.id(), dto, merchant.getId()).batches().size());
    assertThrows(
        BusinessException.class, () -> service.submitForGuest(b.id(), items(1), customer.getId()));
    var id = submitted.batches().getFirst().id();
    var accept = change();
    service.review(b.id(), id, accept, merchant.getId(), true);
    assertEquals(
        new BigDecimal("0.20"), service.review(b.id(), id, accept, merchant.getId(), true).total());
    service.serve(b.id(), id, change(), merchant.getId());
    service.checkout(b.id(), change(), merchant.getId(), true);
    service.receive(
        b.id(),
        new DiningService.Change(req(), null, null, new BigDecimal("0.20"), "CASH"),
        merchant.getId());
    assertTrue(bought.history(customer.getId()).dishes().isEmpty());
  }

  @Test
  void openRetriesDoNotOpenNewMealsAndActiveBillsBlockModeSwitch() {
    var dto = new DiningService.Open(table.getId(), req());
    var bill = service.open(dto, merchant.getId());
    assertEquals(bill.id(), service.open(dto, merchant.getId()).id());
    assertThrows(BusinessException.class, () -> open());
    assertThrows(
        BusinessException.class,
        () ->
            adminService.save(
                restaurant, new RestaurantAdminService.RestaurantInput("店", 1, 1), admin.getId()));
    service.close(bill.id(), change(), merchant.getId(), true);
    assertEquals(bill.id(), service.open(dto, merchant.getId()).id());
    assertEquals(
        1,
        adminService
            .save(restaurant, new RestaurantAdminService.RestaurantInput("店", 1, 1), admin.getId())
            .orderMode());
  }

  @Test
  void newTableModeCannotUseLegacyPaymentOrUnjoinedSubmission() {
    assertThrows(BusinessException.class, () -> oldService.createOrder(items(1), customer.getId()));
    var b = open();
    assertThrows(BusinessException.class, () -> submitAccepted(b.id(), items(1), customer.getId()));
    assertThrows(
        BusinessException.class, () -> service.close(b.id(), change(), merchant.getId(), false));
  }

  @Test
  void endpointRolesAndRestaurantIsolationAreEnforced() throws Exception {
    var b = open();
    RestaurantContext.set(null);
    mvc.perform(get("/api/dining/manage/board")).andExpect(status().isUnauthorized());
    mvc.perform(
            get("/api/dining/manage/board")
                .header("Authorization", "Bearer " + jwt.generateToken(customer))
                .header("X-Restaurant-Id", restaurant))
        .andExpect(status().isForbidden());
    mvc.perform(
            get("/api/dining/manage/board")
                .header("Authorization", "Bearer " + jwt.generateToken(admin))
                .header("X-Restaurant-Id", restaurant))
        .andExpect(status().isForbidden());
    RestaurantContext.set(restaurant);
    Long foreign =
        adminService
            .save(null, new RestaurantAdminService.RestaurantInput("别店", 1, 0), admin.getId())
            .id();
    User m = user(1, foreign);
    RestaurantContext.set(null);
    mvc.perform(
            get("/api/dining/manage/bills/" + b.id())
                .header("Authorization", "Bearer " + jwt.generateToken(m))
                .header("X-Restaurant-Id", restaurant))
        .andExpect(status().isBadRequest());
  }

  @Test
  void receivedRevenueAndBoughtHistoryUseSettledNetOwnItemsOnly() throws Exception {
    var b = open();
    join(b, customer);
    join(b, other);
    var first = submitAccepted(b.id(), items(3), customer.getId());
    submitAccepted(b.id(), items(2), customer.getId());
    var current = submitAccepted(b.id(), items(1), other.getId());
    var board = service.board(merchant.getId());
    assertEquals(
        new BigDecimal("0.60"),
        ((java.util.List<DiningService.BillSummary>) board.get("bills"))
            .getFirst()
            .total()
            .setScale(2));
    assertNull(bought.history(customer.getId()).latest());
    assertEquals(
        new BigDecimal("0.00"),
        ((BigDecimal) report.analytics(1, merchant.getId()).get("received")).setScale(2));
    assertEquals(
        new BigDecimal("0.60"),
        ((BigDecimal) report.analytics(1, merchant.getId()).get("unsettled")).setScale(2));
    var line = first.batches().getFirst().lines().getFirst();
    service.returnLine(
        b.id(), first.batches().getFirst().id(), line.id(), change(), merchant.getId());
    service.checkout(b.id(), change(), customer.getId(), false);
    for (var batch : current.batches())
      service.serve(b.id(), batch.id(), change(), merchant.getId());
    service.receive(
        b.id(),
        new DiningService.Change(req(), null, null, new BigDecimal("0.50"), "CASH"),
        merchant.getId());
    var history = bought.history(customer.getId());
    assertEquals("DINE_IN", history.latest().sourceType());
    assertEquals(1, history.dishes().getFirst().boughtCount());
    assertEquals(new BigDecimal("0.40"), history.latest().historicalTotal().setScale(2));
    assertEquals(
        new BigDecimal("0.10"),
        bought.history(other.getId()).latest().historicalTotal().setScale(2));
    assertThrows(
        BusinessException.class, () -> bought.diningPreview(user(0, null).getId(), b.id()));
    assertEquals(
        new BigDecimal("0.50"),
        ((BigDecimal) report.analytics(1, merchant.getId()).get("received")).setScale(2));
    assertEquals(
        BigDecimal.ZERO, ((BigDecimal) report.analytics(1, merchant.getId()).get("unsettled")));
    var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
    assertEquals(
        1,
        report.search(today.minusDays(1), today.plusDays(1), "ALL", 0, merchant.getId()).total());
    assertEquals(
        1, ((java.util.List<?>) report.analytics(1, merchant.getId()).get("sales")).size());
    byte[] xlsx = report.export(today.minusDays(1), today.plusDays(1), "ALL", merchant.getId());
    try (var workbook =
        org.apache.poi.ss.usermodel.WorkbookFactory.create(
            new java.io.ByteArrayInputStream(xlsx))) {
      assertEquals(3, workbook.getNumberOfSheets());
      assertEquals(1, workbook.getSheet("用餐总账单").getLastRowNum());
      assertEquals(3, workbook.getSheet("加菜批次").getLastRowNum());
      assertEquals(3, workbook.getSheet("菜品明细").getLastRowNum());
      assertEquals(1d, workbook.getSheet("菜品明细").getRow(1).getCell(7).getNumericCellValue());
      assertEquals(
          "0.00",
          workbook.getSheet("用餐总账单").getRow(1).getCell(5).getCellStyle().getDataFormatString());
    }
  }

  @Test
  void oversizedMealKeepsBoughtDishesWithoutBreakingTheMenuHistory() {
    var bill = open();
    join(bill, customer);
    var large = items(1);
    large.setItems(
        java.util.stream.IntStream.range(0, 100)
            .mapToObj(
                i -> {
                  var item = new OrderItemDTO();
                  item.setDishId(dish.getId());
                  item.setQuantity(1);
                  return item;
                })
            .toList());
    submitAccepted(bill.id(), large, customer.getId());
    var current = submitAccepted(bill.id(), items(1), customer.getId());
    service.checkout(bill.id(), change(), merchant.getId(), true);
    for (var batch : current.batches())
      service.serve(bill.id(), batch.id(), change(), merchant.getId());
    service.receive(
        bill.id(),
        new DiningService.Change(req(), null, null, new BigDecimal("10.10"), "CASH"),
        merchant.getId());
    var history = bought.history(customer.getId());
    assertNull(history.latest());
    assertEquals(1, history.dishes().size());
    assertEquals(1, history.dishes().getFirst().boughtCount());
    assertThrows(BusinessException.class, () -> bought.diningPreview(customer.getId(), bill.id()));
  }

  @Test
  @org.springframework.transaction.annotation.Transactional(
      propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
  void concurrentOpenCanOnlyCreateOneMeal() throws Exception {
    User colleague = user(1, restaurant);
    var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
    var start = new java.util.concurrent.CountDownLatch(1);
    java.util.concurrent.Callable<Long> first = () -> openConcurrent(start, merchant.getId());
    java.util.concurrent.Callable<Long> second = () -> openConcurrent(start, colleague.getId());
    try {
      var a = pool.submit(first);
      var b = pool.submit(second);
      start.countDown();
      var results =
          java.util.Arrays.asList(
              a.get(20, java.util.concurrent.TimeUnit.SECONDS),
              b.get(20, java.util.concurrent.TimeUnit.SECONDS));
      assertEquals(1, results.stream().filter(Objects::nonNull).count());
      Long id = results.stream().filter(Objects::nonNull).findFirst().orElseThrow();
      service.close(id, change(), merchant.getId(), true);
    } finally {
      pool.shutdownNow();
    }
  }

  Long openConcurrent(java.util.concurrent.CountDownLatch start, Long actor) throws Exception {
    RestaurantContext.set(restaurant);
    try {
      start.await(10, java.util.concurrent.TimeUnit.SECONDS);
      return service.open(new DiningService.Open(table.getId(), req()), actor).id();
    } catch (BusinessException e) {
      return null;
    } finally {
      RestaurantContext.set(null);
    }
  }

  @Test
  @org.springframework.transaction.annotation.Transactional(
      propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
  void checkoutRacingWithAdditionalBatchNeverLosesAcceptedItems() throws Exception {
    var bill = open();
    join(bill, customer);
    submitAccepted(bill.id(), items(1), customer.getId());
    var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
    var start = new java.util.concurrent.CountDownLatch(1);
    var dto = items(2);
    try {
      var addition =
          pool.submit(
              () -> {
                RestaurantContext.set(restaurant);
                try {
                  start.await(10, java.util.concurrent.TimeUnit.SECONDS);
                  submitAccepted(bill.id(), dto, customer.getId());
                  return true;
                } catch (BusinessException e) {
                  return false;
                } finally {
                  RestaurantContext.set(null);
                }
              });
      var checkout =
          pool.submit(
              () -> {
                RestaurantContext.set(restaurant);
                try {
                  start.await(10, java.util.concurrent.TimeUnit.SECONDS);
                  return service.checkout(bill.id(), change(), merchant.getId(), true);
                } finally {
                  RestaurantContext.set(null);
                }
              });
      start.countDown();
      boolean accepted = addition.get(20, java.util.concurrent.TimeUnit.SECONDS);
      checkout.get(20, java.util.concurrent.TimeUnit.SECONDS);
      var current = service.detail(bill.id(), merchant.getId(), true);
      assertEquals("LOCKED", current.state());
      assertEquals(accepted ? 2 : 1, current.batches().size());
      assertEquals(new BigDecimal(accepted ? "0.30" : "0.10"), current.total());
      for (var batch : current.batches())
        service.serve(bill.id(), batch.id(), change(), merchant.getId());
      service.receive(
          bill.id(),
          new DiningService.Change(req(), null, null, current.total(), "CASH"),
          merchant.getId());
      service.close(bill.id(), change(), merchant.getId(), false);
    } finally {
      pool.shutdownNow();
    }
  }
}
