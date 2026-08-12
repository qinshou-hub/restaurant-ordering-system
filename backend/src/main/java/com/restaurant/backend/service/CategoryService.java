package com.restaurant.backend.service;

import com.restaurant.backend.common.DishType;
import com.restaurant.backend.dto.CategoryDTO;
import com.restaurant.backend.dto.CategoryVO;
import com.restaurant.backend.dto.CategorySortDTO;
import com.restaurant.backend.dto.MenuCategoryDTO;
import com.restaurant.backend.dto.MenuDishDTO;
import com.restaurant.backend.entity.Category;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.CategoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class CategoryService {

    private static final int STATUS_DISABLED = 0;

    private static final int STATUS_ENABLED = 1;

    private final CategoryRepository categoryRepository;

    private final DishService dishService;

    public CategoryService(
            CategoryRepository categoryRepository,
            DishService dishService
    ) {

        this.categoryRepository =
                categoryRepository;

        this.dishService =
                dishService;

    }

    /**
     * 商家查看全部分类。
     */
    public List<CategoryVO> getAllCategories() {

        return categoryRepository
                .findAllByOrderBySortOrderAscIdAsc()
                .stream()
                .map(this::convertVO)
                .toList();

    }

    /**
     * 新增分类。
     */
    public CategoryVO addCategory(
            CategoryDTO dto
    ) {

        String normalizedName =
                validateAndNormalizeName(dto);

        if (
                categoryRepository
                        .existsByNameIgnoreCase(
                                normalizedName
                        )
        ) {

            throw new BusinessException(
                    "分类名称已经存在"
            );

        }

        Category category =
                new Category();

        category.setName(
                normalizedName
        );

        /*
         * 新增分类默认启用。
         */
        category.setStatus(
                STATUS_ENABLED
        );

        category.setSortOrder(
                categoryRepository.findMaxSortOrder() + 1
        );

        Category saved =
                categoryRepository.save(
                        category
                );

        return convertVO(saved);

    }

    /**
     * 修改分类名称。
     *
     * 修改名称时不改变原来的启用状态。
     */
    public CategoryVO updateCategory(
            Long id,
            CategoryDTO dto
    ) {

        if (id == null) {

            throw new BusinessException(
                    "分类ID不能为空"
            );

        }

        String normalizedName =
                validateAndNormalizeName(dto);

        Category category =
                categoryRepository
                        .findById(id)
                        .orElseThrow(
                                () ->
                                        new BusinessException(
                                                "分类不存在"
                                        )
                        );

        boolean duplicated =
                categoryRepository
                        .existsByNameIgnoreCaseAndIdNot(
                                normalizedName,
                                id
                        );

        if (duplicated) {

            throw new BusinessException(
                    "分类名称已经存在"
            );

        }

        category.setName(
                normalizedName
        );

        Category saved =
                categoryRepository.save(
                        category
                );

        return convertVO(saved);

    }

    /**
     * 停用分类。
     */
    public CategoryVO downCategory(
            Long id
    ) {

        Category category =
                getCategoryEntity(id);

        if (
                Integer.valueOf(
                        STATUS_DISABLED
                ).equals(
                        category.getStatus()
                )
        ) {

            throw new BusinessException(
                    "分类已经停用"
            );

        }

        category.setStatus(
                STATUS_DISABLED
        );

        Category saved =
                categoryRepository.save(
                        category
                );

        return convertVO(saved);

    }

    /**
     * 启用分类。
     */
    public CategoryVO upCategory(
            Long id
    ) {

        Category category =
                getCategoryEntity(id);

        if (
                Integer.valueOf(
                        STATUS_ENABLED
                ).equals(
                        category.getStatus()
                )
        ) {

            throw new BusinessException(
                    "分类已经启用"
            );

        }

        category.setStatus(
                STATUS_ENABLED
        );

        Category saved =
                categoryRepository.save(
                        category
                );

        return convertVO(saved);

    }

    /**
     * 保存全部分类的展示顺序。
     *
     * 请求必须包含当前全部分类且不能重复，避免并发新增或残缺请求
     * 意外覆盖部分分类的位置。
     */
    @Transactional
    public List<CategoryVO> sortCategories(
            CategorySortDTO dto
    ) {

        if (dto == null || dto.getCategoryIds() == null) {
            throw new BusinessException("分类排序参数不能为空");
        }

        List<Long> categoryIds = dto.getCategoryIds();
        List<Category> categories = categoryRepository.findAll();

        if (categoryIds.size() != categories.size()) {
            throw new BusinessException("分类数据已变化，请刷新后重试");
        }

        java.util.Map<Long, Category> categoryMap = categories.stream()
                .collect(java.util.stream.Collectors.toMap(
                        Category::getId,
                        category -> category
                ));

        java.util.Set<Long> uniqueIds = new java.util.HashSet<>(categoryIds);
        if (uniqueIds.size() != categoryIds.size()
                || !uniqueIds.equals(categoryMap.keySet())) {
            throw new BusinessException("分类排序数据无效，请刷新后重试");
        }

        for (int index = 0; index < categoryIds.size(); index++) {
            categoryMap.get(categoryIds.get(index)).setSortOrder(index);
        }

        categoryRepository.saveAll(categories);

        return getAllCategories();
    }

    /**
     * 顾客菜单。
     *
     * 只返回启用分类。
     */
    public List<MenuCategoryDTO> getMenu() {

        List<Category> categories =
                categoryRepository
                        .findByStatusOrderBySortOrderAscIdAsc(
                                STATUS_ENABLED
                        );

        List<MenuCategoryDTO> result =
                new ArrayList<>();

        for (Category category : categories) {

            MenuCategoryDTO dto =
                    new MenuCategoryDTO();

            dto.setId(
                    category.getId()
            );

            dto.setName(
                    category.getName()
            );

            List<MenuDishDTO> dishes =
                    dishService
                            .getMenuDishes(
                                    category.getId()
                            )
                            .stream()
                            .map(dish -> {

                                MenuDishDTO item =
                                        new MenuDishDTO();

                                item.setId(
                                        dish.getId()
                                );

                                item.setName(
                                        dish.getName()
                                );

                                item.setPrice(
                                        dish.getPrice()
                                );

                                item.setDescription(
                                        dish.getDescription()
                                );

                                item.setImageUrl(
                                        dish.getImageUrl()
                                );

                                DishType dishType =
                                        dish.getDishType() == null
                                                ? DishType.NORMAL
                                                : dish.getDishType();

                                item.setDishType(
                                        dishType.name()
                                );

                                item.setPackageDish(
                                        dishType == DishType.PACKAGE
                                );

                                return item;

                            })
                            .toList();

            dto.setDishes(dishes);

            result.add(dto);

        }

        return result;

    }

    /**
     * 根据ID取得分类实体。
     */
    private Category getCategoryEntity(
            Long id
    ) {

        if (id == null) {

            throw new BusinessException(
                    "分类ID不能为空"
            );

        }

        return categoryRepository
                .findById(id)
                .orElseThrow(
                        () ->
                                new BusinessException(
                                        "分类不存在"
                                )
                );

    }

    /**
     * 校验并格式化分类名称。
     */
    private String validateAndNormalizeName(
            CategoryDTO dto
    ) {

        if (dto == null) {

            throw new BusinessException(
                    "分类参数不能为空"
            );

        }

        String name = dto.getName();

        if (
                name == null
                        ||
                        name.isBlank()
        ) {

            throw new BusinessException(
                    "分类名称不能为空"
            );

        }

        String normalizedName =
                name.trim();

        if (
                normalizedName.length()
                        > 50
        ) {

            throw new BusinessException(
                    "分类名称不能超过50个字符"
            );

        }

        return normalizedName;

    }

    /**
     * Entity转VO。
     */
    private CategoryVO convertVO(
            Category category
    ) {

        CategoryVO vo =
                new CategoryVO();

        vo.setId(
                category.getId()
        );

        vo.setName(
                category.getName()
        );

        vo.setStatus(
                category.getStatus()
        );

        vo.setSortOrder(category.getSortOrder());

        if (
                Integer.valueOf(
                        STATUS_ENABLED
                ).equals(
                        category.getStatus()
                )
        ) {

            vo.setStatusName(
                    "启用"
            );

        } else {

            vo.setStatusName(
                    "停用"
            );

        }

        return vo;

    }

}
