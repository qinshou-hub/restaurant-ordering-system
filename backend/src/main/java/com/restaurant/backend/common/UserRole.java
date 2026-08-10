package com.restaurant.backend.common;


public class UserRole {


    //普通顾客
    public static final int CUSTOMER = 0;


    //商家
    public static final int MERCHANT = 1;


    //系统管理员
    public static final int ADMIN = 2;


    public static String getName(Integer role){


        if(role == null){

            return "未知角色";

        }


        return switch(role){

            case CUSTOMER -> "普通顾客";

            case MERCHANT -> "商家";

            case ADMIN -> "管理员";

            default -> "未知角色";

        };

    }

    public static String getAuthority(Integer role){


        if(role == null){

            return null;

        }


        return switch(role){

            case CUSTOMER -> "ROLE_CUSTOMER";

            case MERCHANT -> "ROLE_MERCHANT";

            case ADMIN -> "ROLE_ADMIN";

            default -> null;

        };

    }

}