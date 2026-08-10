package com.restaurant.backend.controller;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.RestaurantTableDTO;
import com.restaurant.backend.dto.RestaurantTableVO;
import com.restaurant.backend.service.RestaurantTableService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tables")
public class RestaurantTableController {

    private final RestaurantTableService service;

    public RestaurantTableController(
            RestaurantTableService service
    ) {

        this.service = service;

    }

    /**
     * 顾客根据编号验证餐桌。
     *
     * 公开接口，只返回启用餐桌。
     */
    @GetMapping("/code/{tableCode}")
    public Result<RestaurantTableVO>
    getByCode(
            @PathVariable String tableCode
    ) {

        return Result.success(
                service.getAvailableByCode(
                        tableCode
                )
        );

    }

    /**
     * 商家查询全部餐桌。
     */
    @GetMapping("/manage")
    public Result<List<RestaurantTableVO>>
    getAllTables() {

        return Result.success(
                service.getAllTables()
        );

    }

    /**
     * 商家新增餐桌。
     */
    @PostMapping
    public Result<RestaurantTableVO>
    addTable(
            @RequestBody
            RestaurantTableDTO dto
    ) {

        return Result.success(
                service.addTable(dto)
        );

    }

    /**
     * 商家修改餐桌。
     */
    @PutMapping("/{id}")
    public Result<RestaurantTableVO>
    updateTable(
            @PathVariable Long id,
            @RequestBody
            RestaurantTableDTO dto
    ) {

        return Result.success(
                service.updateTable(
                        id,
                        dto
                )
        );

    }

    /**
     * 商家启用餐桌。
     */
    @PutMapping("/{id}/up")
    public Result<RestaurantTableVO>
    upTable(
            @PathVariable Long id
    ) {

        return Result.success(
                service.upTable(id)
        );

    }

    /**
     * 商家停用餐桌。
     */
    @PutMapping("/{id}/down")
    public Result<RestaurantTableVO>
    downTable(
            @PathVariable Long id
    ) {

        return Result.success(
                service.downTable(id)
        );

    }

}