package com.restaurant.backend.controller;

import com.restaurant.backend.audit.AdminQueryService;
import com.restaurant.backend.audit.AdminQueryService.UserRow;
import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.AdminPage;
import com.restaurant.backend.dto.UpdateUserRoleDTO;
import com.restaurant.backend.dto.UserVO;
import com.restaurant.backend.service.UserService;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

  private final UserService userService;
  private final AdminQueryService queries;
  private final com.restaurant.backend.restaurant.RestaurantAdminService restaurantAdmin;

  public AdminUserController(
      UserService userService,
      AdminQueryService queries,
      com.restaurant.backend.restaurant.RestaurantAdminService restaurantAdmin) {
    this.restaurantAdmin = restaurantAdmin;

    this.userService = userService;
    this.queries = queries;
  }

  /** 分页列表只暴露授权管理所需字段，不返回 openid 等身份信息。 */
  @GetMapping("/page")
  public Result<AdminPage<UserRow>> page(
      @RequestParam(required = false) Long userId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return Result.success(queries.users(userId, page, size));
  }

  // 管理员查看全部用户
  @GetMapping
  public Result<List<UserVO>> getAllUsers() {

    return Result.success(userService.getAllUsers());
  }

  // 管理员修改用户角色
  @PutMapping("/{userId}/role")
  public Result<UserRow> updateRole(
      @PathVariable Long userId,
      @RequestBody UpdateUserRoleDTO dto,
      Authentication authentication) {

    Long currentAdminId = (Long) authentication.getPrincipal();

    return Result.success(
        UserRow.of(
            restaurantAdmin.assign(userId, dto.getRole(), dto.getRestaurantId(), currentAdminId)));
  }
}
