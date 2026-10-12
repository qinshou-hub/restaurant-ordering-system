package com.restaurant.backend.dto;

import java.util.List;
import lombok.Data;

@Data
public class PackageGroupVO {

  private Long id;
  private String name;
  private Integer sortOrder;
  private Integer requiredQuantity;
  private List<PackageOptionVO> options;
}
