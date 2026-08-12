package com.restaurant.backend.dto;

import lombok.Data;

import java.util.List;

@Data
public class PackageGroupDTO {
    private Long id;
    private String name;
    private Integer sortOrder;
    private Integer requiredQuantity;
    private Integer status;
    private List<PackageOptionDTO> options;
}
