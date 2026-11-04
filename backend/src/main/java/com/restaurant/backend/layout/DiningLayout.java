package com.restaurant.backend.layout;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** 布局与经营数据分离，主键就是所属餐厅。 */
@Entity
@Getter
@Setter
@Table(name = "dining_layout")
public class DiningLayout {
  @Id private Long restaurantId;

  @Column(nullable = false)
  private long revision;

  @Lob
  @Column(columnDefinition = "LONGTEXT")
  private String draft;

  @Lob
  @Column(columnDefinition = "LONGTEXT")
  private String published;
}
