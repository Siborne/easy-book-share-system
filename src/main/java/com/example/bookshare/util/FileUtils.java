package com.example.bookshare.util;

import com.example.bookshare.common.BizException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/**
 * 上传文件校验。仅靠扩展名不足以防绕过，必须叠加魔数校验（NFR-S4）。
 */
public final class FileUtils {

    private FileUtils() {
    }

    public static String extOf(String filename) {
        if (filename == null) {
            return "";
        }
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) {
            return "";
        }
        return filename.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * 通过文件头魔数判断是否为允许的图片类型。
     * JPEG: FF D8 FF　｜　PNG: 89 50 4E 47 0D 0A 1A 0A
     */
    public static boolean isAllowedImage(MultipartFile file) {
        byte[] header = new byte[8];
        try (InputStream in = file.getInputStream()) {
            int read = in.read(header);
            if (read < 3) {
                return false;
            }
        } catch (IOException e) {
            throw new BizException("读取上传文件失败");
        }

        boolean jpeg = (header[0] & 0xFF) == 0xFF
                && (header[1] & 0xFF) == 0xD8
                && (header[2] & 0xFF) == 0xFF;

        boolean png = (header[0] & 0xFF) == 0x89
                && header[1] == 0x50
                && header[2] == 0x4E
                && header[3] == 0x47
                && header[4] == 0x0D
                && header[5] == 0x0A
                && header[6] == 0x1A
                && header[7] == 0x0A;

        return jpeg || png;
    }
}
