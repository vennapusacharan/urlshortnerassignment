package com.urlshortener.backend.controller;
import com.urlshortener.backend.service.QrCodeService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/urls")
public class QrCodeController {
    private final QrCodeService qrCodeService;
    public QrCodeController(QrCodeService qrCodeService) { this.qrCodeService = qrCodeService; }

    @GetMapping(value = "/{shortCode}/qr", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> getQrCode(@PathVariable String shortCode) {
        byte[] image = qrCodeService.generateQrCode(shortCode);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_PNG);
        headers.setContentLength(image.length);
        return ResponseEntity.ok().headers(headers).body(image);
    }
}
