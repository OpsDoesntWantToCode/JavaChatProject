package user.presentation;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import user.presentation.RichMessageCodec.ImagePayload;

class ImageAttachmentCodecTest {

    @Test
    void compressesLargePngWithAlphaUnderLimit(@TempDir Path tempDir) throws Exception {
        BufferedImage img = new BufferedImage(1600, 1200, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(59, 91, 219, 200));
        g.fillRect(100, 100, 1400, 1000);
        g.setColor(new Color(47, 168, 110, 220));
        g.fillOval(300, 200, 900, 700);
        g.dispose();

        Path pngFile = tempDir.resolve("sample.png");
        ImageIO.write(img, "png", pngFile.toFile());

        ImagePayload payload = ImageAttachmentCodec.compressFile(pngFile);
        assertEquals("image/jpeg", payload.mime());
        assertEquals("sample.png", payload.fileName());
        assertTrue(payload.base64().length() <= ImageAttachmentCodec.MAX_BASE64_BYTES);
        assertTrue(payload.width() <= 720 && payload.height() <= 720);

        byte[] decoded = ImageAttachmentCodec.decodeBytes(payload);
        assertTrue(decoded.length > 0);
        BufferedImage readBack = ImageIO.read(new ByteArrayInputStream(decoded));
        assertNotNull(readBack);
        assertEquals(payload.width(), readBack.getWidth());
        assertEquals(payload.height(), readBack.getHeight());

        Path saved = tempDir.resolve("out/saved.jpg");
        ImageAttachmentCodec.saveToFile(payload, saved);
        assertTrue(Files.exists(saved));
        assertEquals(decoded.length, Files.size(saved));
    }
}
