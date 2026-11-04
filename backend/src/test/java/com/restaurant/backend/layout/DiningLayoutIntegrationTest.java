package com.restaurant.backend.layout;

import static com.restaurant.backend.layout.DiningLayoutService.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.restaurant.backend.entity.*;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.restaurant.RestaurantContext;
import com.restaurant.backend.staff.StaffPermissions.Role;
import com.restaurant.backend.util.JwtUtil;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = "spring.datasource.url=jdbc:h2:mem:layout-test;MODE=MySQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DiningLayoutIntegrationTest {
  @Autowired DiningLayoutService service;
  @Autowired RestaurantRepository restaurants;
  @Autowired RestaurantConfigRepository configs;
  @Autowired RestaurantTableRepository tables;
  @Autowired UserRepository users;
  @Autowired MockMvc mvc;
  @Autowired JwtUtil jwt;
  Long restaurant;
  User manager;
  RestaurantTable table;

  User user(Role role) {
    var u = new User();
    u.setOpenid(UUID.randomUUID().toString());
    u.setRole(1);
    u.setRestaurantId(restaurant);
    u.setStaffRole(role);
    u.setNickname("测试员工");
    return users.saveAndFlush(u);
  }

  @BeforeEach
  void setup() {
    var r = new Restaurant();
    r.setName("布局测试店");
    restaurant = restaurants.saveAndFlush(r).getId();
    var c = new RestaurantConfig();
    c.setId(restaurant);
    c.setOrderMode(0);
    configs.saveAndFlush(c);
    RestaurantContext.set(restaurant);
    manager = user(Role.MANAGER);
    table = new RestaurantTable();
    table.setTableCode("A01");
    table.setTableName("大厅一号桌");
    tables.saveAndFlush(table);
  }

  @AfterEach
  void clear() {
    RestaurantContext.set(null);
  }

  Plan plan(String name) {
    return new Plan(
        List.of(
            new Floor(
                "floor1",
                name,
                List.of(
                    new Element(
                        "table1", "TABLE", table.getId(), "", 40, 40, 110, 80, 0, "RECT")))));
  }

  @Test
  void draftsNeverLeakAndPublishDoesNotChangeTable() {
    var p = plan("一楼");
    service.save(manager.getId(), new Command(0L, p), false);
    assertTrue(service.read(manager.getId(), false).plan().floors().isEmpty());
    assertEquals("一楼", service.read(manager.getId(), true).plan().floors().getFirst().name());
    service.save(manager.getId(), new Command(1L, p), true);
    service.save(manager.getId(), new Command(2L, plan("未发布修改")), false);
    assertEquals("一楼", service.read(manager.getId(), false).plan().floors().getFirst().name());
    assertEquals("A01", tables.findById(table.getId()).orElseThrow().getTableCode());
    assertNull(tables.findById(table.getId()).orElseThrow().getActiveDiningBillId());
  }

  @Test
  void staleRevisionRejected() {
    service.save(manager.getId(), new Command(0L, plan("一楼")), false);
    assertThrows(
        BusinessException.class,
        () -> service.save(manager.getId(), new Command(0L, plan("二楼")), true));
  }

  @Test
  void tenantsIsolatedAndCannotReuseForeignTable() {
    var other = new Restaurant();
    other.setName("另一家");
    Long second = restaurants.saveAndFlush(other).getId();
    var c = new RestaurantConfig();
    c.setId(second);
    c.setOrderMode(0);
    configs.saveAndFlush(c);
    service.save(manager.getId(), new Command(0L, plan("一楼")), true);
    RestaurantContext.set(second);
    assertThrows(BusinessException.class, () -> service.read(manager.getId(), false));
    Long previous = restaurant;
    restaurant = second;
    var another = user(Role.OWNER);
    assertTrue(service.read(another.getId(), false).plan().floors().isEmpty());
    assertThrows(
        BusinessException.class,
        () -> service.save(another.getId(), new Command(0L, plan("外店餐桌")), false));
    restaurant = previous;
  }

  @Test
  void httpPermissionsFollowLiveRole() throws Exception {
    for (Role role : List.of(Role.CASHIER, Role.WAITER)) {
      var u = user(role);
      String token = "Bearer " + jwt.generateToken(u);
      mvc.perform(get("/api/dining/manage/layout").header("Authorization", token))
          .andExpect(status().isOk());
      mvc.perform(get("/api/dining/manage/layout/draft").header("Authorization", token))
          .andExpect(status().isForbidden());
      mvc.perform(
              put("/api/dining/manage/layout/publish")
                  .header("Authorization", token)
                  .contentType("application/json")
                  .content("{}"))
          .andExpect(status().isForbidden());
    }
    var cook = user(Role.KITCHEN);
    mvc.perform(
            get("/api/dining/manage/layout")
                .header("Authorization", "Bearer " + jwt.generateToken(cook)))
        .andExpect(status().isForbidden());
    manager.setStaffEnabled(false);
    users.saveAndFlush(manager);
    mvc.perform(
            get("/api/dining/manage/layout/draft")
                .header("Authorization", "Bearer " + jwt.generateToken(manager)))
        .andExpect(status().isForbidden());
  }

  @Test
  void httpManagerCanSaveAndPublish() throws Exception {
    String token = "Bearer " + jwt.generateToken(manager);
    mvc.perform(
            put("/api/dining/manage/layout/draft")
                .header("Authorization", token)
                .contentType("application/json")
                .content("{\"revision\":0,\"plan\":{\"floors\":[]}}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.revision").value(1));
    mvc.perform(
            put("/api/dining/manage/layout/publish")
                .header("Authorization", token)
                .contentType("application/json")
                .content("{\"revision\":1,\"plan\":{\"floors\":[]}}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.published").value(true));
  }

  @Test
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
  void simultaneousFirstSavesCannotOverwrite() throws Exception {
    var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
    var ready = new java.util.concurrent.CountDownLatch(2);
    var start = new java.util.concurrent.CountDownLatch(1);
    try {
      java.util.concurrent.Callable<Boolean> writer =
          () -> {
            RestaurantContext.set(restaurant);
            ready.countDown();
            try {
              start.await(10, java.util.concurrent.TimeUnit.SECONDS);
              service.save(manager.getId(), new Command(0L, plan("同时编辑")), false);
              return true;
            } catch (BusinessException conflict) {
              assertTrue(conflict.getMessage().contains("其他人修改"));
              return false;
            } finally {
              RestaurantContext.set(null);
            }
          };
      var one = pool.submit(writer);
      var two = pool.submit(writer);
      assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS));
      start.countDown();
      assertNotEquals(
          one.get(20, java.util.concurrent.TimeUnit.SECONDS),
          two.get(20, java.util.concurrent.TimeUnit.SECONDS));
      assertEquals(1, service.read(manager.getId(), true).revision());
    } finally {
      pool.shutdownNow();
    }
  }
}
