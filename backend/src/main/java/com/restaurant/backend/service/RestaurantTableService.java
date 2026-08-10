package com.restaurant.backend.service;

import com.restaurant.backend.dto.RestaurantTableDTO;
import com.restaurant.backend.dto.RestaurantTableVO;
import com.restaurant.backend.entity.RestaurantTable;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.RestaurantTableRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class RestaurantTableService {

    private static final int STATUS_DISABLED = 0;

    private static final int STATUS_ENABLED = 1;

    private final RestaurantTableRepository repository;

    public RestaurantTableService(
            RestaurantTableRepository repository
    ) {

        this.repository = repository;

    }

    /**
     * 商家查询全部餐桌。
     */
    public List<RestaurantTableVO> getAllTables() {

        return repository
                .findAllByOrderByIdAsc()
                .stream()
                .map(this::convertVO)
                .toList();

    }

    /**
     * 顾客根据餐桌编号查询有效餐桌。
     *
     * 只能返回状态为启用的餐桌。
     */
    public RestaurantTableVO getAvailableByCode(
            String tableCode
    ) {

        String normalizedCode =
                normalizeTableCode(
                        tableCode
                );

        RestaurantTable table =
                repository
                        .findByTableCodeAndStatus(
                                normalizedCode,
                                STATUS_ENABLED
                        );

        if (table == null) {

            throw new BusinessException(
                    "餐桌不存在或已停用"
            );

        }

        return convertVO(table);

    }

    /**
     * 商家新增餐桌。
     */
    public RestaurantTableVO addTable(
            RestaurantTableDTO dto
    ) {

        validateDTO(dto);

        String normalizedCode =
                normalizeTableCode(
                        dto.getTableCode()
                );

        RestaurantTable existing =
                repository.findByTableCode(
                        normalizedCode
                );

        if (existing != null) {

            throw new BusinessException(
                    "餐桌编号已经存在"
            );

        }

        RestaurantTable table =
                new RestaurantTable();

        table.setTableCode(
                normalizedCode
        );

        table.setTableName(
                normalizeTableName(
                        dto.getTableName()
                )
        );

        table.setStatus(
                STATUS_ENABLED
        );

        RestaurantTable saved =
                repository.save(table);

        return convertVO(saved);

    }

    /**
     * 商家修改餐桌。
     */
    public RestaurantTableVO updateTable(
            Long id,
            RestaurantTableDTO dto
    ) {

        if (id == null) {

            throw new BusinessException(
                    "餐桌ID不能为空"
            );

        }

        validateDTO(dto);

        RestaurantTable table =
                repository
                        .findById(id)
                        .orElseThrow(
                                () ->
                                        new BusinessException(
                                                "餐桌不存在"
                                        )
                        );

        String normalizedCode =
                normalizeTableCode(
                        dto.getTableCode()
                );

        RestaurantTable codeOwner =
                repository.findByTableCode(
                        normalizedCode
                );

        if (
                codeOwner != null
                        &&
                        !codeOwner
                                .getId()
                                .equals(id)
        ) {

            throw new BusinessException(
                    "餐桌编号已经存在"
            );

        }

        table.setTableCode(
                normalizedCode
        );

        table.setTableName(
                normalizeTableName(
                        dto.getTableName()
                )
        );

        RestaurantTable saved =
                repository.save(table);

        return convertVO(saved);

    }

    /**
     * 商家启用餐桌。
     */
    public RestaurantTableVO upTable(
            Long id
    ) {

        RestaurantTable table =
                getTableEntity(id);

        if (
                table.getStatus()
                        == STATUS_ENABLED
        ) {

            throw new BusinessException(
                    "餐桌已经启用"
            );

        }

        table.setStatus(
                STATUS_ENABLED
        );

        RestaurantTable saved =
                repository.save(table);

        return convertVO(saved);

    }

    /**
     * 商家停用餐桌。
     */
    public RestaurantTableVO downTable(
            Long id
    ) {

        RestaurantTable table =
                getTableEntity(id);

        if (
                table.getStatus()
                        == STATUS_DISABLED
        ) {

            throw new BusinessException(
                    "餐桌已经停用"
            );

        }

        table.setStatus(
                STATUS_DISABLED
        );

        RestaurantTable saved =
                repository.save(table);

        return convertVO(saved);

    }

    /**
     * 根据ID取得餐桌实体。
     */
    private RestaurantTable getTableEntity(
            Long id
    ) {

        if (id == null) {

            throw new BusinessException(
                    "餐桌ID不能为空"
            );

        }

        return repository
                .findById(id)
                .orElseThrow(
                        () ->
                                new BusinessException(
                                        "餐桌不存在"
                                )
                );

    }

    /**
     * 校验新增、修改参数。
     */
    private void validateDTO(
            RestaurantTableDTO dto
    ) {

        if (dto == null) {

            throw new BusinessException(
                    "餐桌参数不能为空"
            );

        }

        String tableCode =
                dto.getTableCode();

        if (
                tableCode == null
                        ||
                        tableCode.isBlank()
        ) {

            throw new BusinessException(
                    "餐桌编号不能为空"
            );

        }

        if (
                tableCode.trim().length()
                        > 30
        ) {

            throw new BusinessException(
                    "餐桌编号不能超过30个字符"
            );

        }

        String tableName =
                dto.getTableName();

        if (
                tableName == null
                        ||
                        tableName.isBlank()
        ) {

            throw new BusinessException(
                    "餐桌名称不能为空"
            );

        }

        if (
                tableName.trim().length()
                        > 50
        ) {

            throw new BusinessException(
                    "餐桌名称不能超过50个字符"
            );

        }

    }

    /**
     * 统一格式化餐桌编号。
     *
     * a05、A05、 a05
     * 最终都保存为 A05。
     */
    private String normalizeTableCode(
            String tableCode
    ) {

        if (
                tableCode == null
                        ||
                        tableCode.isBlank()
        ) {

            throw new BusinessException(
                    "餐桌编号不能为空"
            );

        }

        return tableCode
                .trim()
                .toUpperCase(
                        Locale.ROOT
                );

    }

    /**
     * 格式化餐桌名称。
     */
    private String normalizeTableName(
            String tableName
    ) {

        if (
                tableName == null
                        ||
                        tableName.isBlank()
        ) {

            throw new BusinessException(
                    "餐桌名称不能为空"
            );

        }

        return tableName.trim();

    }

    /**
     * Entity转VO。
     */
    private RestaurantTableVO convertVO(
            RestaurantTable table
    ) {

        RestaurantTableVO vo =
                new RestaurantTableVO();

        vo.setId(
                table.getId()
        );

        vo.setTableCode(
                table.getTableCode()
        );

        vo.setTableName(
                table.getTableName()
        );

        vo.setStatus(
                table.getStatus()
        );

        vo.setStatusName(
                table.getStatus()
                        == STATUS_ENABLED
                        ? "启用"
                        : "停用"
        );

        vo.setCreateTime(
                table.getCreateTime()
        );

        return vo;

    }

}