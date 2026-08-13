package com.restaurant.backend.config;

import com.restaurant.backend.security.JwtAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.HttpMethod;

@Configuration
public class SecurityConfig {


    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtAuthenticationFilter
    ) throws Exception {


        http
                .csrf(csrf ->
                        csrf.disable()
                )

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .formLogin(form ->
                        form.disable()
                )

                .httpBasic(basic ->
                        basic.disable()
                )

                // 未登录访问受保护接口
                .exceptionHandling(exception ->
                        exception

                                .authenticationEntryPoint(
                                        (request, response, error) -> {

                                            response.setStatus(
                                                    HttpServletResponse
                                                            .SC_UNAUTHORIZED
                                            );

                                            response.setContentType(
                                                    "application/json;charset=UTF-8"
                                            );

                                            response.getWriter().write(
                                                    """
                                                    {
                                                      "code": 401,
                                                      "message": "请先登录",
                                                      "data": null
                                                    }
                                                    """
                                            );

                                        }
                                )

                                // 已登录但角色权限不足
                                .accessDeniedHandler(
                                        (request, response, error) -> {

                                            response.setStatus(
                                                    HttpServletResponse
                                                            .SC_FORBIDDEN
                                            );

                                            response.setContentType(
                                                    "application/json;charset=UTF-8"
                                            );

                                            response.getWriter().write(
                                                    """
                                                    {
                                                      "code": 403,
                                                      "message": "没有访问权限",
                                                      "data": null
                                                    }
                                                    """
                                            );

                                        }
                                )
                )

                .authorizeHttpRequests(auth ->
                        auth

                                // 允许 Spring MVC 完成内部错误分发；
                                // 业务接口本身仍由下方规则控制。
                                .dispatcherTypeMatchers(
                                        DispatcherType.ERROR
                                )
                                .permitAll()

                                /*
                                 * 公开接口
                                 */

                                // 开发模拟登录仅在 dev 配置下注册；
                                // prod 中即使安全规则存在，也没有对应 Controller。
                                .requestMatchers(
                                        HttpMethod.POST,
                                        "/api/users/mock-login"
                                )
                                .permitAll()

                                //真实微信登录
                                .requestMatchers(
                                        HttpMethod.POST,
                                        "/api/users/wx-login"
                                )
                                .permitAll()

                                //顾客查看菜单
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/categories/menu"
                                )
                                .permitAll()

                                //顾客查看菜品
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/dishes",
                                        "/api/dishes/category/**",
                                        "/api/dishes/*/detail",
                                        "/api/dishes/*/package-selection"
                                )
                                .permitAll()

                                //小程序读取餐厅订单模式
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/config"
                                )
                                .permitAll()

                                //顾客验证扫码餐桌
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/tables/code/**"
                                )
                                .permitAll()

                                //顾客读取公开菜品图片文件
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/uploads/dishes/**"
                                )
                                .permitAll()


                                /*
                                 * 登录用户通用接口
                                 */

                                //所有已登录角色都可以查看自己的登录信息
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/users/me"
                                )
                                .authenticated()


                                /*
                                * 普通顾客专属接口
                                */

                                //普通顾客创建订单
                                .requestMatchers(
                                        HttpMethod.POST,
                                        "/api/orders"
                                )
                                .hasRole(
                                        "CUSTOMER"
                                )

                                //普通顾客查询自己的订单
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/orders/my"
                                )
                                .hasRole(
                                        "CUSTOMER"
                                )

                                //普通顾客支付、取消自己的订单
                                .requestMatchers(
                                        HttpMethod.PUT,
                                        "/api/orders/*/pay",
                                        "/api/orders/*/cancel"
                                )
                                .hasRole(
                                        "CUSTOMER"
                                )


                                /*
                                 * 商家订单接口
                                 */

                                //商家订单列表、分类和统计
                                .requestMatchers(
                                        "/api/orders/manage",
                                        "/api/orders/manage/**"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )

                                //商家根据状态、订单编号查询和查看最近订单
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/orders/status/**",
                                        "/api/orders/code/**",
                                        "/api/orders/recent"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )

                                //商家查看全部订单
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/orders"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )

                                //商家查看单个订单详情
                                //注意：必须放在 /api/orders/my 规则后面
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/orders/*"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )

                                //商家接单、完成订单
                                .requestMatchers(
                                        HttpMethod.PUT,
                                        "/api/orders/*/accept",
                                        "/api/orders/*/finish"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )


                                /*
                                 * 商家菜品管理
                                 */

                                //商家查询全部菜品
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/dishes/manage",
                                        "/api/dishes/manage/*",
                                        "/api/dishes/manage/*/package",
                                        "/api/dishes/*/images"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )

                                //商家新增菜品
                                .requestMatchers(
                                        HttpMethod.POST,
                                        "/api/dishes",
                                        "/api/dishes/*/images"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )

                                //商家修改、上下架菜品
                                .requestMatchers(
                                        HttpMethod.PUT,
                                        "/api/dishes/**"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )

                                //商家删除菜品图片
                                .requestMatchers(
                                        HttpMethod.DELETE,
                                        "/api/dishes/*/images/*"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )


                                /*
                                 * 商家分类管理
                                 */

                                //商家查询全部分类
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/categories"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )

                                //商家新增分类
                                .requestMatchers(
                                        HttpMethod.POST,
                                        "/api/categories"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )

                                //商家修改、停用、启用分类
                                .requestMatchers(
                                        HttpMethod.PUT,
                                        "/api/categories/**"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )

                                /*
                                 * 商家餐桌管理
                                 */

                                //商家查询全部餐桌
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/tables/manage"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )

                                //商家新增餐桌
                                .requestMatchers(
                                        HttpMethod.POST,
                                        "/api/tables"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )

                                //商家修改、启用、停用餐桌
                                .requestMatchers(
                                        HttpMethod.PUT,
                                        "/api/tables/**"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )


                                /*
                                 * 商家修改餐厅配置
                                 */

                                .requestMatchers(
                                        HttpMethod.PUT,
                                        "/api/config"
                                )
                                .hasAnyRole(
                                        "MERCHANT",
                                        "ADMIN"
                                )


                                /*
                                 * 管理员专属接口
                                 */

                                .requestMatchers(
                                        "/api/admin/**"
                                )
                                .hasRole(
                                        "ADMIN"
                                )

                                // 未明确列出的接口一律拒绝，防止新增路由意外公开。
                                .anyRequest()
                                .denyAll()
                )

                // JWT过滤器放在用户名密码过滤器之前
                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class
                );


        return http.build();

    }

}
