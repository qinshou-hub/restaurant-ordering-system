package com.restaurant.backend.dto;

import lombok.Data;

@Data
public class WxLoginDTO {

    /**
     * 小程序通过 wx.login()
     * 获得的临时登录凭证
     */
    private String code;

}
