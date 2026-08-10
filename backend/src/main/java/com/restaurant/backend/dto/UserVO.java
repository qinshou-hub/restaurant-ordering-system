package com.restaurant.backend.dto;


import lombok.Data;

import java.time.LocalDateTime;


@Data
public class UserVO {


    private Long id;

    private String openid;

    private String nickname;

    private String avatar;

    private LocalDateTime createTime;

    //用户身份数字
    private Integer role;

    //身份数字对应的身份
    private String roleName;


}
