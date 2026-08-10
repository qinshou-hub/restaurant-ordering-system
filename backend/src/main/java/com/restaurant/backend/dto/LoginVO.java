package com.restaurant.backend.dto;


import lombok.Data;


@Data
public class LoginVO {


    //登录凭证
    private String token;


    //用户信息
    private UserVO user;


}