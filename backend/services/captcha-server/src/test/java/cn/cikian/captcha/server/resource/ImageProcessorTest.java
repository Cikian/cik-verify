package cn.cikian.captcha.server.resource;

import cn.cikian.captcha.server.config.CaptchaServerProperties;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImageProcessorTest {

    @Test
    void shouldResizeAndCompressOpaqueJpeg() throws IOException {
        CaptchaServerProperties properties = new CaptchaServerProperties();
        properties.getResourceStorage().setMaxWidth(960);
        properties.getResourceStorage().setMaxHeight(576);
        properties.getResourceStorage().setJpegQuality(0.6f);
        ImageProcessor processor = new ImageProcessor(properties);

        byte[] source = jpeg(1600, 1200);
        ImageProcessor.ProcessedImage processed = processor.process(source);

        assertEquals("image/jpeg", processed.contentType());
        assertEquals(".jpg", processed.extension());
        assertEquals(768, processed.width());
        assertEquals(576, processed.height());
        assertTrue(processed.bytes().length < source.length);
    }

    @Test
    void shouldKeepPngFormatAndTransparency() throws IOException {
        CaptchaServerProperties properties = new CaptchaServerProperties();
        properties.getResourceStorage().setMaxWidth(300);
        properties.getResourceStorage().setMaxHeight(300);
        ImageProcessor processor = new ImageProcessor(properties);

        BufferedImage image = new BufferedImage(800, 400, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(new Color(10, 20, 30, 120));
        graphics.fillOval(10, 10, 700, 350);
        graphics.dispose();
        ByteArrayOutputStream source = new ByteArrayOutputStream();
        ImageIO.write(image, "png", source);

        ImageProcessor.ProcessedImage processed = processor.process(source.toByteArray());
        assertEquals("image/png", processed.contentType());
        assertEquals(".png", processed.extension());
        assertEquals(300, processed.width());
        assertEquals(150, processed.height());
    }

    private byte[] jpeg(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        for (int x = 0; x < width; x++) {
            graphics.setColor(new Color((x * 3) % 255, (x * 5) % 255, (x * 7) % 255));
            graphics.drawLine(x, 0, x, height);
        }
        graphics.setColor(Color.WHITE);
        graphics.fillOval(width / 3, height / 3, width / 3, height / 3);
        graphics.dispose();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", output);
        return output.toByteArray();
    }
}
