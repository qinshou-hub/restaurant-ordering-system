package com.restaurant.backend.service;

import com.restaurant.backend.common.DishType;
import com.restaurant.backend.dto.ManagerPackageConfigVO;
import com.restaurant.backend.dto.PackageConfigDTO;
import com.restaurant.backend.dto.PackageGroupDTO;
import com.restaurant.backend.dto.PackageGroupVO;
import com.restaurant.backend.dto.PackageOptionDTO;
import com.restaurant.backend.dto.PackageOptionVO;
import com.restaurant.backend.dto.PackageSelectionVO;
import com.restaurant.backend.entity.Dish;
import com.restaurant.backend.entity.DishPackageGroup;
import com.restaurant.backend.entity.DishPackageOption;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.DishPackageGroupRepository;
import com.restaurant.backend.repository.DishPackageOptionRepository;
import com.restaurant.backend.repository.DishRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class DishPackageService {

    private static final int STATUS_DISABLED = 0;
    private static final int STATUS_ENABLED = 1;
    private static final int MAX_GROUPS = 10;
    private static final int MAX_OPTIONS_PER_GROUP = 30;
    private static final int MAX_REQUIRED_QUANTITY = 10;
    private static final String UNAVAILABLE_MESSAGE =
            "套餐不存在或暂不可选";

    private final DishRepository dishRepository;
    private final DishPackageGroupRepository groupRepository;
    private final DishPackageOptionRepository optionRepository;

    public DishPackageService(
            DishRepository dishRepository,
            DishPackageGroupRepository groupRepository,
            DishPackageOptionRepository optionRepository
    ) {
        this.dishRepository = dishRepository;
        this.groupRepository = groupRepository;
        this.optionRepository = optionRepository;
    }

    @Transactional(readOnly = true)
    public PackageSelectionVO getPackageSelection(Long dishId) {
        try {
            return buildPackageSelection(dishId);
        } catch (BusinessException exception) {
            throw unavailable();
        }
    }

    private PackageSelectionVO buildPackageSelection(Long dishId) {
        Dish packageDish = getAvailablePackage(dishId);
        List<DishPackageGroup> groups = getEnabledGroups(dishId);
        Map<Long, List<DishPackageOption>> optionsByGroup =
                getAvailableOptionsByGroup(groups);

        List<PackageGroupVO> groupVOs = new ArrayList<>();
        BigDecimal minimumPrice = money(packageDish.getPrice());

        for (DishPackageGroup group : groups) {
            List<DishPackageOption> options = requireOptions(
                    optionsByGroup,
                    group.getId()
            );
            PackageGroupVO groupVO = new PackageGroupVO();
            groupVO.setId(group.getId());
            groupVO.setName(group.getName());
            groupVO.setSortOrder(group.getSortOrder());
            groupVO.setRequiredQuantity(
                    normalizeRequiredQuantity(group.getRequiredQuantity())
            );

            List<PackageOptionVO> optionVOs = new ArrayList<>();
            for (int index = 0; index < options.size(); index++) {
                DishPackageOption option = options.get(index);
                Dish optionDish = option.getOptionDish();
                PackageOptionVO optionVO = new PackageOptionVO();
                optionVO.setId(option.getId());
                optionVO.setDishId(optionDish.getId());
                optionVO.setDishName(optionDish.getName());
                optionVO.setImageUrl(optionDish.getImageUrl());
                optionVO.setAdditionalPrice(option.getAdditionalPrice());
                optionVO.setSortOrder(option.getSortOrder());
                optionVO.setDefaultSelected(index == 0);
                optionVOs.add(optionVO);
            }

            minimumPrice = minimumPrice.add(
                    options.get(0).getAdditionalPrice().multiply(
                            BigDecimal.valueOf(
                                    normalizeRequiredQuantity(group.getRequiredQuantity())
                            )
                    )
            );
            groupVO.setOptions(optionVOs);
            groupVOs.add(groupVO);
        }

        PackageSelectionVO result = new PackageSelectionVO();
        result.setDishId(packageDish.getId());
        result.setName(packageDish.getName());
        result.setBasePrice(money(packageDish.getPrice()));
        result.setMinimumPrice(minimumPrice);
        result.setImageUrl(packageDish.getImageUrl());
        result.setGroups(groupVOs);
        return result;
    }

    @Transactional(readOnly = true)
    public ManagerPackageConfigVO getManagerConfig(Long dishId) {
        Dish packageDish = getPackageForManager(dishId);
        List<DishPackageGroup> groups = groupRepository
                .findByPackageDish_IdOrderBySortOrderAscIdAsc(dishId);
        Map<Long, List<DishPackageOption>> optionsByGroup =
                getManagerOptionsByGroup(groups);

        ManagerPackageConfigVO result = new ManagerPackageConfigVO();
        result.setDishId(packageDish.getId());
        result.setDishName(packageDish.getName());
        result.setDishType(DishType.PACKAGE.name());
        result.setGroups(
                groups.stream()
                        .map(group -> toManagerGroup(
                                group,
                                optionsByGroup.getOrDefault(
                                        group.getId(),
                                        List.of()
                                )
                        ))
                        .toList()
        );
        return result;
    }

    @Transactional
    public ManagerPackageConfigVO saveManagerConfig(
            Long dishId,
            PackageConfigDTO config
    ) {
        Dish packageDish = getPackageForManager(dishId);
        List<PackageGroupDTO> requestedGroups = validateConfig(config);

        List<DishPackageGroup> existingGroups = groupRepository
                .findByPackageDish_IdOrderBySortOrderAscIdAsc(dishId);
        Map<Long, DishPackageGroup> existingGroupById = new HashMap<>();
        for (DishPackageGroup group : existingGroups) {
            existingGroupById.put(group.getId(), group);
        }

        List<Long> existingGroupIds = existingGroups.stream()
                .map(DishPackageGroup::getId)
                .toList();
        List<DishPackageOption> existingOptions = existingGroupIds.isEmpty()
                ? List.of()
                : optionRepository.findManagerByGroupIds(existingGroupIds);
        Map<Long, DishPackageOption> existingOptionById = new HashMap<>();
        for (DishPackageOption option : existingOptions) {
            existingOptionById.put(option.getId(), option);
        }

        Set<Long> keptGroupIds = new HashSet<>();
        Set<Long> keptOptionIds = new HashSet<>();

        for (int groupIndex = 0; groupIndex < requestedGroups.size(); groupIndex++) {
            PackageGroupDTO groupDTO = requestedGroups.get(groupIndex);
            DishPackageGroup group = resolveGroup(
                    groupDTO,
                    existingGroupById,
                    packageDish
            );
            group.setName(normalizeGroupName(groupDTO.getName()));
            group.setSortOrder(resolveSortOrder(groupDTO.getSortOrder(), groupIndex));
            group.setRequiredQuantity(
                    normalizeRequiredQuantity(groupDTO.getRequiredQuantity())
            );
            group.setStatus(normalizeStatus(groupDTO.getStatus()));
            group = groupRepository.save(group);
            keptGroupIds.add(group.getId());

            List<PackageOptionDTO> requestedOptions = groupDTO.getOptions();
            for (int optionIndex = 0; optionIndex < requestedOptions.size(); optionIndex++) {
                PackageOptionDTO optionDTO = requestedOptions.get(optionIndex);
                Dish optionDish = getNormalOptionDish(
                        optionDTO.getDishId(),
                        dishId
                );
                DishPackageOption option = resolveOption(
                        optionDTO,
                        existingOptionById,
                        group,
                        optionDish
                );
                option.setGroup(group);
                option.setOptionDish(optionDish);
                option.setAdditionalPrice(optionDTO.getAdditionalPrice());
                option.setSortOrder(resolveSortOrder(
                        optionDTO.getSortOrder(),
                        optionIndex
                ));
                option.setStatus(normalizeStatus(optionDTO.getStatus()));
                option = optionRepository.save(option);
                keptOptionIds.add(option.getId());
            }
        }

        for (DishPackageOption option : existingOptions) {
            if (!keptOptionIds.contains(option.getId())) {
                option.setStatus(STATUS_DISABLED);
                optionRepository.save(option);
            }
        }
        for (DishPackageGroup group : existingGroups) {
            if (!keptGroupIds.contains(group.getId())) {
                group.setStatus(STATUS_DISABLED);
                groupRepository.save(group);
            }
        }

        optionRepository.flush();
        groupRepository.flush();
        return getManagerConfig(dishId);
    }

    @Transactional(readOnly = true)
    public void validatePackageReadyForSale(Long dishId) {
        List<DishPackageGroup> groups = getEnabledGroups(dishId);
        Map<Long, List<DishPackageOption>> optionsByGroup =
                getAvailableOptionsByGroup(groups);
        for (DishPackageGroup group : groups) {
            List<DishPackageOption> options = requireOptions(
                    optionsByGroup,
                    group.getId()
            );
            boolean hasZeroPrice = options.stream().anyMatch(
                    option -> BigDecimal.ZERO.compareTo(
                            option.getAdditionalPrice()
                    ) == 0
            );
            if (!hasZeroPrice) {
                throw new BusinessException(
                        "套餐每个启用分组至少需要一个+0元的可用选项"
                );
            }
        }
    }

    public boolean hasPackageConfig(Long dishId) {
        return groupRepository.existsByPackageDish_Id(dishId);
    }

    private List<PackageGroupDTO> validateConfig(PackageConfigDTO config) {
        if (config == null || config.getGroups() == null) {
            throw new BusinessException("套餐配置不能为空");
        }
        List<PackageGroupDTO> groups = config.getGroups();
        if (groups.isEmpty() || groups.size() > MAX_GROUPS) {
            throw new BusinessException("套餐必须包含1至10个分组");
        }

        Set<Long> groupIds = new HashSet<>();
        for (PackageGroupDTO group : groups) {
            if (group == null) {
                throw new BusinessException("套餐分组不能为空");
            }
            normalizeGroupName(group.getName());
            normalizeRequiredQuantity(group.getRequiredQuantity());
            if (group.getId() != null && !groupIds.add(group.getId())) {
                throw new BusinessException("套餐分组ID不能重复");
            }
            List<PackageOptionDTO> options = group.getOptions();
            if (options == null || options.isEmpty()
                    || options.size() > MAX_OPTIONS_PER_GROUP) {
                throw new BusinessException("每个套餐分组必须包含1至30个选项");
            }

            Set<Long> dishIds = new HashSet<>();
            Set<Long> optionIds = new HashSet<>();
            boolean enabledGroup = normalizeStatus(group.getStatus()) == STATUS_ENABLED;
            boolean hasEnabledOption = false;
            boolean hasZeroPrice = false;
            for (PackageOptionDTO option : options) {
                if (option == null || option.getDishId() == null) {
                    throw new BusinessException("套餐选项菜品不能为空");
                }
                if (!dishIds.add(option.getDishId())) {
                    throw new BusinessException("同一分组不能重复添加同一菜品");
                }
                if (option.getId() != null && !optionIds.add(option.getId())) {
                    throw new BusinessException("套餐选项ID不能重复");
                }
                BigDecimal additionalPrice = option.getAdditionalPrice();
                if (additionalPrice == null
                        || additionalPrice.scale() > 2
                        || additionalPrice.compareTo(BigDecimal.ZERO) < 0
                        || additionalPrice.compareTo(new BigDecimal("99999999.99")) > 0) {
                    throw new BusinessException("套餐选项加价必须是有效的非负两位小数");
                }
                if (normalizeStatus(option.getStatus()) == STATUS_ENABLED) {
                    hasEnabledOption = true;
                    if (additionalPrice.compareTo(BigDecimal.ZERO) == 0) {
                        hasZeroPrice = true;
                    }
                }
            }
            if (enabledGroup && (!hasEnabledOption || !hasZeroPrice)) {
                throw new BusinessException(
                        "每个启用分组至少需要一个启用的+0元选项"
                );
            }
        }
        return groups;
    }

    private DishPackageGroup resolveGroup(
            PackageGroupDTO dto,
            Map<Long, DishPackageGroup> existingById,
            Dish packageDish
    ) {
        if (dto.getId() == null) {
            DishPackageGroup group = new DishPackageGroup();
            group.setPackageDish(packageDish);
            return group;
        }
        DishPackageGroup group = existingById.get(dto.getId());
        if (group == null) {
            throw new BusinessException("套餐分组不属于当前套餐");
        }
        return group;
    }

    private DishPackageOption resolveOption(
            PackageOptionDTO dto,
            Map<Long, DishPackageOption> existingById,
            DishPackageGroup group,
            Dish optionDish
    ) {
        if (dto.getId() == null) {
            for (DishPackageOption existing : existingById.values()) {
                if (existing.getGroup().getId().equals(group.getId())
                        && existing.getOptionDish().getId().equals(optionDish.getId())) {
                    return existing;
                }
            }
            DishPackageOption option = new DishPackageOption();
            option.setGroup(group);
            return option;
        }
        DishPackageOption option = existingById.get(dto.getId());
        if (option == null
                || !option.getGroup().getId().equals(group.getId())) {
            throw new BusinessException("套餐选项不属于当前分组");
        }
        if (!option.getOptionDish().getId().equals(optionDish.getId())) {
            throw new BusinessException(
                    "已有套餐选项不能直接更换菜品，请停用后新增选项"
            );
        }
        return option;
    }

    private Dish getNormalOptionDish(Long optionDishId, Long packageDishId) {
        if (optionDishId.equals(packageDishId)) {
            throw new BusinessException("套餐不能选择自身作为选项");
        }
        Dish dish = dishRepository.findById(optionDishId)
                .orElseThrow(() -> new BusinessException("套餐选项菜品不存在"));
        DishType type = dish.getDishType() == null
                ? DishType.NORMAL
                : dish.getDishType();
        if (type != DishType.NORMAL) {
            throw new BusinessException("套餐选项只能引用普通菜品");
        }
        return dish;
    }

    private Dish getPackageForManager(Long dishId) {
        if (dishId == null || dishId <= 0) {
            throw new BusinessException("套餐ID无效");
        }
        return dishRepository.findManagerDetailById(dishId)
                .filter(dish -> dish.getDishType() == DishType.PACKAGE)
                .orElseThrow(() -> new BusinessException("套餐不存在"));
    }

    private Dish getAvailablePackage(Long dishId) {
        if (dishId == null || dishId <= 0) {
            throw unavailable();
        }
        return dishRepository.findAvailableDetailById(dishId)
                .filter(dish -> dish.getDishType() == DishType.PACKAGE)
                .orElseThrow(this::unavailable);
    }

    private List<DishPackageGroup> getEnabledGroups(Long dishId) {
        List<DishPackageGroup> groups = groupRepository
                .findByPackageDish_IdAndStatusOrderBySortOrderAscIdAsc(
                        dishId,
                        STATUS_ENABLED
                );
        if (groups.isEmpty()) {
            throw new BusinessException("套餐至少需要一个启用分组");
        }
        return groups;
    }

    private Map<Long, List<DishPackageOption>> getAvailableOptionsByGroup(
            List<DishPackageGroup> groups
    ) {
        List<Long> groupIds = groups.stream()
                .map(DishPackageGroup::getId)
                .toList();
        return groupOptions(
                optionRepository.findAvailableByGroupIds(groupIds)
        );
    }

    private Map<Long, List<DishPackageOption>> getManagerOptionsByGroup(
            List<DishPackageGroup> groups
    ) {
        if (groups.isEmpty()) {
            return Map.of();
        }
        List<Long> groupIds = groups.stream()
                .map(DishPackageGroup::getId)
                .toList();
        return groupOptions(
                optionRepository.findManagerByGroupIds(groupIds)
        );
    }

    private Map<Long, List<DishPackageOption>> groupOptions(
            List<DishPackageOption> options
    ) {
        Map<Long, List<DishPackageOption>> result = new LinkedHashMap<>();
        for (DishPackageOption option : options) {
            result.computeIfAbsent(
                    option.getGroup().getId(),
                    ignored -> new ArrayList<>()
            ).add(option);
        }
        return result;
    }

    private List<DishPackageOption> requireOptions(
            Map<Long, List<DishPackageOption>> optionsByGroup,
            Long groupId
    ) {
        List<DishPackageOption> options = optionsByGroup.get(groupId);
        if (options == null || options.isEmpty()) {
            throw new BusinessException("套餐存在没有可用选项的启用分组");
        }
        return options;
    }

    private PackageGroupDTO toManagerGroup(
            DishPackageGroup group,
            List<DishPackageOption> options
    ) {
        PackageGroupDTO result = new PackageGroupDTO();
        result.setId(group.getId());
        result.setName(group.getName());
        result.setSortOrder(group.getSortOrder());
        result.setRequiredQuantity(
                normalizeRequiredQuantity(group.getRequiredQuantity())
        );
        result.setStatus(group.getStatus());
        result.setOptions(options.stream().map(this::toManagerOption).toList());
        return result;
    }

    private PackageOptionDTO toManagerOption(DishPackageOption option) {
        PackageOptionDTO result = new PackageOptionDTO();
        result.setId(option.getId());
        result.setDishId(option.getOptionDish().getId());
        result.setDishName(option.getOptionDish().getName());
        result.setImageUrl(option.getOptionDish().getImageUrl());
        result.setAdditionalPrice(option.getAdditionalPrice());
        result.setSortOrder(option.getSortOrder());
        result.setStatus(option.getStatus());
        return result;
    }

    private String normalizeGroupName(String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessException("套餐分组名称不能为空");
        }
        String normalized = value.trim();
        if (normalized.length() > 100) {
            throw new BusinessException("套餐分组名称不能超过100个字符");
        }
        return normalized;
    }

    private int normalizeStatus(Integer value) {
        if (value == null) {
            return STATUS_ENABLED;
        }
        if (value != STATUS_DISABLED && value != STATUS_ENABLED) {
            throw new BusinessException("套餐配置状态只能是0或1");
        }
        return value;
    }

    private int resolveSortOrder(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    private int normalizeRequiredQuantity(Integer value) {
        int normalized = value == null ? 1 : value;
        if (normalized < 1 || normalized > MAX_REQUIRED_QUANTITY) {
            throw new BusinessException("套餐分组所需份数必须是1至10的整数");
        }
        return normalized;
    }

    private BigDecimal money(Double value) {
        return value == null ? BigDecimal.ZERO : BigDecimal.valueOf(value);
    }

    private BusinessException unavailable() {
        return new BusinessException(UNAVAILABLE_MESSAGE);
    }
}
