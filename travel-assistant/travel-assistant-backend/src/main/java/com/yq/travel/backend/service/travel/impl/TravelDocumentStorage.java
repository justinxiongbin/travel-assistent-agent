package com.yq.travel.backend.service.travel.impl;

import com.yq.travel.entity.domain.travel.TravelDocumentDO;
import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.framework.exception.BusinessException;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.errors.ErrorResponseException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** 复用项目的 MinIO 客户端，不通过通用上传入口自动开放桶的公共读取权限。 */
@Slf4j
@Component
class TravelDocumentStorage {

    private static final String BUCKET = "travel-documents";
    private static final long MAX_BYTES = 20L * 1024 * 1024;
    private static final Set<String> FORMATS = Set.of("txt", "md", "pdf");

    private final MinioClient minioClient;

    TravelDocumentStorage(Optional<MinioClient> client) {
        this.minioClient = client.orElse(null);
    }

    /** 按数据库登记的对象键读取原件，下载和索引均不向管理员暴露 MinIO 凭据。 */
    byte[] read(String key) {
        if (minioClient == null) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "未启用文档存储，请先配置 MinIO");
        }
        try (var contents = minioClient.getObject(GetObjectArgs.builder().bucket(BUCKET).object(key).build())) {
            byte[] body = contents.readNBytes((int) MAX_BYTES + 1);
            if (body.length == 0 || body.length > MAX_BYTES) {
                throw TravelIndexSupport.invalid("文件为空或超过 20 MB");
            }
            return body;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("读取攻略原件失败：{}", ex.getClass().getSimpleName());
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "无法读取攻略原件，请检查文件存储");
        }
    }

    TravelDocumentDO upload(MultipartFile file) {
        if (minioClient == null) {
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "未启用文档存储，请先配置 MinIO");
        }
        if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw TravelIndexSupport.invalid("上传文件不能为空且不能超过 20 MB");
        }
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank() || name.length() > 255 || name.contains("/")
                || name.contains("\\") || name.chars().anyMatch(Character::isISOControl)) {
            throw TravelIndexSupport.invalid("文件名无效或超过 255 个字符");
        }
        int suffix = name.lastIndexOf('.');
        String type = suffix > 0 ? name.substring(suffix + 1).toLowerCase(Locale.ROOT) : "";
        if (!FORMATS.contains(type)) {
            throw TravelIndexSupport.invalid("仅允许 TXT、Markdown（.md）或文本型 PDF 文件");
        }
        String objectKey = UUID.randomUUID() + "." + type;
        try (BufferedInputStream stream = new BufferedInputStream(file.getInputStream())) {
            checkHeader(stream, type);
            ensureBucket();
            // 文件名由服务端生成。数据库登记失败时只补偿本次上传，不删既有资料。
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        removeUpload(objectKey);
                    }
                }
            });
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(BUCKET).object(objectKey).stream(stream, file.getSize(), -1)
                    .contentType("pdf".equals(type) ? "application/pdf" : "text/plain").build());
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("攻略文档上传失败：{}", ex.getClass().getSimpleName());
            throw new BusinessException(ResultCode.SYSTEM_ERROR, "攻略文档上传失败，请稍后重试");
        }
        TravelDocumentDO document = new TravelDocumentDO();
        document.setFileName(name);
        document.setFileType(type);
        document.setObjectKey(objectKey);
        return document;
    }

    private void ensureBucket() throws Exception {
        if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build())) {
            try {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(BUCKET).build());
            } catch (ErrorResponseException ex) {
                if (!"BucketAlreadyOwnedByYou".equals(ex.errorResponse().code())) {
                    throw ex;
                }
            }
        }
    }

    // 只做文件头初筛。PDF 是否含可提取文本，由后续解析阶段判断。
    private static void checkHeader(BufferedInputStream stream, String type) throws IOException {
        stream.mark(1024);
        byte[] header = stream.readNBytes(512);
        stream.reset();
        boolean pdf = new String(header, StandardCharsets.ISO_8859_1).startsWith("%PDF-");
        if (pdf != "pdf".equals(type)) {
            throw TravelIndexSupport.invalid("文件内容与扩展名不符");
        }
        if (!pdf) {
            for (byte b : header) {
                if (b == 0) {
                    throw TravelIndexSupport.invalid("请上传纯文本文件");
                }
            }
        }
    }

    private void removeUpload(String key) {
        try {
            minioClient.removeObject(RemoveObjectArgs.builder().bucket(BUCKET).object(key).build());
        } catch (Exception ex) {
            log.warn("待清理的未登记文档：{}，失败类型：{}", key, ex.getClass().getSimpleName());
        }
    }
}
