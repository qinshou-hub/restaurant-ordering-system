package com.restaurant.backend.dto;


public class OrderStatisticsVO {


    //全部订单数量
    private Long total;


    //待支付
    private Long waitPay;


    //已支付
    private Long paid;


    //制作中
    private Long making;


    //已完成
    private Long finished;


    //已取消
    private Long cancel;



    public Long getTotal() {
        return total;
    }


    public void setTotal(Long total) {
        this.total = total;
    }


    public Long getWaitPay() {
        return waitPay;
    }


    public void setWaitPay(Long waitPay) {
        this.waitPay = waitPay;
    }


    public Long getPaid() {
        return paid;
    }


    public void setPaid(Long paid) {
        this.paid = paid;
    }


    public Long getMaking() {
        return making;
    }


    public void setMaking(Long making) {
        this.making = making;
    }


    public Long getFinished() {
        return finished;
    }


    public void setFinished(Long finished) {
        this.finished = finished;
    }


    public Long getCancel() {
        return cancel;
    }


    public void setCancel(Long cancel) {
        this.cancel = cancel;
    }

}