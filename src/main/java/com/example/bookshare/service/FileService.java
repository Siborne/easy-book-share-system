package com.example.bookshare.service;

import org.springframework.web.multipart.MultipartFile;

/**
 * 文件业务契约：校验并保存上传文件。
 */
public interface FileService {

    /**
     * 保存图书封面，完成非空、大小、扩展名与魔数校验。
     *
     * @param file   上传文件
     * @param userId 上传者主键
     * @return 可直接访问的相对路径，如 {@code /upload/book/xxx.jpg}
     */
    String storeBookCover(MultipartFile file, Long userId);
}
