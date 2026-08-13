package com.restaurant.backend.controller;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.LoginVO;
import com.restaurant.backend.dto.MockLoginDTO;
import com.restaurant.backend.service.UserService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 仅供本地开发使用的模拟登录入口。
 *
 * 只有 app.auth.mock-login-enabled=true 时才注册 Controller；
 * 生产配置关闭后，/api/users/mock-login 路由不存在。
 */
@RestController
@RequestMapping("/api/users")
@ConditionalOnProperty(
        prefix = "app.auth",
        name = "mock-login-enabled",
        havingValue = "true"
)
public class MockLoginController {

    private final UserService userService;

    public MockLoginController(
            UserService userService
    ) {
        this.userService = userService;
    }

    @PostMapping("/mock-login")
    public Result<LoginVO> mockLogin(
            @RequestBody MockLoginDTO dto
    ) {
        return Result.success(
                userService.mockLogin(dto)
        );
    }

}
