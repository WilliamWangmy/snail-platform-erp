package com.snail.erp.common.infrastructure.file.verify;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

/**
 * 文件类型与魔数校验：按扩展名对照白名单 Media Type，并按前 32 字节魔数及图片解码结果校验真实内容。
 * 仅为纯工具类，不访问存储与数据库。
 */
public final class MagicTypeDetector {

    /** 支持的扩展名到允许 Media Type 的对照表；扩展名必须同时在配置白名单与本草中才可上传。 */
    private static final Map<String, Set<String>> EXTENSION_TYPES;

    /** 需要图片解码校验的扩展名。 */
    private static final Set<String> IMAGE_EXTENSIONS = Set.of("png", "jpg", "jpeg", "gif", "webp", "bmp");

    /** OLE2 复合文档魔数（xls/doc/ppt）。 */
    private static final byte[] OLE2_MAGIC = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0,
            (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};

    static {
        Map<String, Set<String>> types = new LinkedHashMap<>();
        types.put("pdf", Set.of("application/pdf"));
        types.put("png", Set.of("image/png"));
        types.put("jpg", Set.of("image/jpeg"));
        types.put("jpeg", Set.of("image/jpeg"));
        types.put("gif", Set.of("image/gif"));
        types.put("webp", Set.of("image/webp"));
        types.put("bmp", Set.of("image/bmp", "image/x-ms-bmp"));
        types.put("txt", Set.of("text/plain"));
        types.put("csv", Set.of("text/csv", "application/csv", "text/plain"));
        types.put("xlsx", Set.of("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        types.put("xls", Set.of("application/vnd.ms-excel"));
        types.put("docx", Set.of("application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
        types.put("doc", Set.of("application/msword"));
        types.put("pptx", Set.of("application/vnd.openxmlformats-officedocument.presentationml.presentation"));
        types.put("ppt", Set.of("application/vnd.ms-powerpoint"));
        types.put("zip", Set.of("application/zip", "application/x-zip-compressed"));
        EXTENSION_TYPES = Map.copyOf(types);
    }

    /** 纯工具类禁止实例化。 */
    private MagicTypeDetector() {
    }

    /**
     * 从文件名提取规范化小写扩展名。
     *
     * @param fileName 文件名
     * @return 扩展名；无扩展名或含非法字符时返回 null
     */
    public static String normalizeExtension(String fileName) {
        if (fileName == null) {
            return null;
        }
        String name = fileName.trim();
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot >= name.length() - 1) {
            return null;
        }
        String extension = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        // 扩展名仅允许字母数字且不超过 16 位，避免控制字符与超长值写入元数据
        return extension.matches("[a-z0-9]{1,16}") ? extension : null;
    }

    /**
     * 规范化声明的 Media Type：去参数、去空白、转小写。
     *
     * @param contentType 声明值
     * @return 规范化结果；空值返回 null
     */
    public static String normalizeContentType(String contentType) {
        if (contentType == null) {
            return null;
        }
        int semicolon = contentType.indexOf(';');
        String base = (semicolon >= 0 ? contentType.substring(0, semicolon) : contentType)
                .trim().toLowerCase(Locale.ROOT);
        return base.isEmpty() ? null : base;
    }

    /**
     * 判断扩展名是否同时受内置类型表与配置白名单允许。
     *
     * @param extension 规范化扩展名
     * @param allowedExtensions 配置允许的扩展名
     * @return 是否允许
     */
    public static boolean isExtensionAllowed(String extension, List<String> allowedExtensions) {
        if (extension == null || allowedExtensions == null || !EXTENSION_TYPES.containsKey(extension)) {
            return false;
        }
        for (String allowed : allowedExtensions) {
            if (allowed != null && allowed.trim().toLowerCase(Locale.ROOT).equals(extension)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断规范化 Media Type 是否与扩展名白名单一致。
     *
     * @param extension 规范化扩展名
     * @param normalizedContentType 规范化 Media Type
     * @return 是否一致
     */
    public static boolean isContentTypeAllowed(String extension, String normalizedContentType) {
        Set<String> allowed = EXTENSION_TYPES.get(extension);
        return allowed != null && normalizedContentType != null && allowed.contains(normalizedContentType);
    }

    /**
     * 是否需要进行图片解码校验的扩展名。
     *
     * @param extension 规范化扩展名
     * @return 是否图片
     */
    public static boolean isImage(String extension) {
        return extension != null && IMAGE_EXTENSIONS.contains(extension);
    }

    /**
     * 校验对象前缀字节是否符合扩展名对应的文件魔数。
     *
     * @param extension 规范化扩展名
     * @param prefix 对象头部字节（最多前 32 字节）
     * @return 是否匹配
     */
    public static boolean matchesMagic(String extension, byte[] prefix) {
        if (extension == null || prefix == null || prefix.length == 0) {
            return false;
        }
        switch (extension) {
            case "pdf":
                return startsWith(prefix, new byte[] {'%', 'P', 'D', 'F', '-'});
            case "png":
                return startsWith(prefix, new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
            case "jpg":
            case "jpeg":
                return startsWith(prefix, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
            case "gif":
                return startsWith(prefix, "GIF87a".getBytes(StandardCharsets.US_ASCII))
                        || startsWith(prefix, "GIF89a".getBytes(StandardCharsets.US_ASCII));
            case "webp":
                return matchesAscii(prefix, 0, "RIFF") && matchesAscii(prefix, 8, "WEBP");
            case "bmp":
                return startsWith(prefix, new byte[] {'B', 'M'});
            case "zip":
            case "xlsx":
            case "docx":
            case "pptx":
                // ZIP 与 OOXML 容器均以 PK 标识开头
                return prefix.length >= 2 && prefix[0] == 'P' && prefix[1] == 'K';
            case "xls":
            case "doc":
            case "ppt":
                return startsWith(prefix, OLE2_MAGIC);
            case "txt":
            case "csv":
                // 文本允许任意编码，但不得包含 NUL 二进制字节
                for (byte value : prefix) {
                    if (value == 0) {
                        return false;
                    }
                }
                return true;
            default:
                return false;
        }
    }

    /**
     * 校验图片可完整解码且像素数不超过上限。
     * WEBP 在 JDK 无内置 ImageIO 解码器，改为解析 VP8/VP8L/VP8X 头获取尺寸并校验像素上限。
     *
     * @param extension 规范化扩展名
     * @param content 完整图片字节
     * @param maxPixels 最大像素数
     * @return 是否有效
     */
    public static boolean isValidImage(String extension, byte[] content, long maxPixels) {
        if (extension == null || content == null || content.length == 0 || maxPixels <= 0) {
            return false;
        }
        if ("webp".equals(extension)) {
            return isValidWebp(content, maxPixels);
        }
        if (!IMAGE_EXTENSIONS.contains(extension)) {
            return false;
        }
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return false;
            }
            ImageReader reader = readers.next();
            try {
                // 先读头部尺寸，避免超大像素图片在完整解码时分配巨额内存
                reader.setInput(input, false, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || (long) width * height > maxPixels) {
                    return false;
                }
                // 实际解码整图，拒绝截断或损坏的图片
                BufferedImage image = reader.read(0);
                return image != null && image.getWidth() == width && image.getHeight() == height;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }

    /**
     * 解析 WEBP 头部尺寸并校验像素上限。
     *
     * @param content 完整 WEBP 字节
     * @param maxPixels 最大像素数
     * @return 头部有效且像素不超限
     */
    private static boolean isValidWebp(byte[] content, long maxPixels) {
        if (content.length < 25 || !matchesAscii(content, 0, "RIFF") || !matchesAscii(content, 8, "WEBP")) {
            return false;
        }
        String chunk = new String(content, 12, 4, StandardCharsets.US_ASCII);
        long width;
        long height;
        switch (chunk) {
            case "VP8X":
                if (content.length < 30) {
                    return false;
                }
                width = 1L + (content[24] & 0xFFL) + ((content[25] & 0xFFL) << 8) + ((content[26] & 0xFFL) << 16);
                height = 1L + (content[27] & 0xFFL) + ((content[28] & 0xFFL) << 8) + ((content[29] & 0xFFL) << 16);
                break;
            case "VP8 ":
                if (content.length < 30 || (content[23] & 0xFF) != 0x9D
                        || (content[24] & 0xFF) != 0x01 || (content[25] & 0xFF) != 0x2A) {
                    return false;
                }
                width = ((content[26] & 0xFFL) | ((content[27] & 0xFFL) << 8)) & 0x3FFFL;
                height = ((content[28] & 0xFFL) | ((content[29] & 0xFFL) << 8)) & 0x3FFFL;
                break;
            case "VP8L":
                if ((content[20] & 0xFF) != 0x2F) {
                    return false;
                }
                long bits = (content[21] & 0xFFL) | ((content[22] & 0xFFL) << 8)
                        | ((content[23] & 0xFFL) << 16) | ((content[24] & 0xFFL) << 24);
                width = (bits & 0x3FFFL) + 1;
                height = ((bits >> 14) & 0x3FFFL) + 1;
                break;
            default:
                return false;
        }
        return width > 0 && height > 0 && width * height <= maxPixels;
    }

    /**
     * 判断字节数组是否以指定前缀开头。
     *
     * @param data 数据
     * @param prefix 前缀
     * @return 是否匹配
     */
    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * 判断指定偏移处是否为 ASCII 文本。
     *
     * @param data 数据
     * @param offset 起始偏移
     * @param ascii ASCII 文本
     * @return 是否匹配
     */
    private static boolean matchesAscii(byte[] data, int offset, String ascii) {
        if (offset < 0 || data.length < offset + ascii.length()) {
            return false;
        }
        for (int i = 0; i < ascii.length(); i++) {
            if (data[offset + i] != (byte) ascii.charAt(i)) {
                return false;
            }
        }
        return true;
    }
}
