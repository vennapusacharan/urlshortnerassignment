package com.urlshortener.backend.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.urlshortener.backend.exception.QrGenerationException;
import com.urlshortener.backend.exception.ShortUrlExpiredException;
import com.urlshortener.backend.exception.ShortUrlNotFoundException;
import com.urlshortener.backend.repository.ShortUrlRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;

/**
 * Generates QR codes on demand for short URLs.
 *
 * Design decisions (see EngineeringDecisions.md Section 11):
 * - On-demand generation (not stored) — no schema change required
 * - PNG format — universal client support
 * - 250x250 pixels — readable on mobile without being oversized
 * - Error correction M — medium resilience, standard for URLs
 */
@Service
public class QrCodeService {

    private static final int QR_SIZE = 250;
    private static final String FORMAT = "PNG";
    private static final ErrorCorrectionLevel ERROR_CORRECTION = ErrorCorrectionLevel.M;

    private final ShortUrlRepository shortUrlRepository;

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl;

    public QrCodeService(ShortUrlRepository shortUrlRepository) {
        this.shortUrlRepository = shortUrlRepository;
    }

    /**
     * Generates a PNG QR code for the given short code.
     * The QR encodes the full short URL (baseUrl + "/" + shortCode).
     *
     * @return PNG image bytes
     * @throws ShortUrlNotFoundException if shortCode does not exist
     * @throws ShortUrlExpiredException  if the short URL has expired
     * @throws QrGenerationException     if ZXing fails to generate the image
     */
    public byte[] generateQrCode(String shortCode) {
        var shortUrl = shortUrlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortUrlNotFoundException(shortCode));

        if (!shortUrl.isActive()) {
            throw new ShortUrlNotFoundException(shortCode);
        }

        if (shortUrl.isExpired()) {
            throw new ShortUrlExpiredException(shortCode);
        }

        String targetUrl = baseUrl + "/" + shortCode;

        try {
            QRCodeWriter writer = new QRCodeWriter();
            Map<EncodeHintType, Object> hints = Map.of(
                    EncodeHintType.ERROR_CORRECTION, ERROR_CORRECTION,
                    EncodeHintType.MARGIN, 1
            );

            BitMatrix matrix = writer.encode(targetUrl, BarcodeFormat.QR_CODE, QR_SIZE, QR_SIZE, hints);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, FORMAT, out);
            return out.toByteArray();

        } catch (WriterException | IOException e) {
            throw new QrGenerationException("Failed to generate QR code for: " + shortCode, e);
        }
    }
}
