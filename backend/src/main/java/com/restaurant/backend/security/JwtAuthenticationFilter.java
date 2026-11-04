package com.restaurant.backend.security;

import com.restaurant.backend.common.UserRole;
import com.restaurant.backend.entity.User;
import com.restaurant.backend.repository.UserRepository;
import com.restaurant.backend.util.JwtUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private final JwtUtil jwtUtil;

  private final UserRepository userRepository;

  public JwtAuthenticationFilter(JwtUtil jwtUtil, UserRepository userRepository) {

    this.jwtUtil = jwtUtil;
    this.userRepository = userRepository;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {

    String authorization = request.getHeader("Authorization");

    // 没有携带 Token，继续以未登录身份访问
    if (authorization == null || !authorization.startsWith("Bearer ")) {

      filterChain.doFilter(request, response);

      return;
    }

    // 去掉前面的 "Bearer "
    String token = authorization.substring(7);

    // Token 无效时继续以未登录身份访问
    Long userId = jwtUtil.resolveUserId(token).orElse(null);
    if (userId == null) {

      filterChain.doFilter(request, response);

      return;
    }

    // 当前请求还没有认证身份时才处理
    if (SecurityContextHolder.getContext().getAuthentication() == null) {

      // 角色以数据库为准，管理员撤销权限后无需等待旧 Token 过期。
      User user = userRepository.findById(userId).orElse(null);

      if (user != null) {
        if (Integer.valueOf(1).equals(user.getRole())
            && Boolean.FALSE.equals(user.getStaffEnabled())) {
          response.setStatus(403);
          response.setContentType("application/json;charset=UTF-8");
          response.getWriter().write("{\"code\":403,\"message\":\"员工账号已停用\",\"data\":null}");
          return;
        }

        String authority = UserRole.getAuthority(user.getRole());

        if (authority != null) {

          UsernamePasswordAuthenticationToken authentication =
              UsernamePasswordAuthenticationToken.authenticated(
                  user.getId(), null, List.of(new SimpleGrantedAuthority(authority)));

          authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

          SecurityContext context = SecurityContextHolder.createEmptyContext();

          context.setAuthentication(authentication);

          SecurityContextHolder.setContext(context);
        }
      }
    }

    filterChain.doFilter(request, response);
  }
}
