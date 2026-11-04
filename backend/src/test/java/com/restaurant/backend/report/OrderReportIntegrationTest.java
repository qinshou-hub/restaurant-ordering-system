package com.restaurant.backend.report;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.restaurant.backend.entity.*;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.util.JwtUtil;
import jakarta.persistence.EntityManager;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = "spring.datasource.url=jdbc:h2:mem:order-report-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OrderReportIntegrationTest extends com.restaurant.backend.restaurant.RestaurantFixture {
  @Autowired MockMvc mvc;
  @Autowired JwtUtil jwt;
  @Autowired UserRepository users;
  @Autowired OrdersRepository orders;
  @Autowired OrderItemRepository items;
  @Autowired EntityManager em;
  @Autowired OrderReportService service;
  private User merchant, customer, admin;
  private final LocalDate day = LocalDate.of(2026, 10, 22);

  @BeforeEach
  void setup() {
    merchant = user(1);
    customer = user(0);
    admin = user(2);
  }

  User user(int role) {
    var user = new User();
    user.setOpenid("report-private-" + UUID.randomUUID());
    user.setNickname("查询测试" + role);
    user.setRole(role);
    if (Integer.valueOf(1).equals(role))
      user.setStaffRole(com.restaurant.backend.staff.StaffPermissions.Role.OWNER);
    user.setRestaurantId(1L);
    return users.saveAndFlush(user);
  }

  String token(User user) {
    return "Bearer " + jwt.generateToken(user);
  }

  Orders order(LocalDateTime time, int status, int type, String code) {
    var order = new Orders();
    order.setStatus(status);
    order.setOrderType(type);
    order.setOrderCode(code);
    order.setTotalPrice(25.5);
    order.setItems(new ArrayList<>());
    order.setUser(customer);
    order.setRemark("不应导出的顾客备注");
    orders.saveAndFlush(order);
    order.setCreateTime(time);
    orders.saveAndFlush(order);
    return order;
  }

  OrderItem item(Orders order, String name) {
    var item = new OrderItem();
    item.setOrders(order);
    item.setDishName(name);
    item.setPrice(12.75);
    item.setQuantity(2);
    return items.saveAndFlush(item); // 没有当前菜品关联，仍应能使用历史快照导出。
  }

  OrderQueryFilter all() {
    return new OrderQueryFilter(null, null, null, null, null, null);
  }

  @Test
  void historicalMissingMoneyIsNotMisrepresentedAsZero() throws Exception {
    var order = order(day.atStartOfDay(), 3, 1, "T1");
    order.setTotalPrice(null);
    orders.saveAndFlush(order);
    var detail = item(order, "历史菜品");
    detail.setPrice(null);
    items.saveAndFlush(detail);
    assertNull(service.search(all(), 0, 20).items().getFirst().totalPrice());
    try (var book = new XSSFWorkbook(new ByteArrayInputStream(service.export(all())))) {
      assertEquals("历史数据缺失", book.getSheet("订单汇总").getRow(1).getCell(5).getStringCellValue());
      assertEquals("历史数据缺失", book.getSheet("商品明细").getRow(1).getCell(5).getStringCellValue());
    }
  }

  @Test
  void dateStatusCodeAndDiningTypeAreCombinedWithAndIncludingWholeDays() {
    var first = order(day.atStartOfDay(), 3, 1, "T018");
    var last = order(day.atTime(23, 59, 59, 999999000), 3, 1, "T018");
    order(day.plusDays(1).atStartOfDay(), 3, 1, "T018");
    order(day.atTime(12, 0), 2, 1, "T018");
    order(day.atTime(12, 0), 3, 0, "T018");
    order(day.atTime(12, 0), 3, 1, "T019");
    var filter = new OrderQueryFilter(day, day, 3, null, "T018", 1);
    var result = service.search(filter, 0, 1);
    assertEquals(2, result.total());
    assertEquals(last.getId(), result.items().getFirst().id());
    assertEquals(first.getId(), service.search(filter, 1, 1).items().getFirst().id());
    assertEquals(
        1,
        service.search(new OrderQueryFilter(day, day, 3, first.getId(), "T018", 1), 0, 20).total());
    assertEquals(
        0,
        service.search(new OrderQueryFilter(day, day, 3, first.getId(), "T019", 1), 0, 20).total());
  }

  @Test
  void tableCodeUsesSnapshotAndWildcardCharactersAreLiteralNotSqlPatterns() {
    var table = order(day.atStartOfDay(), 1, 0, "OLD");
    table.setTableCode("A01");
    orders.saveAndFlush(table);
    order(day.atStartOfDay(), 1, 1, "%_");
    assertEquals(
        table.getId(),
        service
            .search(new OrderQueryFilter(null, null, null, null, "A01", null), 0, 20)
            .items()
            .getFirst()
            .id());
    assertEquals(
        0,
        service.search(new OrderQueryFilter(null, null, null, null, "OLD", null), 0, 20).total());
    assertEquals(
        1, service.search(new OrderQueryFilter(null, null, null, null, "%_", null), 0, 20).total());
    assertEquals(
        0,
        service
            .search(new OrderQueryFilter(null, null, null, null, "' OR 1=1 --", null), 0, 20)
            .total());
  }

  @Test
  void exportContainsAllMatchesNotJustOnePageAndPreservesSnapshotsAndTextSafety() throws Exception {
    var first = order(day.atTime(12, 0), 3, 1, "T001");
    var detail = item(first, "=HYPERLINK(\"https://invalid.test\",\"不要执行\")");
    var option = new OrderItemOption();
    option.setOrderItem(detail);
    option.setGroupName("原套餐分组");
    option.setSelectedDishName("历史菜名");
    option.setAdditionalPrice(new BigDecimal("1.50"));
    option.setSortOrder(0);
    option.setQuantity(2);
    em.persist(option);
    em.flush();
    order(day.atTime(11, 0), 0, 0, "A01");
    order(day.atTime(10, 0), 4, 1, "T003");
    assertEquals(1, service.search(all(), 0, 1).items().size());
    byte[] file = service.export(all());
    try (var book = new XSSFWorkbook(new ByteArrayInputStream(file))) {
      assertEquals(3, book.getNumberOfSheets());
      var summary = book.getSheet("订单汇总");
      var details = book.getSheet("商品明细");
      assertEquals(3, summary.getLastRowNum());
      assertEquals(1, details.getLastRowNum());
      assertEquals(CellType.STRING, summary.getRow(1).getCell(0).getCellType());
      assertEquals(first.getId().toString(), summary.getRow(1).getCell(0).getStringCellValue());
      assertEquals(25.5, summary.getRow(1).getCell(5).getNumericCellValue());
      assertEquals(CellType.STRING, details.getRow(1).getCell(2).getCellType());
      assertEquals(detail.getDishName(), details.getRow(1).getCell(2).getStringCellValue());
      assertEquals(25.5, details.getRow(1).getCell(5).getNumericCellValue());
      assertTrue(details.getRow(1).getCell(6).getStringCellValue().contains("原套餐分组：历史菜名 ×2"));
      for (var sheet : book)
        for (var row : sheet)
          for (var cell : row) {
            assertNotEquals(CellType.FORMULA, cell.getCellType());
            assertNull(cell.getHyperlink());
            if (cell.getCellType() == CellType.STRING) {
              assertFalse(cell.getStringCellValue().contains(customer.getOpenid()));
              assertFalse(cell.getStringCellValue().contains("不应导出的顾客备注"));
            }
          }
    }
    var result =
        mvc.perform(
                get("/api/orders/manage/report/export").header("Authorization", token(merchant)))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andExpect(
                content()
                    .contentType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
            .andReturn();
    assertTrue(result.getResponse().getHeader("Content-Disposition").contains(".xlsx"));
    String namedFile =
        java.net.URLDecoder.decode(
            result.getResponse().getHeader("X-Export-Filename"),
            java.nio.charset.StandardCharsets.UTF_8);
    assertTrue(namedFile.startsWith("订单导出_全部日期_全部状态_全部方式_"));
    assertEquals(
        namedFile,
        org.springframework.http.ContentDisposition.parse(
                result.getResponse().getHeader("Content-Disposition"))
            .getFilename());
    try (var ignored =
        new XSSFWorkbook(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
      assertEquals(3, ignored.getNumberOfSheets());
    }
  }

  @Test
  void queryAndExportAreMerchantOnlyNotCustomerOrPlatformAdmin() throws Exception {
    for (String endpoint :
        List.of("/api/orders/manage/report", "/api/orders/manage/report/export")) {
      mvc.perform(get(endpoint)).andExpect(status().isUnauthorized());
      for (User denied : List.of(customer, admin))
        mvc.perform(get(endpoint).header("Authorization", token(denied)))
            .andExpect(status().isForbidden());
    }
    mvc.perform(get("/api/orders/manage/report").header("Authorization", token(merchant)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.total").value(0));
    mvc.perform(get("/api/orders/manage/report/export").header("Authorization", token(merchant)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("没有符合条件的订单，无法导出"));
  }

  @Test
  void invalidFiltersAndPagingAreRejectedBeforeExport() throws Exception {
    for (String query :
        List.of(
            "status=5",
            "status=-1",
            "orderType=2",
            "orderId=0",
            "orderId=abc",
            "from=invalid",
            "from=2026-10-23&to=2026-10-22")) {
      for (String endpoint :
          List.of("/api/orders/manage/report", "/api/orders/manage/report/export")) {
        mvc.perform(get(endpoint + "?" + query).header("Authorization", token(merchant)))
            .andExpect(status().isBadRequest());
      }
    }
    for (String query : List.of("page=-1", "page=10001", "size=51", "size=0"))
      mvc.perform(
              get("/api/orders/manage/report?" + query).header("Authorization", token(merchant)))
          .andExpect(status().isBadRequest());
  }

  @Test
  void fixedTimestampPaginationIsStableByIdAndPageOutsideResultsIsEmpty() {
    var first = order(day.atStartOfDay(), 1, 1, "T1");
    var second = order(day.atStartOfDay(), 1, 1, "T2");
    assertEquals(second.getId(), service.search(all(), 0, 1).items().getFirst().id());
    assertEquals(first.getId(), service.search(all(), 1, 1).items().getFirst().id());
    assertTrue(service.search(all(), 10, 1).items().isEmpty());
  }
}
