package com.restaurant.backend.common;

public class OrderStatus {


    public static final int WAIT_PAY = 0;

    public static final int PAID = 1;

    public static final int MAKING = 2;

    public static final int FINISHED = 3;

    public static final int CANCEL = 4;

    public static String getName(Integer status){

        return switch(status){

            case WAIT_PAY -> "待支付";

            case PAID -> "已支付";

            case MAKING -> "制作中";

            case FINISHED -> "已完成";

            case CANCEL -> "已取消";

            default -> "未知状态";

        };

    }
}

