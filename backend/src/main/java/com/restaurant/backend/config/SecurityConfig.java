package com.restaurant.backend.config;

import com.restaurant.backend.security.JwtAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/** 按 HTTP 方法和路由授予最小权限；未列出的新接口默认拒绝。 */
@Configuration
public class SecurityConfig {
  @Bean
  public SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      JwtAuthenticationFilter jwtFilter,
      com.restaurant.backend.restaurant.RestaurantScopeFilter scopeFilter)
      throws Exception {
    return http
        // JWT 由 Authorization 请求头携带，不使用 Cookie 会话。
        .csrf(csrf -> csrf.disable())
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .formLogin(form -> form.disable())
        .httpBasic(basic -> basic.disable())
        .exceptionHandling(
            errors ->
                errors
                    .authenticationEntryPoint(
                        (request, response, error) -> writeError(response, 401, "请先登录"))
                    .accessDeniedHandler(
                        (request, response, error) -> writeError(response, 403, "没有访问权限")))
        .authorizeHttpRequests(
            auth ->
                auth.dispatcherTypeMatchers(DispatcherType.ERROR)
                    .permitAll()
                    // 模拟登录控制器还受 dev & !prod 和配置开关双重限制。
                    .requestMatchers(
                        HttpMethod.POST,
                        "/api/users/mock-login",
                        "/api/users/mock-staff/*",
                        "/api/users/mock-fastfood-owner",
                        "/api/users/wx-login")
                    .permitAll()
                    .requestMatchers(
                        HttpMethod.GET,
                        "/api/categories/menu",
                        "/api/dishes",
                        "/api/dishes/category/**",
                        "/api/dishes/*/detail",
                        "/api/dishes/*/package-selection",
                        "/api/config",
                        "/api/tables/code/**",
                        "/uploads/dishes/**",
                        "/api/restaurants")
                    .permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/users/me")
                    .authenticated()
                    // 顾客权限还需由业务层检查订单归属。
                    .requestMatchers("/api/tables/manage/**")
                    .hasRole("MERCHANT")
                    .requestMatchers("/api/staff/**")
                    .hasRole("MERCHANT")
                    .requestMatchers("/api/dining/manage/**")
                    .hasRole("MERCHANT")
                    .requestMatchers("/api/dining/**")
                    .hasRole("CUSTOMER")
                    .requestMatchers(HttpMethod.POST, "/api/orders")
                    .hasRole("CUSTOMER")
                    .requestMatchers(
                        HttpMethod.GET,
                        "/api/orders/my",
                        "/api/orders/bought",
                        "/api/orders/*/reorder-preview")
                    .hasRole("CUSTOMER")
                    .requestMatchers(HttpMethod.PUT, "/api/orders/*/pay", "/api/orders/*/cancel")
                    .hasRole("CUSTOMER")
                    // 精确路由优先于订单详情通配路由，避免 /my 被商家规则覆盖。
                    .requestMatchers("/api/orders/manage", "/api/orders/manage/**")
                    .hasRole("MERCHANT")
                    .requestMatchers(
                        HttpMethod.GET,
                        "/api/orders/status/**",
                        "/api/orders/code/**",
                        "/api/orders/recent",
                        "/api/orders",
                        "/api/orders/*")
                    .hasRole("MERCHANT")
                    .requestMatchers(HttpMethod.PUT, "/api/orders/*/accept", "/api/orders/*/finish")
                    .hasRole("MERCHANT")
                    // 菜品、图片、分类、餐桌和餐厅配置仅允许经营者维护。
                    .requestMatchers(
                        HttpMethod.GET,
                        "/api/dishes/manage",
                        "/api/dishes/manage/*",
                        "/api/dishes/manage/*/package",
                        "/api/dishes/manage/import/template",
                        "/api/dishes/*/images",
                        "/api/categories",
                        "/api/analytics/sales",
                        "/api/tables/manage")
                    .hasRole("MERCHANT")
                    .requestMatchers(
                        HttpMethod.POST,
                        "/api/dishes",
                        "/api/dishes/*/images",
                        "/api/dishes/manage/import",
                        "/api/categories",
                        "/api/tables",
                        "/api/ocr/recognize")
                    .hasRole("MERCHANT")
                    .requestMatchers(
                        HttpMethod.PUT, "/api/dishes/**", "/api/categories/**", "/api/tables/**")
                    .hasRole("MERCHANT")
                    .requestMatchers(HttpMethod.DELETE, "/api/dishes/*/images/*")
                    .hasRole("MERCHANT")
                    .requestMatchers("/api/admin/**")
                    .hasRole("ADMIN")
                    .anyRequest()
                    .denyAll())
        .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
        .addFilterAfter(
            scopeFilter,
            org.springframework.security.web.access.intercept.AuthorizationFilter.class)
        .build();
  }

  /** 只在安全链执行 JWT 过滤器，避免作为普通 Servlet 过滤器重复注册。 */
  @Bean
  public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(
      JwtAuthenticationFilter filter) {
    FilterRegistrationBean<JwtAuthenticationFilter> registration =
        new FilterRegistrationBean<>(filter);
    registration.setEnabled(false);
    return registration;
  }

  @Bean
  public FilterRegistrationBean<com.restaurant.backend.restaurant.RestaurantScopeFilter>
      scopeFilterRegistration(com.restaurant.backend.restaurant.RestaurantScopeFilter filter) {
    var registration =
        new FilterRegistrationBean<com.restaurant.backend.restaurant.RestaurantScopeFilter>(filter);
    registration.setEnabled(false);
    return registration;
  }

  private static void writeError(HttpServletResponse response, int status, String message)
      throws IOException {
    response.setStatus(status);
    response.setContentType("application/json;charset=UTF-8");
    response
        .getWriter()
        .write("{\"code\":" + status + ",\"message\":\"" + message + "\",\"data\":null}");
  }
}
