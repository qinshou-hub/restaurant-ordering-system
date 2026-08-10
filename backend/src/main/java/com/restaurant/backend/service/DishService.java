package com.restaurant.backend.service;

import com.restaurant.backend.dto.DishDTO;
import com.restaurant.backend.dto.DishVO;
import com.restaurant.backend.dto.MenuDishDTO;
import com.restaurant.backend.entity.Category;
import com.restaurant.backend.entity.Dish;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.CategoryRepository;
import com.restaurant.backend.repository.DishRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DishService {

    private static final int STATUS_DOWN = 0;

    private static final int STATUS_UP = 1;

    private final DishRepository dishRepository;

    private final CategoryRepository categoryRepository;

    public DishService(
            DishRepository dishRepository,
            CategoryRepository categoryRepository
    ) {

        this.dishRepository =
                dishRepository;

        this.categoryRepository =
                categoryRepository;

    }

    /**
     * 顾客查询全部可见菜品。
     */
    public List<MenuDishDTO> getAllDishes() {

        return dishRepository
                .findAvailableDishes()
                .stream()
                .map(this::convertMenuDTO)
                .toList();

    }

    /**
     * 顾客根据分类查询可见菜品。
     */
    public List<MenuDishDTO> getByCategory(
            Long categoryId
    ) {

        if (categoryId == null) {

            throw new BusinessException(
                    "分类ID不能为空"
            );

        }

        return dishRepository
                .findAvailableDishesByCategory(
                        categoryId
                )
                .stream()
                .map(this::convertMenuDTO)
                .toList();

    }

    /**
     * 顾客聚合菜单使用。
     *
     * CategoryService当前仍需要Dish实体，
     * 所以这里暂时继续返回Dish。
     */
    public List<Dish> getMenuDishes(
            Long categoryId
    ) {

        if (categoryId == null) {

            return List.of();

        }

        return dishRepository
                .findAvailableDishesByCategory(
                        categoryId
                );

    }

    /**
     * 商家查看全部菜品。
     */
    public List<DishVO> getAllManagerDishes() {

        return dishRepository
                .findAllByOrderByIdAsc()
                .stream()
                .map(this::convertVO)
                .toList();

    }

    /**
     * 添加菜品。
     *
     * 新增菜品默认上架。
     */
    public DishVO addDish(
            DishDTO dto
    ) {

        validateDishDTO(dto);

        Category category =
                getCategory(
                        dto.getCategoryId()
                );

        Dish dish = new Dish();

        dish.setName(
                normalizeRequiredText(
                        dto.getName(),
                        "菜品名称不能为空"
                )
        );

        dish.setPrice(
                dto.getPrice()
        );

        dish.setDescription(
                normalizeOptionalText(
                        dto.getDescription()
                )
        );

        dish.setImageUrl(
                normalizeOptionalText(
                        dto.getImageUrl()
                )
        );

        /*
         * 新增菜品默认上架。
         *
         * 前端不能决定status。
         */
        dish.setStatus(
                STATUS_UP
        );

        dish.setCategory(
                category
        );

        Dish saved =
                dishRepository.save(dish);

        return convertVO(saved);

    }

    /**
     * 修改菜品。
     *
     * 修改基本资料时，
     * 不改变原来的上下架状态。
     */
    public DishVO updateDish(
            Long id,
            DishDTO dto
    ) {

        if (id == null) {

            throw new BusinessException(
                    "菜品ID不能为空"
            );

        }

        validateDishDTO(dto);

        Dish dish =
                dishRepository
                        .findById(id)
                        .orElseThrow(
                                () ->
                                        new BusinessException(
                                                "菜品不存在"
                                        )
                        );

        Category category =
                getCategory(
                        dto.getCategoryId()
                );

        dish.setName(
                normalizeRequiredText(
                        dto.getName(),
                        "菜品名称不能为空"
                )
        );

        dish.setPrice(
                dto.getPrice()
        );

        dish.setDescription(
                normalizeOptionalText(
                        dto.getDescription()
                )
        );

        dish.setImageUrl(
                normalizeOptionalText(
                        dto.getImageUrl()
                )
        );

        dish.setCategory(
                category
        );

        /*
         * 注意：
         * 这里故意不setStatus。
         *
         * 修改菜品资料不能影响上下架状态。
         */

        Dish saved =
                dishRepository.save(dish);

        return convertVO(saved);

    }

    /**
     * 下架菜品。
     */
    public DishVO downDish(
            Long id
    ) {

        Dish dish =
                getDishEntity(id);

        if (
                Integer.valueOf(
                        STATUS_DOWN
                ).equals(
                        dish.getStatus()
                )
        ) {

            throw new BusinessException(
                    "菜品已经下架"
            );

        }

        dish.setStatus(
                STATUS_DOWN
        );

        Dish saved =
                dishRepository.save(dish);

        return convertVO(saved);

    }

    /**
     * 上架菜品。
     */
    public DishVO upDish(
            Long id
    ) {

        Dish dish =
                getDishEntity(id);

        if (
                Integer.valueOf(
                        STATUS_UP
                ).equals(
                        dish.getStatus()
                )
        ) {

            throw new BusinessException(
                    "菜品已经上架"
            );

        }

        /*
         * 注意：
         *
         * 即使分类目前停用，
         * 菜品自身仍然允许设置为上架。
         *
         * 只是customerVisible=false，
         * 顾客菜单不会显示。
         *
         * 等分类重新启用后，
         * 菜品会自动重新可见。
         */
        dish.setStatus(
                STATUS_UP
        );

        Dish saved =
                dishRepository.save(dish);

        return convertVO(saved);

    }

    /**
     * 根据ID取得菜品。
     */
    private Dish getDishEntity(
            Long id
    ) {

        if (id == null) {

            throw new BusinessException(
                    "菜品ID不能为空"
            );

        }

        return dishRepository
                .findById(id)
                .orElseThrow(
                        () ->
                                new BusinessException(
                                        "菜品不存在"
                                )
                );

    }

    /**
     * 根据ID取得分类。
     *
     * 分类即使目前停用，
     * 商家仍然可以维护其中的菜品。
     */
    private Category getCategory(
            Long categoryId
    ) {

        if (categoryId == null) {

            throw new BusinessException(
                    "所属分类不能为空"
            );

        }

        return categoryRepository
                .findById(categoryId)
                .orElseThrow(
                        () ->
                                new BusinessException(
                                        "分类不存在"
                                )
                );

    }

    /**
     * 校验菜品参数。
     */
    private void validateDishDTO(
            DishDTO dto
    ) {

        if (dto == null) {

            throw new BusinessException(
                    "菜品参数不能为空"
            );

        }

        String name =
                dto.getName();

        if (
                name == null
                        ||
                        name.isBlank()
        ) {

            throw new BusinessException(
                    "菜品名称不能为空"
            );

        }

        if (
                name.trim().length()
                        > 100
        ) {

            throw new BusinessException(
                    "菜品名称不能超过100个字符"
            );

        }

        Double price =
                dto.getPrice();

        if (price == null) {

            throw new BusinessException(
                    "菜品价格不能为空"
            );

        }

        if (price <= 0) {

            throw new BusinessException(
                    "菜品价格必须大于0"
            );

        }

        if (dto.getCategoryId() == null) {

            throw new BusinessException(
                    "所属分类不能为空"
            );

        }

        String description =
                dto.getDescription();

        if (
                description != null
                        &&
                        description.trim().length()
                                > 500
        ) {

            throw new BusinessException(
                    "菜品描述不能超过500个字符"
            );

        }

        String imageUrl =
                dto.getImageUrl();

        if (
                imageUrl != null
                        &&
                        imageUrl.trim().length()
                                > 1000
        ) {

            throw new BusinessException(
                    "图片地址不能超过1000个字符"
            );

        }

    }

    /**
     * 必填字符串标准化。
     */
    private String normalizeRequiredText(
            String text,
            String errorMessage
    ) {

        if (
                text == null
                        ||
                        text.isBlank()
        ) {

            throw new BusinessException(
                    errorMessage
            );

        }

        return text.trim();

    }

    /**
     * 可选字符串标准化。
     *
     * 空字符串保存为null。
     */
    private String normalizeOptionalText(
            String text
    ) {

        if (
                text == null
                        ||
                        text.isBlank()
        ) {

            return null;

        }

        return text.trim();

    }

    /**
     * 顾客菜单DTO。
     */
    private MenuDishDTO convertMenuDTO(
            Dish dish
    ) {

        MenuDishDTO dto =
                new MenuDishDTO();

        dto.setId(
                dish.getId()
        );

        dto.setName(
                dish.getName()
        );

        dto.setPrice(
                dish.getPrice()
        );

        dto.setDescription(
                dish.getDescription()
        );

        dto.setImageUrl(
                dish.getImageUrl()
        );

        return dto;

    }

    /**
     * 商家菜品VO。
     */
    private DishVO convertVO(
            Dish dish
    ) {

        DishVO vo =
                new DishVO();

        vo.setId(
                dish.getId()
        );

        vo.setName(
                dish.getName()
        );

        vo.setPrice(
                dish.getPrice()
        );

        vo.setDescription(
                dish.getDescription()
        );

        vo.setImageUrl(
                dish.getImageUrl()
        );

        vo.setStatus(
                dish.getStatus()
        );

        vo.setStatusName(
                getDishStatusName(
                        dish.getStatus()
                )
        );

        Category category =
                dish.getCategory();

        if (category != null) {

            vo.setCategoryId(
                    category.getId()
            );

            vo.setCategoryName(
                    category.getName()
            );

            vo.setCategoryStatus(
                    category.getStatus()
            );

            vo.setCategoryStatusName(
                    getCategoryStatusName(
                            category.getStatus()
                    )
            );

        }

        boolean customerVisible =
                Integer.valueOf(
                        STATUS_UP
                ).equals(
                        dish.getStatus()
                )
                        &&
                        category != null
                        &&
                        Integer.valueOf(1)
                                .equals(
                                        category.getStatus()
                                );

        vo.setCustomerVisible(
                customerVisible
        );

        return vo;

    }

    /**
     * 菜品状态名称。
     */
    private String getDishStatusName(
            Integer status
    ) {

        if (
                Integer.valueOf(
                        STATUS_UP
                ).equals(status)
        ) {

            return "上架";

        }

        if (
                Integer.valueOf(
                        STATUS_DOWN
                ).equals(status)
        ) {

            return "下架";

        }

        return "未知状态";

    }

    /**
     * 分类状态名称。
     */
    private String getCategoryStatusName(
            Integer status
    ) {

        if (
                Integer.valueOf(1)
                        .equals(status)
        ) {

            return "启用";

        }

        if (
                Integer.valueOf(0)
                        .equals(status)
        ) {

            return "停用";

        }

        return "未知状态";

    }

}