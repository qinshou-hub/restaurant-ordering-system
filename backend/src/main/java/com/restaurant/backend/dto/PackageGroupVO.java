package com.restaurant.backend.dto;

import lombok.Data;

import java.util.List;

@Data
public class PackageGroupVO {

    private Long id;
    private String name;
    private Integer sortOrder;
    private Integer requiredQuantity;
    private List<PackageOptionVO> options;
}
