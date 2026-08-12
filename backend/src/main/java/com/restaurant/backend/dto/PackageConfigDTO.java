package com.restaurant.backend.dto;

import lombok.Data;

import java.util.List;

@Data
public class PackageConfigDTO {
    private List<PackageGroupDTO> groups;
}
