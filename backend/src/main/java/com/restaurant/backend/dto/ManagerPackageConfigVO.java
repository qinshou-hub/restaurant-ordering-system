package com.restaurant.backend.dto;

import java.util.List;
import lombok.Data;

@Data
public class ManagerPackageConfigVO {
  private Long dishId;
  private String dishName;
  private String dishType;
  private List<PackageGroupDTO> groups;
}
