package com.yq.travel.backend.controller.common;

import com.yq.travel.framework.arch.contract.Result;
import com.yq.travel.framework.minio.MinioHelper;
import com.yq.travel.framework.minio.MinioProperties;
import com.yq.travel.framework.util.ImageCompressUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.util.UUID;

/**
 * 文件上传 Controller
 */
@Slf4j
@Tag(name = "00.文件上传")
@RestController
@RequestMapping("/api/v1/files")
@RequiredArgsConstructor
public class FileController {

    private final MinioHelper minioHelper;
    private final MinioProperties minioProperties;

    @Operation(summary = "上传文件")
    @PostMapping
    public Result<FileInfo> upload(
            @Parameter(description = "文件") @RequestParam("file") MultipartFile file,
            @Parameter(description = "存储桶") @RequestParam(value = "bucket", defaultValue = "public") String bucket) {
        try {
            String originalName = file.getOriginalFilename();
            String ext = "";
            if (originalName != null && originalName.contains(".")) {
                ext = originalName.substring(originalName.lastIndexOf("."));
            }
            String objectName = UUID.randomUUID().toString().replace("-", "") + ext;

            // 压缩后再存 MinIO
            byte[] compressed = ImageCompressUtil.compress(file.getBytes(), originalName);
            if (compressed != null) {
                minioHelper.upload(bucket, objectName, new ByteArrayInputStream(compressed));
            } else {
                minioHelper.upload(bucket, objectName, file.getInputStream());
            }

            // 返回可访问的完整URL
            String url = minioProperties.getPublicUrl() + "/" + bucket + "/" + objectName;
            return Result.success(new FileInfo(originalName, url, bucket, objectName));
        } catch (Exception e) {
            log.error("文件上传失败", e);
            return Result.failed("文件上传失败");
        }
    }

    @Operation(summary = "删除文件")
    @DeleteMapping
    public Result<?> delete(@Parameter(description = "文件路径") @RequestParam("filePath") String filePath) {
        try {
            // 从URL中解析 bucket 和 objectName
            // URL格式: http://host:port/bucket/objectName
            String path = filePath;
            if (path.startsWith("http://") || path.startsWith("https://")) {
                path = path.substring(path.indexOf("://") + 3);
                int slashIdx = path.indexOf("/");
                if (slashIdx > 0) {
                    path = path.substring(slashIdx + 1); // bucket/objectName
                }
            }
            if (path.startsWith("/")) {
                path = path.substring(1);
            }
            int firstSlash = path.indexOf("/");
            if (firstSlash > 0) {
                String bucket = path.substring(0, firstSlash);
                String objectName = path.substring(firstSlash + 1);
                minioHelper.removeObject(bucket, objectName);
                log.info("已删除文件: bucket={}, object={}", bucket, objectName);
            }
        } catch (Exception e) {
            log.error("文件删除失败: {}", e.getMessage());
        }
        return Result.success();
    }

    public record FileInfo(String name, String url, String bucket, String objectName) {
    }
}
