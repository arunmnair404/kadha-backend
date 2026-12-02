package com.kadha.store.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Set;

/**
 * Serves the site.
 * - The Angular storefront is served at the main address, with page-refresh support for its routes.
 * - The original HTML storefront is served under /classic/.
 * - The admin panel is part of the Angular app, served under /admin/.
 */
@RestController
public class SiteController {

    // Folders and files that must never be served.
    private static final Set<String> BLOCKED = Set.of("backend", "data", "node_modules", "server.js", ".git");

    private final Path siteRoot;
    private final Path webRoot;

    public SiteController(@Value("${kadha.site-root}") String siteRoot,
                          @Value("${kadha.web-root}") String webRoot) {
        this.siteRoot = Paths.get(siteRoot).toAbsolutePath().normalize();
        this.webRoot = Paths.get(webRoot).toAbsolutePath().normalize();
    }

    @GetMapping("/**")
    public ResponseEntity<byte[]> serve(HttpServletRequest request) throws IOException {
        String path = URLDecoder.decode(request.getRequestURI(), StandardCharsets.UTF_8);

        // The original HTML storefront comes from the site folder.
        // Admin panel is part of the Angular app (/admin/...), so it comes from the web folder.
        if (path.equals("/admin") || path.startsWith("/admin/")) return fromWeb("/index.html");
        if (path.equals("/classic") || path.equals("/classic/")) return fromSite("/index.html");
        if (path.startsWith("/classic/")) return fromSite(path.substring("/classic".length()));

        // Angular storefront.
        if (path.equals("/") || path.isEmpty()) return fromWeb("/index.html");
        Path direct = resolve(webRoot, path);
        if (direct != null && Files.isRegularFile(direct)) return ok(direct);

        // Routes such as /collections or /product/kd-001 return the app shell.
        String last = path.substring(path.lastIndexOf('/') + 1);
        if (!last.contains(".")) return fromWeb("/index.html");

        return notFound();
    }

    private ResponseEntity<byte[]> fromWeb(String path) throws IOException {
        Path file = resolve(webRoot, path);
        if (file == null || !Files.isRegularFile(file)) return notFound();
        return ok(file);
    }

    private ResponseEntity<byte[]> fromSite(String path) throws IOException {
        if (path.endsWith("/")) path = path + "index.html";
        Path file = resolve(siteRoot, path);
        if (file == null || !Files.isRegularFile(file)) return notFound();
        return ok(file);
    }

    /** Returns the file under root, or null if the path is outside root or blocked. */
    private Path resolve(Path root, String path) {
        String rel = path.startsWith("/") ? path.substring(1) : path;
        if (rel.isEmpty()) return null;
        String first = rel.split("/")[0];
        if (BLOCKED.contains(first)) return null;
        Path file = root.resolve(rel).normalize();
        return file.startsWith(root) ? file : null;
    }

    private ResponseEntity<byte[]> ok(Path file) throws IOException {
        return ResponseEntity.ok()
                .contentType(mediaType(file.getFileName().toString()))
                .header(HttpHeaders.CACHE_CONTROL, "no-cache")
                .body(Files.readAllBytes(file));
    }

    private ResponseEntity<byte[]> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(MediaType.TEXT_PLAIN)
                .body("Not found".getBytes(StandardCharsets.UTF_8));
    }

    private static MediaType mediaType(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".html")) return MediaType.TEXT_HTML;
        if (n.endsWith(".css")) return MediaType.valueOf("text/css");
        if (n.endsWith(".js") || n.endsWith(".mjs")) return MediaType.valueOf("application/javascript");
        if (n.endsWith(".json") || n.endsWith(".webmanifest")) return MediaType.APPLICATION_JSON;
        if (n.endsWith(".png")) return MediaType.IMAGE_PNG;
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return MediaType.IMAGE_JPEG;
        if (n.endsWith(".webp")) return MediaType.valueOf("image/webp");
        if (n.endsWith(".svg")) return MediaType.valueOf("image/svg+xml");
        if (n.endsWith(".ico")) return MediaType.valueOf("image/x-icon");
        if (n.endsWith(".woff2")) return MediaType.valueOf("font/woff2");
        if (n.endsWith(".woff")) return MediaType.valueOf("font/woff");
        if (n.endsWith(".mp4")) return MediaType.valueOf("video/mp4");
        if (n.endsWith(".xml")) return MediaType.APPLICATION_XML;
        if (n.endsWith(".txt")) return MediaType.TEXT_PLAIN;
        return MediaType.APPLICATION_OCTET_STREAM;
    }
}
