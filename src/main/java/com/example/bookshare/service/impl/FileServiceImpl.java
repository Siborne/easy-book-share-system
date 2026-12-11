package com.example.bookshare.service.impl;

import cn.hutool.core.util.IdUtil;
import com.example.bookshare.common.BizException;
import com.example.bookshare.model.entity.UploadFile;
import com.example.bookshare.mapper.UploadFileMapper;
import com.example.bookshare.util.FileUtils;
import com.example.bookshare.service.FileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/**
 * 本地文件存储。六道校验：非空、大小、扩展名、MIME、魔数、UUID 重命名（NFR-S4）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileServiceImpl implements FileService {

    private final UploadFileMapper uploadFileMapper;

    @Value("${upload.dir}")
    private String uploadDir;

    @Value("${upload.url-prefix}")
    private String urlPrefix;

    @Value("${upload.allow-ext}")
    private String allowExt;

    @Value("${upload.max-size}")
    private long maxSize;

    public String storeBookCover(MultipartFile file, Long userId) {
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择封面图片");
        }
        if (file.getSize() > maxSize) {
            throw new BizException("图片不能超过 5MB");
        }
        String ext = FileUtils.extOf(file.getOriginalFilename());
        List<String> allowed = Arrays.asList(allowExt.split(","));
        if (!allowed.contains(ext)) {
            throw new BizException("仅支持 jpg/jpeg/png 格式");
        }
        if (!FileUtils.isAllowedImage(file)) {
            throw new BizException("文件内容不是有效图片");
        }

        String storeName = IdUtil.fastSimpleUUID() + "." + ext;
        File dir = new File(uploadDir);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new BizException("上传目录创建失败");
        }
        File dest = new File(dir, storeName);
        try {
            file.transferTo(dest);
        } catch (IOException e) {
            log.error("保存上传文件失败", e);
            throw new BizException("保存文件失败，请重试");
        }

        String path = urlPrefix + storeName;
        UploadFile record = new UploadFile();
        record.setUserId(userId);
        record.setBizType("BOOK_COVER");
        record.setOriginalName(file.getOriginalFilename());
        record.setStoreName(storeName);
        record.setPath(path);
        record.setSize(file.getSize());
        record.setMime(file.getContentType());
        uploadFileMapper.insert(record);
        return path;
    }
}
