package cn.cikian.captcha.server.resource;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.config.CaptchaServerProperties;
import org.springframework.stereotype.Component;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

/**
 * <p>
 * 上传图片处理：限制分辨率、等比缩放、JPEG 压缩；保留 PNG 透明通道
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Component
public class ImageProcessor {

    private final CaptchaServerProperties.ResourceStorage properties;

    public ImageProcessor(CaptchaServerProperties properties) {
        this.properties = properties.getResourceStorage();
    }

    /**
     * 处理上传图片；不放大，只按最大宽高等比缩小，并重新编码压缩。
     */
    public ProcessedImage process(byte[] input) {
        BufferedImage source;
        try {
            source = ImageIO.read(new ByteArrayInputStream(input));
        } catch (IOException e) {
            throw ApiException.invalidParam("图片格式无法识别");
        }
        if (source == null) {
            throw ApiException.invalidParam("仅支持 JPG/PNG 图片");
        }
        long pixels = (long) source.getWidth() * source.getHeight();
        long maxPixels = properties.getMaxPixels() > 0 ? properties.getMaxPixels() : 40_000_000L;
        if (pixels > maxPixels) {
            throw ApiException.invalidParam("图片像素过大，请压缩后再上传");
        }
        boolean alpha = source.getColorModel().hasAlpha();
        boolean png = isPng(input);
        int maxWidth = properties.getMaxWidth() > 0 ? properties.getMaxWidth() : 960;
        int maxHeight = properties.getMaxHeight() > 0 ? properties.getMaxHeight() : 576;
        double scale = Math.min(1.0d, Math.min(
                (double) maxWidth / source.getWidth(),
                (double) maxHeight / source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));

        BufferedImage target = new BufferedImage(width, height,
                alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            if (!alpha) {
                graphics.setColor(java.awt.Color.WHITE);
                graphics.fillRect(0, 0, width, height);
            }
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }

        if (png || alpha) {
            return new ProcessedImage(writePng(target), "image/png", ".png", width, height);
        }
        return new ProcessedImage(writeJpeg(target), "image/jpeg", ".jpg", width, height);
    }

    private static boolean isPng(byte[] bytes) {
        return bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G'
                && bytes[4] == 0x0D && bytes[5] == 0x0A
                && bytes[6] == 0x1A && bytes[7] == 0x0A;
    }

    private byte[] writePng(BufferedImage image) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", output);
            return output.toByteArray();
        } catch (IOException e) {
            throw ApiException.invalidParam("图片处理失败");
        }
    }

    private byte[] writeJpeg(BufferedImage image) {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw ApiException.internal("当前环境不支持 JPEG 编码");
        }
        ImageWriter writer = writers.next();
        try (ByteArrayOutputStream output = new ByteArrayOutputStream();
             ImageOutputStream stream = ImageIO.createImageOutputStream(output)) {
            writer.setOutput(stream);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (param.canWriteCompressed()) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(clampQuality(properties.getJpegQuality()));
            }
            writer.write(null, new IIOImage(image, null, null), param);
            stream.flush();
            return output.toByteArray();
        } catch (IOException e) {
            throw ApiException.invalidParam("图片处理失败");
        } finally {
            writer.dispose();
        }
    }

    private static float clampQuality(float quality) {
        if (quality < 0.1f) {
            return 0.1f;
        }
        if (quality > 1.0f) {
            return 1.0f;
        }
        return quality;
    }

    public record ProcessedImage(byte[] bytes, String contentType, String extension,
                                 int width, int height) {
    }
}
