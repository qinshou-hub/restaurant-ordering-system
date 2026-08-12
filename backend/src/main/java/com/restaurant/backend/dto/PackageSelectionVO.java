package com.restaurant.backend.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class PackageSelectionVO {

    private Long dishId;
    private String name;
    private BigDecimal basePrice;
    private BigDecimal minimumPrice;
    private String imageUrl;
    private List<PackageGroupVO> groups;
}
