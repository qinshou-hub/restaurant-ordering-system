package com.restaurant.backend.controller;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.RestaurantConfigDTO;
import com.restaurant.backend.dto.RestaurantConfigVO;
import com.restaurant.backend.service.RestaurantConfigService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/config")
public class RestaurantConfigController {

    private final RestaurantConfigService service;

    public RestaurantConfigController(
            RestaurantConfigService service
    ) {

        this.service = service;

    }

    /**
     * 顾客、商家读取餐厅配置。
     *
     * GET /api/config
     */
    @GetMapping
    public Result<RestaurantConfigVO> get() {

        return Result.success(
                service.getConfig()
        );

    }

    /**
     * 商家修改餐厅配置。
     *
     * PUT /api/config
     */
    @PutMapping
    public Result<RestaurantConfigVO> update(
            @RequestBody RestaurantConfigDTO dto
    ) {

        return Result.success(
                service.updateConfig(dto)
        );

    }

}