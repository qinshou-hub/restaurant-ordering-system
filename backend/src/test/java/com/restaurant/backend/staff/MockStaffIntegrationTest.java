package com.restaurant.backend.staff;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.restaurant.backend.entity.*;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.restaurant.RestaurantAdminService;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:staff-mock-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
      "app.auth.mock-login-enabled=true"
    })
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class MockStaffIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired UserRepository users;
  @Autowired RestaurantAdminService restaurants;
  @Autowired RestaurantRepository restaurantRepository;
  @Autowired RestaurantConfigRepository restaurantConfigs;
  User original;
  Long restaurant;

  @BeforeEach
  void setup() {
    User admin = new User();
    admin.setOpenid(UUID.randomUUID().toString());
    admin.setRole(2);
    admin = users.saveAndFlush(admin);
    restaurant =
        restaurants
            .save(null, new RestaurantAdminService.RestaurantInput("岗位模拟测试店", 1, 0), admin.getId())
            .id();
    original = new User();
    original.setOpenid("miniapp_mock_merchant_001");
    original.setRole(1);
    original.setRestaurantId(restaurant);
    original = users.saveAndFlush(original);
  }

  @Test
  void fiveEntrancesCreateIndependentFixedAccountsWithServerPermissions() throws Exception {
    for (var role : StaffPermissions.Role.values()) {
      mvc.perform(post("/api/users/mock-staff/" + role.name()))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.user.staffRole").value(role.name()))
          .andExpect(jsonPath("$.data.user.staffRoleName").value(StaffPermissions.name(role)))
          .andExpect(jsonPath("$.data.user.restaurantId").value(restaurant))
          .andExpect(jsonPath("$.data.user.role").value(1));
    }
    assertEquals(
        StaffPermissions.Role.OWNER,
        users.findByOpenid("miniapp_mock_merchant_001").getStaffRole());
    assertEquals(
        StaffPermissions.Role.WAITER,
        users.findByOpenid("miniapp_mock_staff_waiter_001").getStaffRole());
  }

  @Test
  void mockDoesNotOverwriteDisabledOrReassignedStaff() throws Exception {
    mvc.perform(post("/api/users/mock-staff/WAITER")).andExpect(status().isOk());
    User waiter = users.findByOpenid("miniapp_mock_staff_waiter_001");
    waiter.setStaffEnabled(false);
    users.saveAndFlush(waiter);
    mvc.perform(post("/api/users/mock-staff/WAITER")).andExpect(status().isBadRequest());
    assertFalse(waiter.getStaffEnabled());
  }

  @Test
  void fastFoodOwnerEntranceCreatesPickupRestaurantAndFixedOwner() throws Exception {
    mvc.perform(post("/api/users/mock-fastfood-owner"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.user.nickname").value("快餐测试店长"))
        .andExpect(jsonPath("$.data.user.staffRole").value("OWNER"))
        .andExpect(jsonPath("$.data.user.role").value(1));

    User owner = users.findByOpenid("miniapp_mock_fastfood_owner_001");
    assertNotNull(owner);
    assertEquals(1, owner.getRole());
    assertEquals(StaffPermissions.Role.OWNER, owner.getStaffRole());
    assertNotNull(owner.getRestaurantId());
    assertEquals("快餐测试餐厅", restaurantRepository.findById(owner.getRestaurantId()).orElseThrow().getName());
    assertEquals(1, restaurantConfigs.findById(owner.getRestaurantId()).orElseThrow().getOrderMode());
  }
}
