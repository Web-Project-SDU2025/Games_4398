package cn.edu.sdu.java.server.util;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** 校验资料页提交的头像，并将数据库里的图片转换为可预览的地址 */
public final class ProfileAvatar {
    // 资料页统一提交缩小的 JPEG，限制解码前的字节数和像素尺寸
    private static final int MAX_BYTES = 128 * 1024;
    private static final int MAX_EDGE = 256;
    // 旧版上传接口接收原图，允许常见的八兆以内照片
    public static final int ORIGINAL_BYTES = 8 * 1024 * 1024;
    private static final long ORIGINAL_PIXELS = 20000000;
    private static final String JPEG_PREFIX = "data:image/jpeg;base64,";

    /** 图片转换方法不需要保存实例状态 */
    private ProfileAvatar() {
    }

    /** 解码新头像，空字符串代表恢复默认头像 */
    public static byte[] decode(String source) {
        if (source == null) {
            throw new IllegalArgumentException("缺少头像内容");
        }
        if (source.isEmpty()) {
            return null;
        }
        int maxLength = JPEG_PREFIX.length() + 4 * ((MAX_BYTES + 2) / 3);
        if (source.length() > maxLength || !source.startsWith(JPEG_PREFIX)) {
            throw new IllegalArgumentException("头像格式或大小不正确");
        }
        byte[] bytes = Base64.getDecoder().decode(source.substring(JPEG_PREFIX.length()));
        if (bytes.length > MAX_BYTES || !JPEG_PREFIX.equals(imagePrefix(bytes, true, MAX_EDGE))) {
            throw new IllegalArgumentException("头像图片无法读取");
        }
        return bytes;
    }

    /** 从图片头识别旧头像，新提交的图片另需验证尺寸与像素内容 */
    private static String imagePrefix(byte[] bytes, boolean validatePixels, int edgeLimit) {
        if (bytes == null || bytes.length == 0 || bytes.length > ORIGINAL_BYTES) {
            return "";
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return "";
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                String format = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
                if (format.equals("jpeg") || format.equals("png") || format.equals("gif") || format.equals("bmp")) {
                    int width = reader.getWidth(0);
                    int height = reader.getHeight(0);
                    if (width < 1 || height < 1 || width > edgeLimit || height > edgeLimit || (long) width * height > ORIGINAL_PIXELS) {
                        return "";
                    }
                    if (validatePixels) {
                        reader.read(0);
                    }
                    return "data:image/" + format + ";base64,";
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException error) {
            return "";
        }
        return "";
    }

    /** 生成当前账户的头像地址，没有可显示的图片时交给页面显示昵称首字 */
    public static String display(byte[] bytes) {
        String prefix = imagePrefix(bytes, false, Integer.MAX_VALUE);
        if (prefix.isEmpty()) {
            return "";
        }
        return prefix + Base64.getEncoder().encodeToString(bytes);
    }

    /** 验证旧版接口收到的原图内容，复用同一套格式和像素上限 */
    public static boolean validOriginal(byte[] bytes) {
        return !imagePrefix(bytes, true, Integer.MAX_VALUE).isEmpty();
    }
}
