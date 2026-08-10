package com.restaurant.backend.dto;


import lombok.Data;


@Data
public class UpdateUserRoleDTO {


    /**
     * 0 普通顾客
     * 1 商家
     * 2 管理员
     */
    private Integer role;


}
