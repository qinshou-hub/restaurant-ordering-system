package com.restaurant.backend.dto;

import java.util.List;
import lombok.Data;

@Data
public class PackageGroupDTO {
  private Long id;
  private String name;
  private Integer sortOrder;
  private Integer requiredQuantity;
  private Integer status;
  private List<PackageOptionDTO> options;
}
