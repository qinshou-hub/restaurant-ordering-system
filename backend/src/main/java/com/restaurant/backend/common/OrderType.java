package com.restaurant.backend.common;


public class OrderType {


    //桌号订单
    public static final int TABLE = 0;


    //取餐订单
    public static final int PICKUP = 1;


    public static String getName(Integer type){


        //兼容添加orderType字段之前创建的历史订单
        if(type == null){

            return "未知类型";

        }


        return switch(type){

            case TABLE -> "桌号订单";

            case PICKUP -> "取餐订单";

            default -> "未知类型";

        };

    }

}