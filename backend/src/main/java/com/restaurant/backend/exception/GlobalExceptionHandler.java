package com.restaurant.backend.exception;


import com.restaurant.backend.common.Result;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;


@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * multipart请求没有携带file字段。
     */
    @ExceptionHandler(
            MissingServletRequestPartException.class
    )
    public Result<String> handleMissingFile(
            MissingServletRequestPartException error
    ) {

        return Result.error(
                "请选择要上传的图片"
        );

    }

    /**
     * 上传文件超过Spring multipart限制。
     */
    @ExceptionHandler(
            MaxUploadSizeExceededException.class
    )
    public Result<String> handleMaxUploadSize(
            MaxUploadSizeExceededException error
    ) {

        return Result.error(
                "图片大小不能超过5MB"
        );

    }

    /**
     * multipart请求格式错误或上传中断。
     */
    @ExceptionHandler(MultipartException.class)
    public Result<String> handleMultipart(
            MultipartException error
    ) {

        return Result.error(
                "图片上传失败，请重试"
        );

    }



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
