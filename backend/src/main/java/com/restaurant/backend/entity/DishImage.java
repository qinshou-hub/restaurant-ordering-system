package com.restaurant.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(
        name = "dish_image",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_dish_image_dish_sort",
                        columnNames = {
                                "dish_id",
                                "sort_order"
                        }
                ),
                @UniqueConstraint(
                        name = "uk_dish_image_storage_key",
                        columnNames = "storage_key"
                ),
                @UniqueConstraint(
                        name = "uk_dish_image_dish_hash",
                        columnNames = {
                                "dish_id",
                                "content_hash"
                        }
                )
        }
)
public class DishImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(
            fetch = FetchType.LAZY,
            optional = false
    )
    @JoinColumn(
            name = "dish_id",
            nullable = false
    )
    private Dish dish;

    @Column(
            name = "image_url",
            nullable = false,
            length = 1000
    )
    private String imageUrl;

    @Column(
            name = "storage_key",
            nullable = false,
            length = 255
    )
    private String storageKey;

    @Column(
            name = "content_type",
            nullable = false,
            length = 50
    )
    private String contentType;

    @Column(
            name = "file_size",
            nullable = false
    )
    private Long fileSize;

    @Column(
            name = "content_hash",
            nullable = false,
            length = 64
    )
    private String contentHash;

    @Column(
            name = "sort_order",
            nullable = false
    )
    private Integer sortOrder;

    @Column(
            name = "create_time",
            nullable = false,
            updatable = false
    )
    private LocalDateTime createTime;

    @PrePersist
    public void beforeCreate() {

        if (createTime == null) {

            createTime = LocalDateTime.now();

        }

    }

}
