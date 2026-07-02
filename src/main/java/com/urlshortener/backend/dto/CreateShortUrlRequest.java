package com.urlshortener.backend.dto;
import jakarta.validation.constraints.*;

public class CreateShortUrlRequest {
    @NotBlank(message = "longUrl is required")
    @Pattern(regexp = "^(https?://)[\\w.-]+(:\\d+)?(/.*)?$", message = "longUrl must be a valid http/https URL")
    private String longUrl;
    @Pattern(regexp = "^[a-zA-Z0-9_-]{4,20}$", message = "customAlias must be 4-20 alphanumeric/underscore/hyphen characters")
    private String customAlias;
    @Min(value = 1, message = "expiresInDays must be at least 1")
    private Integer expiresInDays;

    public CreateShortUrlRequest() {}
    public String getLongUrl() { return longUrl; }
    public void setLongUrl(String longUrl) { this.longUrl = longUrl; }
    public String getCustomAlias() { return customAlias; }
    public void setCustomAlias(String customAlias) { this.customAlias = customAlias; }
    public Integer getExpiresInDays() { return expiresInDays; }
    public void setExpiresInDays(Integer expiresInDays) { this.expiresInDays = expiresInDays; }
}
