package user.presentation;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import user.presentation.RichMessageCodec.ImagePayload;

/**
 * Nén và giải mã ảnh đính kèm bằng JDK stdlib (javax.imageio.ImageIO),
 * đảm bảo kích thước Base64 luôn <= 38.000 bytes để tương thích DB 64 KB và AES-GCM.
 */
public final class ImageAttachmentCodec {
    public static final int MAX_BASE64_BYTES = RichMessageCodec.MAX_IMAGE_BASE64_BYTES;
    private static final int[] MAX_DIMENSIONS = { 720, 560, 440, 320, 240 };
    private static final float[] JPEG_QUALITIES = { 0.80f, 0.68f, 0.56f, 0.45f, 0.35f };

    private ImageAttachmentCodec() {}

    public static ImagePayload compressFile(Path file) throws IOException {
        if (file == null || !Files.isRegularFile(file)) {
            throw new IOException("Không tìm thấy tệp ảnh hợp lệ.");
        }
        BufferedImage src = ImageIO.read(file.toFile());
        if (src == null) {
            throw new IOException("Định dạng ảnh không được hỗ trợ.");
        }
        String name = file.getFileName() != null ? file.getFileName().toString() : "image.jpg";
        return compressBufferedImage(src, name);
    }

    public static ImagePayload compressBufferedImage(BufferedImage src, String fileName) throws IOException {
        if (src == null) {
            throw new IOException("Dữ liệu ảnh trống.");
        }
        String safeName = (fileName == null || fileName.isBlank()) ? "image.jpg" : fileName;

        for (int maxDim : MAX_DIMENSIONS) {
            BufferedImage scaled = scaleToOpaqueRgb(src, maxDim);
            for (float quality : JPEG_QUALITIES) {
                byte[] jpegBytes = encodeJpeg(scaled, quality);
                String b64 = Base64.getEncoder().encodeToString(jpegBytes);
                if (b64.length() <= MAX_BASE64_BYTES) {
                    return new ImagePayload(
                            "image/jpeg",
                            scaled.getWidth(),
                            scaled.getHeight(),
                            jpegBytes.length,
                            safeName,
                            b64
                    );
                }
            }
        }
        throw new IOException("Ảnh quá phức tạp, không thể nén dưới ngưỡng cho phép.");
    }

    public static byte[] decodeBytes(ImagePayload payload) {
        if (payload == null || payload.base64() == null || payload.base64().isBlank()) {
            return new byte[0];
        }
        try {
            return Base64.getDecoder().decode(payload.base64());
        } catch (IllegalArgumentException ex) {
            return new byte[0];
        }
    }

    public static String sanitizeFileName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return "image.jpg";
        }
        String cleaned = rawName.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        while (cleaned.contains("..")) {
            cleaned = cleaned.replace("..", "_");
        }
        if (cleaned.isEmpty() || ".".equals(cleaned)) {
            return "image.jpg";
        }
        if (cleaned.length() > 64) {
            cleaned = cleaned.substring(0, 64);
        }
        return cleaned;
    }

    public static void saveToFile(ImagePayload payload, Path target) throws IOException {
        if (target == null) {
            throw new IOException("Đường dẫn lưu không hợp lệ.");
        }
        byte[] bytes = decodeBytes(payload);
        if (bytes.length == 0) {
            throw new IOException("Không có dữ liệu ảnh để lưu.");
        }
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        Files.write(target, bytes);
    }

    private static BufferedImage scaleToOpaqueRgb(BufferedImage src, int maxDim) {
        int w = src.getWidth();
        int h = src.getHeight();
        double scale = Math.min(1.0, (double) maxDim / Math.max(w, h));
        int targetW = Math.max(1, (int) Math.round(w * scale));
        int targetH = Math.max(1, (int) Math.round(h * scale));

        BufferedImage out = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, targetW, targetH);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, targetW, targetH, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    private static byte[] encodeJpeg(BufferedImage image, float quality) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw new IOException("Không tìm thấy bộ mã hóa JPEG.");
        }
        ImageWriter writer = writers.next();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (param.canWriteCompressed()) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(quality);
            }
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return baos.toByteArray();
    }
}
