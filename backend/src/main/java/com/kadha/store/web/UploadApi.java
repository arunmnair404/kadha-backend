package com.kadha.store.web;

import com.kadha.store.domain.StoredImage;
import com.kadha.store.repo.ImageRepository;
import com.kadha.store.service.ApiException;
import com.kadha.store.service.StoreService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;

/** Photo upload for the admin panel, and public serving of the uploaded photos. */
@RestController
@RequestMapping("/api")
public class UploadApi {

    private static final long MAX_BYTES = 5L * 1024 * 1024;

    private final StoreService store;
    private final ImageRepository images;

    public UploadApi(StoreService store, ImageRepository images) {
        this.store = store;
        this.images = images;
    }

    @PostMapping(value = "/admin/uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> upload(@RequestHeader(value = "Authorization", required = false) String auth,
                                      @RequestParam("file") MultipartFile file) throws IOException {
        if (!store.isAdmin(Auth.token(auth))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Sign in to the admin panel first.");
        }
        String type = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!type.equals("image/jpeg") && !type.equals("image/png") && !type.equals("image/webp")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please choose a JPG, PNG or WebP image.");
        }
        if (file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The image must be under 5 MB.");
        }
        StoredImage img = new StoredImage();
        img.setId(randomId());
        img.setContentType(type);
        img.setData(file.getBytes());
        img.setCreatedAt(Instant.now());
        images.save(img);
        return Map.of("url", "/api/uploads/" + img.getId());
    }

    @GetMapping("/uploads/{id}")
    public ResponseEntity<byte[]> serve(@PathVariable String id) {
        return images.findById(id)
                .map(img -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(img.getContentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                        .body(img.getData()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private static String randomId() {
        byte[] b = new byte[8];
        new SecureRandom().nextBytes(b);
        return HexFormat.of().formatHex(b);
    }
}
