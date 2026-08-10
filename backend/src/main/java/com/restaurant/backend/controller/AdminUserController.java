package com.restaurant.backend.controller;


import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.UpdateUserRoleDTO;
import com.restaurant.backend.dto.UserVO;
import com.restaurant.backend.service.UserService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;


@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {


    private final UserService userService;


    public AdminUserController(
            UserService userService
    ){

        this.userService = userService;

    }


    //管理员查看全部用户
    @GetMapping
    public Result<List<UserVO>> getAllUsers(){


        return Result.success(
                userService.getAllUsers()
        );

    }


    //管理员修改用户角色
    @PutMapping("/{userId}/role")
    public Result<UserVO> updateRole(
            @PathVariable Long userId,
            @RequestBody UpdateUserRoleDTO dto,
            Authentication authentication
    ){


        Long currentAdminId =
                (Long) authentication.getPrincipal();


        return Result.success(
                userService.updateUserRole(
                        userId,
                        dto.getRole(),
                        currentAdminId
                )
        );

    }


}
