package com.restaurant.backend.exception;


import com.restaurant.backend.common.Result;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;


@RestControllerAdvice
public class GlobalExceptionHandler {



    //业务异常
    @ExceptionHandler(BusinessException.class)
    public Result<String> handleBusinessException(
            BusinessException e
    ){

        return Result.error(
                e.getMessage()
        );

    }





    //运行时异常
    @ExceptionHandler(RuntimeException.class)
    public Result<String> handleRuntimeException(
            RuntimeException e
    ){

        return Result.error(
                e.getMessage()
        );

    }





    //未知异常
    @ExceptionHandler(Exception.class)
    public Result<String> handleException(
            Exception e
    ){

        return Result.error(
                "系统异常，请稍后重试"
        );

    }


}