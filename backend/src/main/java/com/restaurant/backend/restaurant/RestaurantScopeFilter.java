package com.restaurant.backend.restaurant;

import com.restaurant.backend.entity.User;
import com.restaurant.backend.repository.*;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** 商家范围只取数据库绑定；顾客显式选择餐厅，不能借此扩大商家权限。 */
@Component
public class RestaurantScopeFilter extends OncePerRequestFilter {
  private final UserRepository users;
  private final RestaurantRepository restaurants;

  public RestaurantScopeFilter(UserRepository users, RestaurantRepository restaurants) {
    this.users = users;
    this.restaurants = restaurants;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String p = request.getRequestURI().substring(request.getContextPath().length());
    return !p.matches(
        "/api/(dishes|categories|tables|orders|analytics|config|ocr|dining|staff)(/.*)?");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    User user =
        auth != null && auth.getPrincipal() instanceof Long id
            ? users.findById(id).orElse(null)
            : null;
    Long id;
    if (auth != null && auth.getPrincipal() instanceof Long && user == null) {
      reject(response, 401, "账号不存在，请重新登录");
      return;
    }
    if (user != null) {
      String role =
          switch (user.getRole() == null ? -1 : user.getRole()) {
            case 0 -> "ROLE_CUSTOMER";
            case 1 -> "ROLE_MERCHANT";
            case 2 -> "ROLE_ADMIN";
            default -> "";
          };
      if (auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals(role))) {
        reject(response, 403, "账号权限已变化，请刷新后重试");
        return;
      }
    }
    if (user != null && Integer.valueOf(1).equals(user.getRole())) {
      id = user.getRestaurantId();
      String path = request.getRequestURI().substring(request.getContextPath().length());
      if (!com.restaurant.backend.staff.StaffGate.allowed(user, request.getMethod(), path)) {
        reject(response, 403, "当前岗位无权执行此操作，或尚未分配岗位");
        return;
      }
      if (id == null) {
        reject(response, 403, "商家尚未分配餐厅，请联系管理员");
        return;
      }
    } else {
      String raw = request.getHeader("X-Restaurant-Id");
      if (raw == null) raw = request.getParameter("restaurantId");
      try {
        id = Long.valueOf(raw == null ? "" : raw);
        if (id <= 0) throw new NumberFormatException();
      } catch (NumberFormatException e) {
        reject(response, 400, "请选择有效餐厅");
        return;
      }
    }
    var restaurant = restaurants.findById(id).orElse(null);
    if (restaurant == null || !Integer.valueOf(1).equals(restaurant.getStatus())) {
      reject(response, 403, "餐厅不存在或已停用");
      return;
    }
    Long previous = RestaurantContext.current();
    try {
      RestaurantContext.set(id);
      chain.doFilter(request, response);
    } finally {
      RestaurantContext.set(previous);
    }
  }

  private void reject(HttpServletResponse response, int status, String message) throws IOException {
    response.setStatus(status);
    response.setContentType("application/json;charset=UTF-8");
    response
        .getWriter()
        .write("{\"code\":" + status + ",\"message\":\"" + message + "\",\"data\":null}");
  }
}
