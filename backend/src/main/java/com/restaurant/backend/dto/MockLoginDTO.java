package com.restaurant.backend.dto;


import lombok.Data;


@Data
public class MockLoginDTO {


    //模拟微信用户唯一标识
    private String openid;


    //用户昵称
    private String nickname;


    //用户头像
    private String avatar;


}
