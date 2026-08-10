package com.restaurant.backend.controller;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.LoginVO;
import com.restaurant.backend.dto.MockLoginDTO;
import com.restaurant.backend.dto.UserVO;
import com.restaurant.backend.dto.WxLoginDTO;
import com.restaurant.backend.service.UserService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(
            UserService userService
    ) {

        this.userService = userService;

    }

    /**
     * 开发阶段模拟登录。
     */
    @PostMapping("/mock-login")
    public Result<LoginVO> mockLogin(
            @RequestBody MockLoginDTO dto
    ) {

        return Result.success(
                userService.mockLogin(dto)
        );

    }

    /**
     * 真实微信小程序登录。
     */
    @PostMapping("/wx-login")
    public Result<LoginVO> wxLogin(
            @RequestBody WxLoginDTO dto
    ) {

        return Result.success(
                userService.wxLogin(dto)
        );

    }

    /**
     * 查询当前登录用户。
     */
    @GetMapping("/me")
    public Result<UserVO> me(
            Authentication authentication
    ) {

        Long userId =
                (Long) authentication
                        .getPrincipal();

        return Result.success(
                userService.getUserById(userId)
        );

    }

}