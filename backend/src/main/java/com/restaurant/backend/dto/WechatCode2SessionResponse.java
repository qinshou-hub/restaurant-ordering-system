package com.restaurant.backend.dto;

import lombok.Data;

@Data
public class WechatCode2SessionResponse {

    /**
     * 当前微信用户在本小程序下的唯一标识
     */
    private String openid;

    /**
     * 微信会话密钥。
     *
     * 当前登录流程暂时不使用，
     * 但保留字段以便完整接收微信响应。
     */
    private String session_key;

    /**
     * 同一微信开放平台账号下的统一用户标识。
     *
     * 测试号不一定返回。
     */
    private String unionid;

    /**
     * 微信错误码。
     *
     * 成功时一般不返回，
     * 失败时返回具体数字。
     */
    private Integer errcode;

    /**
     * 微信错误信息。
     */
    private String errmsg;

}