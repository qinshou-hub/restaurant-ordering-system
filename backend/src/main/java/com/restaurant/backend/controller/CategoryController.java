package com.restaurant.backend.controller;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.CategoryDTO;
import com.restaurant.backend.dto.CategoryVO;
import com.restaurant.backend.dto.CategorySortDTO;
import com.restaurant.backend.dto.MenuCategoryDTO;
import com.restaurant.backend.service.CategoryService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(
            CategoryService categoryService
    ) {

        this.categoryService =
                categoryService;

    }

    /**
     * 商家查询全部分类。
     */
    @GetMapping
    public Result<List<CategoryVO>> getAll() {

        return Result.success(
                categoryService
                        .getAllCategories()
        );

    }

    /**
     * 商家添加分类。
     */
    @PostMapping
    public Result<CategoryVO> add(
            @RequestBody CategoryDTO dto
    ) {

        return Result.success(
                categoryService
                        .addCategory(dto)
        );

    }

    /**
     * 商家修改分类。
     */
    @PutMapping("/{id}")
    public Result<CategoryVO> update(
            @PathVariable Long id,
            @RequestBody CategoryDTO dto
    ) {

        return Result.success(
                categoryService
                        .updateCategory(
                                id,
                                dto
                        )
        );

    }

    /**
     * 商家调整分类展示顺序。
     */
    @PutMapping("/sort")
    public Result<List<CategoryVO>> sort(
            @RequestBody CategorySortDTO dto
    ) {
        return Result.success(categoryService.sortCategories(dto));
    }

    /**
     * 商家停用分类。
     */
    @PutMapping("/{id}/down")
    public Result<CategoryVO> down(
            @PathVariable Long id
    ) {

        return Result.success(
                categoryService
                        .downCategory(id)
        );

    }

    /**
     * 商家启用分类。
     */
    @PutMapping("/{id}/up")
    public Result<CategoryVO> up(
            @PathVariable Long id
    ) {

        return Result.success(
                categoryService
                        .upCategory(id)
        );

    }

    /**
     * 顾客查看菜单。
     */
    @GetMapping("/menu")
    public Result<List<MenuCategoryDTO>> menu() {

        return Result.success(
                categoryService.getMenu()
        );

    }

}
