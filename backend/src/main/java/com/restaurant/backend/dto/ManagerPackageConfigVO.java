package com.restaurant.backend.dto;

import lombok.Data;

import java.util.List;

@Data
public class ManagerPackageConfigVO {
    private Long dishId;
    private String dishName;
    private String dishType;
    private List<PackageGroupDTO> groups;
}
