package com.example.bookshare.web.controller;

import com.example.bookshare.common.Result;
import com.example.bookshare.service.FileService;
import com.example.bookshare.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 封面上传接口。发布/编辑页走表单直传；此接口供后续 Ajax 场景（如头像）复用。
 */
@RestController
@RequiredArgsConstructor
public class FileController {

    private final FileService fileService;

    @PostMapping("/upload/book")
    @ResponseBody
    public Result<String> uploadBookCover(@RequestParam("file") MultipartFile file) {
        String path = fileService.storeBookCover(file, SecurityUtils.userId());
        return Result.success(path);
    }
}
