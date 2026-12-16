package com.yq.travel.framework.util;

import lombok.extern.slf4j.Slf4j;
import net.coobird.thumbnailator.Thumbnails;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * 图片等比压缩工具 —— 等比缩放到指定长边 + 降 JPEG 质量，不裁剪画面内容
 */
@Slf4j
public final class ImageCompressUtil {

    private static final int TARGET_KB = 100;

    private ImageCompressUtil() {}

    /**
     * 压缩图片，返回压缩后的字节数组。小于目标大小的直接返回原数据。
     */
    public static byte[] compress(byte[] original, String filename) {
        int beforeKB = original.length / 1024;
        if (beforeKB <= TARGET_KB) {
            if (filename != null) {
                log.info("图片压缩跳过(已达标): {} 大小 {}KB", filename, beforeKB);
            }
            return original;
        }

        try (InputStream in = new ByteArrayInputStream(original)) {
            BufferedImage img = ImageIO.read(in);
            if (img == null) {
                log.warn("无法解码图片: {}", filename);
                return original;
            }

            int ow = img.getWidth();
            int oh = img.getHeight();

            // 按压缩倍数估算初始质量
            double ratio = (double) beforeKB / TARGET_KB;
            float q = ratio <= 2 ? 0.8f : ratio <= 5 ? 0.5f : ratio <= 10 ? 0.35f : 0.3f;

            // 长边从 2000 → 1500 → 1000 → 600 逐级降，直到 ≤100KB
            byte[] out = null;
            for (int edge : new int[]{2000, 1500, 1000, 600}) {
                int longEdge = Math.max(ow, oh);
                double scale = longEdge > edge ? (double) edge / longEdge : 1.0;
                BufferedImage source = Thumbnails.of(img).scale(scale).imageType(BufferedImage.TYPE_INT_RGB).asBufferedImage();

                out = encodeJpeg(source, q);
                if (out.length / 1024 > TARGET_KB) {
                    out = encodeJpeg(source, 0.3f);
                }
                if (out.length / 1024 <= TARGET_KB) break;
            }
            logCompress(filename, beforeKB, out.length / 1024);
            return out;
        } catch (Exception e) {
            log.error("图片压缩失败: {}", filename, e);
            return original;
        }
    }

    private static byte[] encodeJpeg(BufferedImage img, float quality) throws Exception {
        // 确保 RGB 色彩空间，避免 PNG/CMYK 编码 JPEG 时 Bogus input colorspace
        BufferedImage rgb = img;
        if (img.getType() != BufferedImage.TYPE_INT_RGB) {
            rgb = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
            rgb.createGraphics().drawImage(img, 0, 0, null);
            rgb.createGraphics().dispose();
        }

        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(bos)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            writer.write(null, new IIOImage(rgb, null, null), param);
        } finally {
            writer.dispose();
        }
        return bos.toByteArray();
    }

    private static void logCompress(String name, int beforeKB, int afterKB) {
        log.info("图片压缩: {} 压缩前 {}KB → 压缩后 {}KB", name, beforeKB, afterKB);
    }
}
