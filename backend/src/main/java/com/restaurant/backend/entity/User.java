package com.restaurant.backend.entity;

import com.restaurant.backend.common.UserRole;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;


@Data
@Entity
@Table(name="users")
public class User {


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;


    //微信用户唯一标识
    @Column(unique = true, nullable = false)
    private String openid;


    //昵称
    private String nickname;


    //头像
    private String avatar;


    private LocalDateTime createTime;


    @PrePersist
    public void beforeCreate(){


        if(createTime == null){

            createTime = LocalDateTime.now();

        }


        if(role == null){

            role = UserRole.CUSTOMER;

        }

    }

    //用户角色
    //0 普通顾客
    //1 商家
    //2 管理员
    private Integer role;


}