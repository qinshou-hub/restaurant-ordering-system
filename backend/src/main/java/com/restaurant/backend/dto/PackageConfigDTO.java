package com.restaurant.backend.dto;

import java.util.List;
import lombok.Data;

@Data
public class PackageConfigDTO {
  private List<PackageGroupDTO> groups;
}
