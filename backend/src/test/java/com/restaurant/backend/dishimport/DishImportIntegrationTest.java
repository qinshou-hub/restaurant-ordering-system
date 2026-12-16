package com.restaurant.backend.dishimport;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.restaurant.backend.common.DishType;
import com.restaurant.backend.entity.Category;
import com.restaurant.backend.entity.Dish;
import com.restaurant.backend.entity.Restaurant;
import com.restaurant.backend.entity.User;
import com.restaurant.backend.repository.AuditLogRepository;
import com.restaurant.backend.repository.CategoryRepository;
import com.restaurant.backend.repository.DishRepository;
import com.restaurant.backend.repository.RestaurantRepository;
import com.restaurant.backend.repository.UserRepository;
import com.restaurant.backend.restaurant.RestaurantContext;
import com.restaurant.backend.restaurant.RestaurantFixture;
import com.restaurant.backend.staff.StaffPermissions;
import com.restaurant.backend.util.JwtUtil;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = "spring.datasource.url=jdbc:h2:mem:dish-import-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DishImportIntegrationTest extends RestaurantFixture {
  @Autowired MockMvc mvc;
  @Autowired JwtUtil jwt;
  @Autowired UserRepository users;
  @Autowired CategoryRepository categories;
  @Autowired DishRepository dishes;
  @Autowired AuditLogRepository auditLogs;
  @Autowired RestaurantRepository restaurants;
  private User merchant;
  private User customer;
  private User admin;

  @BeforeEach
  void setup() {
    merchant = user(1, 1L, StaffPermissions.Role.OWNER);
    customer = user(0, null, null);
    admin = user(2, null, null);
  }

  @Test
  void templateDownloadIsMerchantOnlyAndReturnsWorkbook() throws Exception {
    byte[] body =
        mvc.perform(
                get("/api/dishes/manage/import/template")
                    .header("Authorization", bearer(merchant)))
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CONTENT_TYPE, org.hamcrest.Matchers.containsString("spreadsheetml.sheet")))
            .andExpect(header().exists("X-Export-Filename"))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(body))) {
      assertNotNull(workbook.getSheet(DishImportTemplate.SHEET_NAME));
      assertEquals(
          DishImportTemplate.CATEGORY,
          workbook.getSheet(DishImportTemplate.SHEET_NAME).getRow(0).getCell(0).getStringCellValue());
    }
    mvc.perform(
            get("/api/dishes/manage/import/template")
                .header("Authorization", bearer(customer)))
        .andExpect(status().isForbidden());
    mvc.perform(
            get("/api/dishes/manage/import/template")
                .header("Authorization", bearer(admin)))
        .andExpect(status().isForbidden());
  }

  @Test
  void importCreatesMissingCategoriesReusesExistingOnesAndAuditsEachWrite() throws Exception {
    Category existing = category("川菜", 5);
    long categoryCount = categories.count();
    long dishCount = dishes.count();
    long auditCount = auditLogs.count();
    byte[] file =
        workbook(
            DishImportTemplate.COLUMNS.toArray(String[]::new),
            new Object[] {"川菜", "宫保鸡丁", 28.5, "微辣", "鸡肉鲜嫩", "", "NORMAL"},
            new Object[] {"凉菜", "拍黄瓜", "12", "", "", "", null});

    mvc.perform(
            multipart("/api/dishes/manage/import")
                .file(upload(file))
                .header("Authorization", bearer(merchant)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.success").value(true))
        .andExpect(jsonPath("$.data.totalRows").value(2))
        .andExpect(jsonPath("$.data.createdCategories").value(1))
        .andExpect(jsonPath("$.data.createdDishes").value(2))
        .andExpect(jsonPath("$.data.errors.length()").value(0));

    assertEquals(categoryCount + 1, categories.count());
    assertEquals(dishCount + 2, dishes.count());
    assertEquals(auditCount + 3, auditLogs.count());
    Category newCategory =
        categories.findAllByOrderBySortOrderAscIdAsc().stream()
            .filter(c -> "凉菜".equals(c.getName()))
            .findFirst()
            .orElseThrow();
    assertEquals(1, newCategory.getStatus());
    assertTrue(newCategory.getSortOrder() > existing.getSortOrder());
    Dish first =
        dishes.findAllWithCategoryByOrderByIdAsc().stream()
            .filter(d -> "宫保鸡丁".equals(d.getName()))
            .findFirst()
            .orElseThrow();
    assertEquals(existing.getId(), first.getCategory().getId());
    assertEquals(28.5, first.getPrice());
    assertEquals("微辣", first.getDescription());
    assertEquals("鸡肉鲜嫩", first.getDetailDescription());
    assertEquals(1, first.getStatus());
    assertEquals(DishType.NORMAL, first.getDishType());
    assertEquals(1L, first.getRestaurantId());
    Dish second =
        dishes.findAllWithCategoryByOrderByIdAsc().stream()
            .filter(d -> "拍黄瓜".equals(d.getName()))
            .findFirst()
            .orElseThrow();
    assertEquals(newCategory.getId(), second.getCategory().getId());
    assertEquals(12.0, second.getPrice());
  }

  @Test
  void anyRowErrorRejectsWholeFileAndWritesNothing() throws Exception {
    long categoryCount = categories.count();
    long dishCount = dishes.count();
    byte[] file =
        workbook(
            DishImportTemplate.COLUMNS.toArray(String[]::new),
            new Object[] {"新分类", "新菜品", 18, "", "", "", "NORMAL"},
            new Object[] {"新分类", "新菜品", 20, "", "", "", "NORMAL"},
            new Object[] {"新分类", "坏价格", "abc", "", "", "", "NORMAL"});

    mvc.perform(
            multipart("/api/dishes/manage/import")
                .file(upload(file))
                .header("Authorization", bearer(merchant)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.success").value(false))
        .andExpect(jsonPath("$.data.totalRows").value(3))
        .andExpect(jsonPath("$.data.createdCategories").value(0))
        .andExpect(jsonPath("$.data.createdDishes").value(0))
        .andExpect(jsonPath("$.data.errors.length()").value(2))
        .andExpect(jsonPath("$.data.errors[0].row").value(3))
        .andExpect(jsonPath("$.data.errors[1].row").value(4));

    assertEquals(categoryCount, categories.count());
    assertEquals(dishCount, dishes.count());
    assertTrue(categories.findAllByOrderBySortOrderAscIdAsc().stream().noneMatch(c -> "新分类".equals(c.getName())));
  }

  @Test
  void existingDishInSameCategoryIsReportedAsDuplicate() throws Exception {
    Category existing = category("川菜", 0);
    Dish dish = new Dish();
    dish.setName("宫保鸡丁");
    dish.setPrice(28.0);
    dish.setStatus(1);
    dish.setDishType(DishType.NORMAL);
    dish.setCategory(existing);
    dishes.saveAndFlush(dish);
    long categoryCount = categories.count();
    long dishCount = dishes.count();
    byte[] file =
        workbook(
            DishImportTemplate.COLUMNS.toArray(String[]::new),
            new Object[] {"川菜", "宫保鸡丁", 99, "", "", "", "NORMAL"});

    mvc.perform(
            multipart("/api/dishes/manage/import")
                .file(upload(file))
                .header("Authorization", bearer(merchant)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.success").value(false))
        .andExpect(jsonPath("$.data.createdCategories").value(0))
        .andExpect(jsonPath("$.data.createdDishes").value(0))
        .andExpect(jsonPath("$.data.errors[0].row").value(2))
        .andExpect(jsonPath("$.data.errors[0].message").value("该分类下已存在同名菜品"));
    assertEquals(categoryCount, categories.count());
    assertEquals(dishCount, dishes.count());
  }

  @Test
  void importIsScopedToCurrentRestaurant() throws Exception {
    Category categoryA = category("川菜", 0);
    Dish dishA = new Dish();
    dishA.setName("宫保鸡丁");
    dishA.setPrice(28.0);
    dishA.setStatus(1);
    dishA.setDishType(DishType.NORMAL);
    dishA.setCategory(categoryA);
    dishes.saveAndFlush(dishA);

    Restaurant restaurantB = new Restaurant();
    restaurantB.setName("B店");
    restaurantB.setStatus(1);
    restaurantB = restaurants.saveAndFlush(restaurantB);
    User merchantB = user(1, restaurantB.getId(), StaffPermissions.Role.OWNER);
    byte[] file =
        workbook(
            DishImportTemplate.COLUMNS.toArray(String[]::new),
            new Object[] {"川菜", "宫保鸡丁", 28, "", "", "", "NORMAL"});

    mvc.perform(
            multipart("/api/dishes/manage/import")
                .file(upload(file))
                .header("Authorization", bearer(merchantB)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.success").value(true))
        .andExpect(jsonPath("$.data.createdCategories").value(1))
        .andExpect(jsonPath("$.data.createdDishes").value(1));

    RestaurantContext.set(restaurantB.getId());
    try {
      var categoryRows = categories.findAllByOrderBySortOrderAscIdAsc();
      var dishRows = dishes.findAllWithCategoryByOrderByIdAsc();
      assertEquals(1, categoryRows.size());
      assertEquals(1, dishRows.size());
      assertEquals(restaurantB.getId(), categoryRows.get(0).getRestaurantId());
      assertEquals(restaurantB.getId(), dishRows.get(0).getRestaurantId());
      assertEquals("川菜", dishRows.get(0).getCategory().getName());
    } finally {
      RestaurantContext.set(1L);
    }
  }

  @Test
  void customerAdminAndLimitedStaffCannotImport() throws Exception {
    byte[] file =
        workbook(
            DishImportTemplate.COLUMNS.toArray(String[]::new),
            new Object[] {"川菜", "宫保鸡丁", 28, "", "", "", "NORMAL"});
    mvc.perform(
            multipart("/api/dishes/manage/import")
                .file(upload(file))
                .header("Authorization", bearer(customer)))
        .andExpect(status().isForbidden());
    mvc.perform(
            multipart("/api/dishes/manage/import")
                .file(upload(file))
                .header("Authorization", bearer(admin)))
        .andExpect(status().isForbidden());
    User waiter = user(1, 1L, StaffPermissions.Role.WAITER);
    mvc.perform(
            multipart("/api/dishes/manage/import")
                .file(upload(file))
                .header("Authorization", bearer(waiter)))
        .andExpect(status().isForbidden());
  }

  @Test
  void invalidFileFormatReturnsBadRequest() throws Exception {
    MockMultipartFile file =
        new MockMultipartFile("file", "dishes.xls", null, new byte[] {1, 2, 3});
    mvc.perform(
            multipart("/api/dishes/manage/import")
                .file(file)
                .header("Authorization", bearer(merchant)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("仅支持.xlsx格式的Excel文件"));
  }

  private User user(int role, Long restaurantId, StaffPermissions.Role staffRole) {
    User user = new User();
    user.setOpenid("dish-import-" + UUID.randomUUID());
    user.setNickname("导入测试");
    user.setRole(role);
    user.setStaffRole(staffRole);
    user.setStaffEnabled(true);
    user.setRestaurantId(restaurantId);
    return users.saveAndFlush(user);
  }

  private String bearer(User user) {
    return "Bearer " + jwt.generateToken(user);
  }

  private Category category(String name, int sortOrder) {
    Category category = new Category();
    category.setName(name);
    category.setStatus(1);
    category.setSortOrder(sortOrder);
    return categories.saveAndFlush(category);
  }

  private MockMultipartFile upload(byte[] bytes) {
    return new MockMultipartFile(
        "file",
        "菜品导入.xlsx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        bytes);
  }

  private byte[] workbook(String[] header, Object[]... rows) throws Exception {
    try (XSSFWorkbook workbook = new XSSFWorkbook();
        ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      Sheet sheet = workbook.createSheet(DishImportTemplate.SHEET_NAME);
      Row headerRow = sheet.createRow(0);
      for (int index = 0; index < header.length; index++) {
        headerRow.createCell(index).setCellValue(header[index]);
      }
      for (int rowIndex = 0; rowIndex < rows.length; rowIndex++) {
        Row row = sheet.createRow(rowIndex + 1);
        ArrayList<Object> values = new ArrayList<>(Arrays.asList(rows[rowIndex]));
        for (int column = 0; column < values.size(); column++) {
          Object value = values.get(column);
          if (value instanceof Number number) {
            row.createCell(column).setCellValue(number.doubleValue());
          } else if (value instanceof String text) {
            row.createCell(column).setCellValue(text);
          }
        }
      }
      workbook.write(output);
      return output.toByteArray();
    }
  }
}
