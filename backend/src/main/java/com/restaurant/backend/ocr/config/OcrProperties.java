package com.restaurant.backend.ocr.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.ocr")
public class OcrProperties {

  private boolean enabled = false;
  private String provider = "disabled";
  private long maxFileSize = 5 * 1024 * 1024L;
  private long requestIntervalMillis = 1500L;
  private int maxTextBlocks = 200;
  private int maxTotalTextCharacters = 20_000;
  private String tencentSecretId = "";
  private String tencentSecretKey = "";
  private String tencentRegion = "ap-guangzhou";

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public String getProvider() {
    return provider;
  }

  public void setProvider(String provider) {
    this.provider = provider;
  }

  public long getMaxFileSize() {
    return maxFileSize;
  }

  public void setMaxFileSize(long maxFileSize) {
    this.maxFileSize = maxFileSize;
  }

  public long getRequestIntervalMillis() {
    return requestIntervalMillis;
  }

  public void setRequestIntervalMillis(long requestIntervalMillis) {
    this.requestIntervalMillis = requestIntervalMillis;
  }

  public int getMaxTextBlocks() {
    return maxTextBlocks;
  }

  public void setMaxTextBlocks(int maxTextBlocks) {
    this.maxTextBlocks = maxTextBlocks;
  }

  public int getMaxTotalTextCharacters() {
    return maxTotalTextCharacters;
  }

  public void setMaxTotalTextCharacters(int maxTotalTextCharacters) {
    this.maxTotalTextCharacters = maxTotalTextCharacters;
  }

  public String getTencentSecretId() {
    return tencentSecretId;
  }

  public void setTencentSecretId(String tencentSecretId) {
    this.tencentSecretId = tencentSecretId;
  }

  public String getTencentSecretKey() {
    return tencentSecretKey;
  }

  public void setTencentSecretKey(String tencentSecretKey) {
    this.tencentSecretKey = tencentSecretKey;
  }

  public String getTencentRegion() {
    return tencentRegion;
  }

  public void setTencentRegion(String tencentRegion) {
    this.tencentRegion = tencentRegion;
  }
}
