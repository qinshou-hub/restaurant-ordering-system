package com.restaurant.backend.controller;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.DishDTO;
import com.restaurant.backend.dto.DishDetailVO;
import com.restaurant.backend.dto.DishVO;
import com.restaurant.backend.dto.ManagerDishDetailVO;
import com.restaurant.backend.dto.ManagerPackageConfigVO;
import com.restaurant.backend.dto.MenuDishDTO;
import com.restaurant.backend.dto.PackageConfigDTO;
import com.restaurant.backend.dto.PackageSelectionVO;
import com.restaurant.backend.service.DishPackageService;
import com.restaurant.backend.service.DishService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/dishes")
public class DishController {

    private final DishService dishService;

    private final DishPackageService dishPackageService;

    public DishController(
            DishService dishService,
            DishPackageService dishPackageService
    ) {

        this.dishService =
                dishService;

        this.dishPackageService =
                dishPackageService;

    }

    /**
     * 顾客查询全部可见菜品。
     */
    @GetMapping
    public Result<List<MenuDishDTO>>
    getAll() {

        return Result.success(
                dishService.getAllDishes()
        );

    }

    /**
     * 顾客根据分类查询可见菜品。
     */
    @GetMapping("/category/{categoryId}")
    public Result<List<MenuDishDTO>>
    getByCategory(
            @PathVariable Long categoryId
    ) {

        return Result.success(
                dishService.getByCategory(
                        categoryId
                )
        );

    }

    /**
     * 顾客读取当前可用的套餐分组、选项和最低价格。
     */
    @GetMapping("/{id}/package-selection")
    public Result<PackageSelectionVO> packageSelection(
            @PathVariable Long id
    ) {
        return Result.success(
                dishPackageService.getPackageSelection(id)
        );
    }

    /**
     * 顾客查看可见菜品详情。
     */
    @GetMapping("/{id}/detail")
    public Result<DishDetailVO> detail(
            @PathVariable Long id
    ) {

        return Result.success(
                dishService.getDishDetail(id)
        );

    }

    /**
     * 商家查看全部菜品。
     */
    @GetMapping("/manage")
    public Result<List<DishVO>>
    getManagerDishes() {

        return Result.success(
                dishService
                        .getAllManagerDishes()
        );

    }

    /**
     * 商家查看指定菜品完整资料。
     */
    @GetMapping("/manage/{id}")
    public Result<ManagerDishDetailVO>
    getManagerDishDetail(
            @PathVariable Long id
    ) {

        return Result.success(
                dishService
                        .getManagerDishDetail(id)
        );

    }

    /**
     * 商家读取套餐的完整配置，包括停用分组和停用选项。
     */
    @GetMapping("/manage/{id}/package")
    public Result<ManagerPackageConfigVO>
    getManagerPackageConfig(
            @PathVariable Long id
    ) {
        return Result.success(
                dishPackageService.getManagerConfig(id)
        );
    }

    /**
     * 商家整体保存套餐配置；未提交的旧配置只会停用。
     */
    @PutMapping("/manage/{id}/package")
    public Result<ManagerPackageConfigVO>
    saveManagerPackageConfig(
            @PathVariable Long id,
            @RequestBody PackageConfigDTO dto
    ) {
        return Result.success(
                dishPackageService.saveManagerConfig(id, dto)
        );
    }

    /**
     * 商家添加菜品。
     */
    @PostMapping
    public Result<DishVO> add(
            @RequestBody DishDTO dto
    ) {

        return Result.success(
                dishService.addDish(dto)
        );

    }

    /**
     * 商家修改菜品。
     */
    @PutMapping("/{id}")
    public Result<DishVO> update(
            @PathVariable Long id,
            @RequestBody DishDTO dto
    ) {

        return Result.success(
                dishService.updateDish(
                        id,
                        dto
                )
        );

    }

    /**
     * 商家下架菜品。
     */
    @PutMapping("/{id}/down")
    public Result<DishVO> down(
            @PathVariable Long id
    ) {

        return Result.success(
                dishService.downDish(id)
        );

    }

    /**
     * 商家上架菜品。
     */
    @PutMapping("/{id}/up")
    public Result<DishVO> up(
            @PathVariable Long id
    ) {

        return Result.success(
                dishService.upDish(id)
        );

    }

}
