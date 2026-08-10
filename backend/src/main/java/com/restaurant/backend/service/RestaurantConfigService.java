package com.restaurant.backend.service;

import com.restaurant.backend.dto.RestaurantConfigDTO;
import com.restaurant.backend.dto.RestaurantConfigVO;
import com.restaurant.backend.entity.RestaurantConfig;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.RestaurantConfigRepository;
import org.springframework.stereotype.Service;

@Service
public class RestaurantConfigService {

    /**
     * 当前项目只有一家餐厅，
     * 固定使用ID=1这一条配置。
     */
    private static final long CONFIG_ID = 1L;

    /**
     * 订单模式。
     */
    private static final int MODE_TABLE = 0;
    private static final int MODE_PICKUP = 1;
    private static final int MODE_BOTH = 2;

    private final RestaurantConfigRepository repository;

    public RestaurantConfigService(
            RestaurantConfigRepository repository
    ) {

        this.repository = repository;

    }

    /**
     * 对外查询餐厅配置。
     */
    public RestaurantConfigVO getConfig() {

        RestaurantConfig config =
                getConfigEntity();

        validateStoredMode(
                config.getOrderMode()
        );

        return convertVO(config);

    }

    /**
     * OrderService等内部业务直接取得订单模式。
     */
    public Integer getOrderMode() {

        RestaurantConfig config =
                getConfigEntity();

        Integer orderMode =
                config.getOrderMode();

        validateStoredMode(
                orderMode
        );

        return orderMode;

    }

    /**
     * 商家修改订单模式。
     */
    public RestaurantConfigVO updateConfig(
            RestaurantConfigDTO dto
    ) {

        if (dto == null) {

            throw new BusinessException(
                    "餐厅配置参数不能为空"
            );

        }

        Integer orderMode =
                dto.getOrderMode();

        validateRequestedMode(
                orderMode
        );

        /*
         * 必须修改已有的ID=1配置，
         * 绝不能根据前端传入ID创建新记录。
         */
        RestaurantConfig config =
                getConfigEntity();

        config.setOrderMode(
                orderMode
        );

        RestaurantConfig saved =
                repository.save(config);

        return convertVO(saved);

    }

    /**
     * 取得唯一配置实体。
     */
    private RestaurantConfig getConfigEntity() {

        return repository
                .findById(CONFIG_ID)
                .orElseThrow(
                        () ->
                                new BusinessException(
                                        "餐厅配置不存在"
                                )
                );

    }

    /**
     * 校验商家提交的模式。
     */
    private void validateRequestedMode(
            Integer orderMode
    ) {

        if (orderMode == null) {

            throw new BusinessException(
                    "订单模式不能为空"
            );

        }

        if (
                orderMode != MODE_TABLE
                        &&
                        orderMode != MODE_PICKUP
                        &&
                        orderMode != MODE_BOTH
        ) {

            throw new BusinessException(
                    "订单模式错误"
            );

        }

    }

    /**
     * 校验数据库当前配置。
     *
     * 防止数据库被手工改成非法值后
     * 出现权限绕过。
     */
    private void validateStoredMode(
            Integer orderMode
    ) {

        if (
                orderMode == null
                        ||
                        (
                                orderMode != MODE_TABLE
                                        &&
                                        orderMode != MODE_PICKUP
                                        &&
                                        orderMode != MODE_BOTH
                        )
        ) {

            throw new BusinessException(
                    "餐厅订单模式配置无效"
            );

        }

    }

    /**
     * Entity转VO。
     */
    private RestaurantConfigVO convertVO(
            RestaurantConfig config
    ) {

        RestaurantConfigVO vo =
                new RestaurantConfigVO();

        Integer mode =
                config.getOrderMode();

        vo.setId(
                config.getId()
        );

        vo.setOrderMode(
                mode
        );

        vo.setOrderModeName(
                getModeName(mode)
        );

        vo.setTableOrderSupported(
                mode == MODE_TABLE
                        ||
                        mode == MODE_BOTH
        );

        vo.setPickupOrderSupported(
                mode == MODE_PICKUP
                        ||
                        mode == MODE_BOTH
        );

        return vo;

    }

    /**
     * 模式中文名称。
     */
    private String getModeName(
            Integer mode
    ) {

        if (mode == MODE_TABLE) {

            return "仅桌号点餐";

        }

        if (mode == MODE_PICKUP) {

            return "仅到店取餐";

        }

        if (mode == MODE_BOTH) {

            return "桌号点餐 + 到店取餐";

        }

        return "未知模式";

    }

}