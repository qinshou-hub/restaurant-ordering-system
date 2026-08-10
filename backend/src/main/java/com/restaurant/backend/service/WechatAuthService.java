package com.restaurant.backend.service;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.restaurant.backend.dto.WechatCode2SessionResponse;
import com.restaurant.backend.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Service
public class WechatAuthService {

    private static final Logger log =
            LoggerFactory.getLogger(
                    WechatAuthService.class
            );

    private final String appId;

    private final String appSecret;

    private final RestClient restClient;

    private final Gson gson;

    public WechatAuthService(
            @Value("${wechat.miniapp.app-id:}")
            String appId,

            @Value("${wechat.miniapp.app-secret:}")
            String appSecret
    ) {

        this.appId = appId;
        this.appSecret = appSecret;

        this.restClient =
                RestClient.create(
                        "https://api.weixin.qq.com"
                );

        this.gson = new Gson();

    }

    /**
     * 使用小程序临时code换取微信openid。
     */
    public String getOpenid(String code) {

        checkWechatConfig();

        if (
                code == null
                        ||
                        code.isBlank()
        ) {

            throw new BusinessException(
                    "微信登录code不能为空"
            );

        }

        String responseBody;

        try {

            /*
             * 微信接口可能返回JSON内容，
             * 但Content-Type却是text/plain。
             *
             * 因此不能直接使用：
             *
             * body(WechatCode2SessionResponse.class)
             *
             * 而是先按String接收，再主动解析JSON。
             */
            responseBody =
                    restClient
                            .get()
                            .uri(uriBuilder ->
                                    uriBuilder
                                            .path(
                                                    "/sns/jscode2session"
                                            )
                                            .queryParam(
                                                    "appid",
                                                    appId
                                            )
                                            .queryParam(
                                                    "secret",
                                                    appSecret
                                            )
                                            .queryParam(
                                                    "js_code",
                                                    code.trim()
                                            )
                                            .queryParam(
                                                    "grant_type",
                                                    "authorization_code"
                                            )
                                            .build()
                            )
                            .retrieve()
                            .body(String.class);

        } catch (
                RestClientResponseException e
        ) {

            String responseText =
                    e.getResponseBodyAsString();

            log.error(
                    "微信接口返回HTTP异常，状态码={}，响应={}",
                    e.getStatusCode().value(),
                    sanitizeErrorMessage(
                            responseText
                    )
            );

            throw new BusinessException(
                    "微信登录接口返回HTTP异常，状态码："
                            + e.getStatusCode().value()
            );

        } catch (RestClientException e) {

            Throwable rootCause =
                    findRootCause(e);

            String safeMessage =
                    sanitizeErrorMessage(
                            rootCause.getMessage()
                    );

            log.error(
                    "调用微信登录接口失败，异常类型={}，根因类型={}，根因信息={}",
                    e.getClass().getName(),
                    rootCause
                            .getClass()
                            .getName(),
                    safeMessage
            );

            throw new BusinessException(
                    "调用微信登录接口失败："
                            + rootCause
                            .getClass()
                            .getSimpleName()
                            + "："
                            + safeMessage
            );

        }

        if (
                responseBody == null
                        ||
                        responseBody.isBlank()
        ) {

            throw new BusinessException(
                    "微信登录服务器没有返回数据"
            );

        }

        WechatCode2SessionResponse response;

        try {

            response =
                    gson.fromJson(
                            responseBody,
                            WechatCode2SessionResponse.class
                    );

        } catch (JsonSyntaxException e) {

            log.error(
                    "微信登录响应不是有效JSON，响应内容={}",
                    sanitizeErrorMessage(
                            responseBody
                    )
            );

            throw new BusinessException(
                    "微信登录响应解析失败"
            );

        }

        if (response == null) {

            throw new BusinessException(
                    "微信登录响应解析结果为空"
            );

        }

        /*
         * 微信业务错误。
         *
         * 网络和JSON解析可能都成功，
         * 但AppID、AppSecret或code无效。
         */
        if (
                response.getErrcode() != null
                        &&
                        response.getErrcode() != 0
        ) {

            String errorMessage =
                    response.getErrmsg() == null
                            ||
                            response
                                    .getErrmsg()
                                    .isBlank()
                            ? "未知微信登录错误"
                            : response.getErrmsg();

            log.warn(
                    "微信登录业务失败，错误码={}，错误信息={}",
                    response.getErrcode(),
                    errorMessage
            );

            throw new BusinessException(
                    "微信登录失败："
                            + errorMessage
                            + "，错误码："
                            + response.getErrcode()
            );

        }

        if (
                response.getOpenid() == null
                        ||
                        response
                                .getOpenid()
                                .isBlank()
        ) {

            log.error(
                    "微信登录响应没有openid，响应内容={}",
                    sanitizeErrorMessage(
                            responseBody
                    )
            );

            throw new BusinessException(
                    "微信登录成功，但没有返回openid"
            );

        }

        return response
                .getOpenid()
                .trim();

    }

    /**
     * 检查微信服务端配置。
     */
    private void checkWechatConfig() {

        if (
                appId == null
                        ||
                        appId.isBlank()
        ) {

            throw new BusinessException(
                    "后端尚未配置微信小程序AppID"
            );

        }

        if (
                appSecret == null
                        ||
                        appSecret.isBlank()
        ) {

            throw new BusinessException(
                    "后端尚未配置微信小程序AppSecret"
            );

        }

    }

    /**
     * 找出最底层异常。
     */
    private Throwable findRootCause(
            Throwable throwable
    ) {

        Throwable current = throwable;

        while (
                current.getCause() != null
                        &&
                        current.getCause()
                                != current
        ) {

            current = current.getCause();

        }

        return current;

    }

    /**
     * 清理错误信息，防止AppSecret进入日志。
     */
    private String sanitizeErrorMessage(
            String message
    ) {

        if (
                message == null
                        ||
                        message.isBlank()
        ) {

            return "无详细错误信息";

        }

        String safeMessage = message;

        if (
                appSecret != null
                        &&
                        !appSecret.isBlank()
        ) {

            safeMessage =
                    safeMessage.replace(
                            appSecret,
                            "***"
                    );

        }

        return limitText(
                safeMessage
        );

    }

    /**
     * 限制日志长度。
     */
    private String limitText(
            String text
    ) {

        if (text == null) {

            return "";

        }

        int maxLength = 500;

        if (
                text.length()
                        <= maxLength
        ) {

            return text;

        }

        return text.substring(
                0,
                maxLength
        ) + "...";

    }

}