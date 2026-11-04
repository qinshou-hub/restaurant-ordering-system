package com.restaurant.backend.staff;

import static com.restaurant.backend.staff.StaffPermissions.*;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.MockLoginDTO;
import com.restaurant.backend.entity.*;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.service.UserService;
import jakarta.persistence.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** 仅开发环境固定测试账号，不接受任意 openid、用户 ID 或餐厅参数。 */
@RestController
@Profile("dev & !prod")
@ConditionalOnProperty(prefix = "app.auth", name = "mock-login-enabled", havingValue = "true")
public class MockStaffController {
  private final UserRepository users;
  private final RestaurantRepository restaurants;
  private final EntityManager em;
  private final UserService login;

  public MockStaffController(UserRepository users, RestaurantRepository restaurants, EntityManager em, UserService login) {
    this.users = users;
    this.restaurants = restaurants;
    this.em = em;
    this.login = login;
  }

  @PostMapping("/api/users/mock-fastfood-owner")
  @Transactional
  public Object fastFoodOwner() {
    var matches = restaurants.findAllByOrderByIdAsc().stream().filter(r -> "快餐测试餐厅".equals(r.getName())).toList();
    if (matches.size() > 1) throw new BusinessException("存在重名快餐测试餐厅，请管理员核对");
    Restaurant r = matches.isEmpty() ? new Restaurant() : em.find(Restaurant.class, matches.getFirst().getId(), LockModeType.PESSIMISTIC_WRITE);
    if (matches.isEmpty()) { r.setName("快餐测试餐厅"); r.setStatus(1); r = em.merge(r); }
    if (!Integer.valueOf(1).equals(r.getStatus())) throw new BusinessException("快餐测试餐厅已停用，请管理员先启用");
    RestaurantConfig config = em.find(RestaurantConfig.class, r.getId(), LockModeType.PESSIMISTIC_WRITE);
    if (config == null) { config = new RestaurantConfig(); config.setId(r.getId()); }
    config.setOrderMode(1);
    em.merge(config);
    String openid = "miniapp_mock_fastfood_owner_001";
    User u = users.findByOpenid(openid);
    if (u == null) { u = new User(); u.setOpenid(openid); u.setRole(1); u.setRestaurantId(r.getId()); }
    else if (!Integer.valueOf(1).equals(u.getRole()) || !r.getId().equals(u.getRestaurantId()) || Boolean.FALSE.equals(u.getStaffEnabled()) || (u.getStaffRole() != null && u.getStaffRole() != Role.OWNER))
      throw new BusinessException("快餐测试店长账号已被调整，请管理员核对，不自动覆盖");
    Long accountId = u.getId();
    var owners = em.createQuery(
            "select owner from User owner where owner.restaurantId=:restaurantId and owner.staffRole=:role",
            User.class)
        .setParameter("restaurantId", r.getId())
        .setParameter("role", Role.OWNER)
        .getResultList();
    if (owners.stream().anyMatch(owner -> accountId == null || !accountId.equals(owner.getId())))
      throw new BusinessException("快餐测试餐厅已有其他店长，请管理员核对后再登录");
    u.setStaffRole(Role.OWNER); u.setNickname("快餐测试店长"); users.saveAndFlush(u);
    MockLoginDTO dto = new MockLoginDTO(); dto.setOpenid(openid); dto.setNickname(u.getNickname());
    return Result.success(login.mockLogin(dto));
  }

  @PostMapping("/api/users/mock-staff/{role}")
  @Transactional
  public Object login(@PathVariable Role role) {
    User original = users.findByOpenid("miniapp_mock_merchant_001");
    if (original == null
        || !Integer.valueOf(1).equals(original.getRole())
        || original.getRestaurantId() == null
        || Boolean.FALSE.equals(original.getStaffEnabled()))
      throw new BusinessException("请管理员先为原测试商家账号分配餐厅并启用");
    Restaurant r =
        em.find(Restaurant.class, original.getRestaurantId(), LockModeType.PESSIMISTIC_WRITE);
    if (r == null || !Integer.valueOf(1).equals(r.getStatus()))
      throw new BusinessException("测试餐厅未启用");
    String openid =
        role == Role.OWNER
            ? original.getOpenid()
            : "miniapp_mock_staff_" + role.name().toLowerCase() + "_001";
    User u = users.findByOpenid(openid);
    if (u == null) {
      u = new User();
      u.setOpenid(openid);
      u.setRole(1);
      u.setRestaurantId(r.getId());
    } else if (!Integer.valueOf(1).equals(u.getRole())
        || !r.getId().equals(u.getRestaurantId())
        || Boolean.FALSE.equals(u.getStaffEnabled()))
      throw new BusinessException("测试员工身份或餐厅已调整，请管理员核对，不自动覆盖");
    if (role == Role.OWNER) {
      var owners =
          em.createQuery(
                  "select u from User u where u.restaurantId=:r and u.staffRole=:role and u.id<>:id",
                  User.class)
              .setParameter("r", r.getId())
              .setParameter("role", Role.OWNER)
              .setParameter("id", u.getId())
              .getResultList();
      if (!owners.isEmpty()) throw new BusinessException("餐厅已有其他店长，请管理员办理交接");
    }
    if (u.getStaffRole() != null && u.getStaffRole() != role)
      throw new BusinessException("测试账号岗位已被调整，不自动覆盖，请管理员核对");
    u.setStaffRole(role);
    u.setNickname("小程序测试" + name(role));
    users.saveAndFlush(u);
    MockLoginDTO dto = new MockLoginDTO();
    dto.setOpenid(openid);
    dto.setNickname(u.getNickname());
    return Result.success(login.mockLogin(dto));
  }
}
