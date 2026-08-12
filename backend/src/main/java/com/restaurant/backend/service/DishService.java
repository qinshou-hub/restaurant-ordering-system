package com.restaurant.backend.service;

import com.restaurant.backend.common.DishType;
import com.restaurant.backend.dto.DishDTO;
import com.restaurant.backend.dto.DishDetailVO;
import com.restaurant.backend.dto.DishImageVO;
import com.restaurant.backend.dto.DishVO;
import com.restaurant.backend.dto.ManagerDishDetailVO;
import com.restaurant.backend.dto.MenuDishDTO;
import com.restaurant.backend.entity.Category;
import com.restaurant.backend.entity.Dish;
import com.restaurant.backend.entity.DishImage;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.CategoryRepository;
import com.restaurant.backend.repository.DishImageRepository;
import com.restaurant.backend.repository.DishRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class DishService {

    private static final int STATUS_DOWN = 0;

    private static final int STATUS_UP = 1;

    private final DishRepository dishRepository;

    private final CategoryRepository categoryRepository;

    private final DishImageRepository dishImageRepository;

    private final DishPackageService dishPackageService;

    public DishService(
            DishRepository dishRepository,
            CategoryRepository categoryRepository,
            DishImageRepository dishImageRepository,
            DishPackageService dishPackageService
    ) {

        this.dishRepository =
                dishRepository;

        this.categoryRepository =
                categoryRepository;

        this.dishImageRepository =
                dishImageRepository;

        this.dishPackageService =
                dishPackageService;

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
     * 顾客查看可见菜品详情。
     *
     * 菜品不存在、已下架或所属分类停用时，
     * 对公开接口统一返回同一条提示。
     */
    public DishDetailVO getDishDetail(
            Long id
    ) {

        validateDishId(id);

        Dish dish =
                dishRepository
                        .findAvailableDetailById(id)
                        .orElseThrow(
                                () ->
                                        new BusinessException(
                                                "菜品不存在或已下架"
                                        )
                        );

        List<DishImageVO> images =
                getDishImageVOs(id);

        return convertDetailVO(
                dish,
                images
        );

    }

    /**
     * 商家查看指定菜品完整资料。
     *
     * 商家可以读取下架菜品及停用分类中的菜品。
     */
    public ManagerDishDetailVO getManagerDishDetail(
            Long id
    ) {

        validateDishId(id);

        Dish dish =
                dishRepository
                        .findManagerDetailById(id)
                        .orElseThrow(
                                () ->
                                        new BusinessException(
                                                "菜品不存在"
                                        )
                        );

        List<DishImageVO> images =
                getDishImageVOs(id);

        return convertManagerDetailVO(
                dish,
                images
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

        dish.setDetailDescription(
                normalizeOptionalText(
                        dto.getDetailDescription()
                )
        );

        dish.setImageUrl(
                normalizeOptionalText(
                        dto.getImageUrl()
                )
        );

        DishType dishType =
                parseDishType(dto.getDishType());

        dish.setDishType(dishType);

        /*
         * 新增菜品默认上架。
         *
         * 前端不能决定status。
         */
        dish.setStatus(
                dishType == DishType.PACKAGE
                        ? STATUS_DOWN
                        : STATUS_UP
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

        DishType currentType =
                normalizeDishType(
                        dish.getDishType()
                );

        DishType requestedType =
                dto.getDishType() == null
                        ? currentType
                        : parseDishType(
                                dto.getDishType()
                        );

        if (
                currentType == DishType.PACKAGE
                        &&
                        requestedType == DishType.NORMAL
                        &&
                        dishPackageService
                                .hasPackageConfig(id)
        ) {

            throw new BusinessException(
                    "已有套餐配置的菜品不能直接改为普通菜品"
            );

        }

        if (
                currentType == DishType.NORMAL
                        &&
                        requestedType == DishType.PACKAGE
                        &&
                        Integer.valueOf(STATUS_UP)
                                .equals(dish.getStatus())
        ) {

            dish.setStatus(STATUS_DOWN);

        }

        dish.setDishType(requestedType);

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

        /*
         * 兼容尚未发送detailDescription的旧客户端：
         * null表示本次不修改，空字符串表示清空。
         */
        if (dto.getDetailDescription() != null) {

            dish.setDetailDescription(
                    normalizeOptionalText(
                            dto.getDetailDescription()
                    )
            );

        }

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
                normalizeDishType(
                        dish.getDishType()
                ) == DishType.PACKAGE
        ) {

            dishPackageService
                    .validatePackageReadyForSale(id);

        }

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
     * 校验菜品ID。
     */
    private void validateDishId(
            Long id
    ) {

        if (id == null) {

            throw new BusinessException(
                    "菜品ID不能为空"
            );

        }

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

        if (dto.getDishType() != null) {

            parseDishType(dto.getDishType());

        }

        String detailDescription =
                dto.getDetailDescription();

        if (
                detailDescription != null
                        &&
                        detailDescription.trim().length()
                                > 10000
        ) {

            throw new BusinessException(
                    "菜品详细描述不能超过10000个字符"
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

        DishType dishType = dish.getDishType() == null
                ? DishType.NORMAL
                : dish.getDishType();

        dto.setDishType(dishType.name());
        dto.setPackageDish(dishType == DishType.PACKAGE);

        return dto;

    }

    private DishType parseDishType(
            String value
    ) {

        if (value == null || value.isBlank()) {

            return DishType.NORMAL;

        }

        try {

            return DishType.valueOf(
                    value.trim().toUpperCase()
            );

        } catch (IllegalArgumentException exception) {

            throw new BusinessException(
                    "菜品类型只能是NORMAL或PACKAGE"
            );

        }

    }

    private DishType normalizeDishType(
            DishType value
    ) {

        return value == null
                ? DishType.NORMAL
                : value;

    }

    /**
     * 查询并转换菜品图片。
     */
    private List<DishImageVO> getDishImageVOs(
            Long dishId
    ) {

        List<DishImage> images =
                dishImageRepository
                        .findByDish_IdOrderBySortOrderAscIdAsc(
                                dishId
                        );

        List<DishImageVO> result =
                new ArrayList<>();

        for (int index = 0;
             index < images.size();
             index++) {

            result.add(
                    convertImageVO(
                            images.get(index),
                            index == 0
                    )
            );

        }

        return result;

    }

    /**
     * 菜品图片Entity转VO。
     */
    private DishImageVO convertImageVO(
            DishImage image,
            boolean cover
    ) {

        DishImageVO vo =
                new DishImageVO();

        vo.setId(
                image.getId()
        );

        vo.setImageUrl(
                image.getImageUrl()
        );

        vo.setSortOrder(
                image.getSortOrder()
        );

        vo.setCover(cover);

        return vo;

    }

    /**
     * 顾客菜品详情VO。
     */
    private DishDetailVO convertDetailVO(
            Dish dish,
            List<DishImageVO> images
    ) {

        DishDetailVO vo =
                new DishDetailVO();

        DishType dishType =
                normalizeDishType(dish.getDishType());

        vo.setDishType(dishType.name());
        vo.setPackageDish(
                dishType == DishType.PACKAGE
        );

        vo.setId(dish.getId());
        vo.setName(dish.getName());
        vo.setPrice(dish.getPrice());
        vo.setDescription(dish.getDescription());
        vo.setDetailDescription(
                dish.getDetailDescription()
        );

        Category category =
                dish.getCategory();

        if (category != null) {

            vo.setCategoryId(category.getId());
            vo.setCategoryName(category.getName());

        }

        vo.setImages(images);
        vo.setImageUrl(
                getCompatibleCoverUrl(
                        dish,
                        images
                )
        );

        return vo;

    }

    /**
     * 商家菜品详情VO。
     */
    private ManagerDishDetailVO convertManagerDetailVO(
            Dish dish,
            List<DishImageVO> images
    ) {

        ManagerDishDetailVO vo =
                new ManagerDishDetailVO();

        DishType dishType =
                normalizeDishType(
                        dish.getDishType()
                );

        vo.setDishType(dishType.name());
        vo.setPackageDish(
                dishType == DishType.PACKAGE
        );

        vo.setId(dish.getId());
        vo.setName(dish.getName());
        vo.setPrice(dish.getPrice());
        vo.setDescription(dish.getDescription());
        vo.setDetailDescription(
                dish.getDetailDescription()
        );
        vo.setStatus(dish.getStatus());
        vo.setStatusName(
                getDishStatusName(
                        dish.getStatus()
                )
        );

        Category category =
                dish.getCategory();

        if (category != null) {

            vo.setCategoryId(category.getId());
            vo.setCategoryName(category.getName());
            vo.setCategoryStatus(
                    category.getStatus()
            );
            vo.setCategoryStatusName(
                    getCategoryStatusName(
                            category.getStatus()
                    )
            );

        }

        vo.setCustomerVisible(
                Integer.valueOf(STATUS_UP)
                        .equals(dish.getStatus())
                        &&
                        category != null
                        &&
                        Integer.valueOf(1)
                                .equals(category.getStatus())
        );

        vo.setImages(images);
        vo.setImageUrl(
                getCompatibleCoverUrl(
                        dish,
                        images
                )
        );

        return vo;

    }

    /**
     * 取得兼容封面地址。
     *
     * 图片表有数据时使用第一张；
     * 图片表为空时回退到旧dish.imageUrl。
     */
    private String getCompatibleCoverUrl(
            Dish dish,
            List<DishImageVO> images
    ) {

        if (!images.isEmpty()) {

            return images.get(0)
                    .getImageUrl();

        }

        return dish.getImageUrl();

    }

    /**
     * 商家菜品VO。
     */
    private DishVO convertVO(
            Dish dish
    ) {

        DishVO vo =
                new DishVO();

        DishType dishType =
                normalizeDishType(
                        dish.getDishType()
                );

        vo.setDishType(
                dishType.name()
        );

        vo.setPackageDish(
                dishType == DishType.PACKAGE
        );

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
