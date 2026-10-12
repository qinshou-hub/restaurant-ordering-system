package com.restaurant.backend.ocr.controller;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.ocr.dto.OcrRecognitionVO;
import com.restaurant.backend.ocr.exception.OcrException;
import com.restaurant.backend.ocr.service.OcrRecognitionService;
import com.restaurant.backend.ocr.service.OcrRequestRateLimiter;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/ocr")
public class OcrController {

  private static final Set<String> ALLOWED_AUTHORITIES =
      Set.of("ROLE_MERCHANT", "ROLE_ADMIN", "MERCHANT", "ADMIN");

  private final OcrRecognitionService recognitionService;
  private final OcrRequestRateLimiter rateLimiter;

  public OcrController(
      OcrRecognitionService recognitionService, OcrRequestRateLimiter rateLimiter) {
    this.recognitionService = recognitionService;
    this.rateLimiter = rateLimiter;
  }

  @PostMapping(value = "/recognize", consumes = "multipart/form-data")
  public ResponseEntity<Result<OcrRecognitionVO>> recognize(
      @RequestParam("image") MultipartFile image, Authentication authentication) {
    validateAccess(authentication);
    rateLimiter.check(authentication.getName());
    OcrRecognitionVO result = recognitionService.recognize(image);
    return ResponseEntity.ok()
        .header("X-Request-Id", result.requestId())
        .body(Result.success(result));
  }

  private void validateAccess(Authentication authentication) {
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication instanceof AnonymousAuthenticationToken) {
      throw new OcrException(HttpStatus.UNAUTHORIZED, "请先登录");
    }
    boolean allowed =
        authentication.getAuthorities().stream()
            .anyMatch(authority -> ALLOWED_AUTHORITIES.contains(authority.getAuthority()));
    if (!allowed) {
      throw new OcrException(HttpStatus.FORBIDDEN, "当前账号无权使用图片识别功能");
    }
  }
}
