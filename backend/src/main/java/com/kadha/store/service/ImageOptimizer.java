package com.kadha.store.service;

import com.luciad.imageio.webp.WebPWriteParam;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

/**
 * Turns uploaded photos into WebP at a web-friendly size.
 * Keeps the photo's full frame (no crop), applies the phone's EXIF rotation so the
 * pixels come out upright, and falls back to the original bytes if anything fails.
 */
public final class ImageOptimizer {

    /** Widest edge kept. Product photos are shown well below this, even on large screens. */
    public static final int MAX_WIDTH = 1600;
    /** Lossy WebP quality, 0 to 1. */
    private static final float QUALITY = 0.82f;

    public record Result(byte[] data, String contentType) {}

    private ImageOptimizer() {}

    public static Result toWebP(byte[] original, String originalType) {
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(original));
            if (src == null) return new Result(original, originalType);

            int orientation = "image/jpeg".equals(originalType) ? exifOrientation(original) : 1;
            BufferedImage upright = applyOrientation(src, orientation);

            int w = upright.getWidth();
            int h = upright.getHeight();
            int tw = Math.min(w, MAX_WIDTH);
            int th = (int) Math.round((double) h * tw / w);

            // WebP has no separate background, so transparent pixels are flattened onto white.
            BufferedImage out = new BufferedImage(tw, th, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, tw, th);
            g.drawImage(upright, 0, 0, tw, th, null);
            g.dispose();

            return new Result(encodeWebP(out), "image/webp");
        } catch (IOException | RuntimeException e) {
            return new Result(original, originalType);
        }
    }

    private static byte[] encodeWebP(BufferedImage img) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByMIMEType("image/webp");
        if (!writers.hasNext()) throw new IOException("No WebP encoder available");
        ImageWriter writer = writers.next();
        try {
            WebPWriteParam param = new WebPWriteParam(writer.getLocale());
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionType(param.getCompressionTypes()[WebPWriteParam.LOSSY_COMPRESSION]);
            param.setCompressionQuality(QUALITY);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
                writer.setOutput(out);
                writer.write(null, new IIOImage(img, null, null), param);
            }
            return bytes.toByteArray();
        } finally {
            writer.dispose();
        }
    }

    /** Rotates or flips the image to match EXIF orientation values 1 to 8. */
    private static BufferedImage applyOrientation(BufferedImage src, int orientation) {
        if (orientation <= 1 || orientation > 8) return src;
        int w = src.getWidth();
        int h = src.getHeight();
        boolean swap = orientation >= 5;
        int ow = swap ? h : w;
        int oh = swap ? w : h;
        AffineTransform at = switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, h, w);
            default -> new AffineTransform(0, -1, 1, 0, 0, w);
        };
        BufferedImage out = new BufferedImage(ow, oh, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, ow, oh);
        g.transform(at);
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    /** Reads the EXIF Orientation tag from a JPEG, or returns 1 (upright) when there is none. */
    static int exifOrientation(byte[] d) {
        if (d.length < 4 || (d[0] & 0xff) != 0xFF || (d[1] & 0xff) != 0xD8) return 1;
        int p = 2;
        while (p + 4 <= d.length) {
            if ((d[p] & 0xff) != 0xFF) break;
            int marker = d[p + 1] & 0xff;
            if (marker == 0xDA || marker == 0xD9) break; // start of scan or end of image
            int len = ((d[p + 2] & 0xff) << 8) | (d[p + 3] & 0xff);
            if (marker == 0xE1 && p + 10 <= d.length
                    && d[p + 4] == 'E' && d[p + 5] == 'x' && d[p + 6] == 'i' && d[p + 7] == 'f'
                    && d[p + 8] == 0 && d[p + 9] == 0) {
                return readTiffOrientation(d, p + 10);
            }
            p += 2 + len;
        }
        return 1;
    }

    private static int readTiffOrientation(byte[] d, int tiff) {
        if (tiff + 8 > d.length) return 1;
        boolean little = d[tiff] == 'I';
        int ifd = tiff + (int) u32(d, tiff + 4, little);
        if (ifd + 2 > d.length) return 1;
        int count = u16(d, ifd, little);
        for (int i = 0; i < count; i++) {
            int entry = ifd + 2 + 12 * i;
            if (entry + 12 > d.length) return 1;
            if (u16(d, entry, little) == 0x0112) {
                int v = u16(d, entry + 8, little);
                return v >= 1 && v <= 8 ? v : 1;
            }
        }
        return 1;
    }

    private static int u16(byte[] d, int i, boolean little) {
        int a = d[i] & 0xff, b = d[i + 1] & 0xff;
        return little ? (b << 8) | a : (a << 8) | b;
    }

    private static long u32(byte[] d, int i, boolean little) {
        long a = d[i] & 0xff, b = d[i + 1] & 0xff, c = d[i + 2] & 0xff, e = d[i + 3] & 0xff;
        return little ? (e << 24) | (c << 16) | (b << 8) | a : (a << 24) | (b << 16) | (c << 8) | e;
    }
}
