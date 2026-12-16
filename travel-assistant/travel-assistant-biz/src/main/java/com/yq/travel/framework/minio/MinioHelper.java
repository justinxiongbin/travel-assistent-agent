package com.yq.travel.framework.minio;

import io.minio.*;
import io.minio.errors.*;
import io.minio.http.Method;
import io.minio.messages.DeleteError;
import io.minio.messages.DeleteObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedList;
import java.util.List;

/**
 * 公网版本
 */
@Component
@ConditionalOnBean(MinioClient.class)
@Slf4j
public class MinioHelper {

    private final MinioClient minioClient;

    public MinioHelper(MinioClient minioClient) {
        this.minioClient = minioClient;
    }

    public void upload(String bucketName, String objectName, InputStream inputStream) {
        try {
            if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucketName).build())) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build());
                String policy = "{\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\",\"Principal\":{\"AWS\":[\"*\"]},\"Action\":[\"s3:GetObject\"],\"Resource\":[\"arn:aws:s3:::" + bucketName + "/*\"]}]}";
                minioClient.setBucketPolicy(SetBucketPolicyArgs.builder().bucket(bucketName).config(policy).build());
                log.info("已自动创建Bucket【{}】并设为公共读", bucketName);
            }
            minioClient.putObject(PutObjectArgs.builder().bucket(bucketName).object(objectName)
                    .stream(inputStream, inputStream.available(), -1).build());
            log.info("文件【{}】已上传至Bucket【{}】", objectName, bucketName);
        } catch (ErrorResponseException | InsufficientDataException | InternalException | InvalidKeyException
                 | InvalidResponseException | IOException | NoSuchAlgorithmException | ServerException
                 | XmlParserException e) {
            log.error("upload文件 异常:" + e.getMessage(), e);
        }
    }

    /**
     * 文件上传
     *
     * @param bucketName 桶名
     * @param objectName 要存储到minio后的文件名，带后缀,例如xxxxx.png
     * @param fileName   上传的源文件完整磁盘路径
     * @return
     */
    public void upload(String bucketName, String objectName, String fileName) {
        try {
            if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucketName).build())) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build());
                String policy = "{\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\",\"Principal\":{\"AWS\":[\"*\"]},\"Action\":[\"s3:GetObject\"],\"Resource\":[\"arn:aws:s3:::" + bucketName + "/*\"]}]}";
                minioClient.setBucketPolicy(SetBucketPolicyArgs.builder().bucket(bucketName).config(policy).build());
                log.info("已自动创建Bucket【{}】并设为公共读", bucketName);
            }
            minioClient.uploadObject(
                    UploadObjectArgs.builder()
                            .bucket(bucketName)
                            .object(objectName)
                            .filename(fileName)
                            .build());
            log.info("文件【{}】已上传至Bucket【{}】", fileName, bucketName);
        } catch (ErrorResponseException | InsufficientDataException | InternalException | InvalidKeyException |
                 InvalidResponseException | IOException | NoSuchAlgorithmException | ServerException |
                 XmlParserException e) {
            log.error("upload文件 异常:" + e.getMessage(), e);
        }
    }


    /**
     * 获取文件链接（可下载的）
     *
     * @param bucketName 桶名
     * @param objectName 要存储到minio后的文件名，带后缀,例如xxxxx.png
     * @param expiry     访问链接有效秒数
     * @return
     */
    public String getUrlDownLoad(String bucketName, String objectName, int expiry) {
        try {
            return minioClient.getPresignedObjectUrl(
                    GetPresignedObjectUrlArgs.builder()
                            .method(Method.GET)
                            .bucket(bucketName)
                            .object(objectName)
                            .expiry(expiry)
                            .build());
        } catch (ErrorResponseException | InsufficientDataException | InternalException | InvalidResponseException |
                 InvalidKeyException | IOException | NoSuchAlgorithmException | XmlParserException |
                 ServerException e) {
            log.error("getPresignedObjectUrl 异常:" + e.getMessage(), e);
        }
        return "";
    }

    /**
     * 获取文件链接（可删除的）
     *
     * @param bucketName 桶名
     * @param objectName 要存储到minio后的文件名，带后缀,例如xxxxx.png
     * @param expiry     访问链接有效秒数
     * @return
     */
    public String getUrl(String bucketName, String objectName, int expiry) {
        try {
            return minioClient.getPresignedObjectUrl(
                    GetPresignedObjectUrlArgs.builder()
                            .method(Method.DELETE)
                            .bucket(bucketName)
                            .object(objectName)
                            .expiry(60 * 60 * 24 * 90)
                            .build());
        } catch (ErrorResponseException | InsufficientDataException | InternalException | InvalidResponseException |
                 InvalidKeyException | IOException | NoSuchAlgorithmException | XmlParserException |
                 ServerException e) {
            log.error("getPresignedObjectUrl 异常:" + e.getMessage(), e);
        }
        return "";
    }

    /**
     * 下载文件到本地文件目�?
     *
     * @param bucketName 桶名
     * @param objectName 要存储到minio后的文件名，带后缀,例如xxxxx.png
     * @param fileName   本地全限定文件路�?
     * @return
     */
    public void downloadObject(String bucketName, String objectName, String fileName) {
        try {
            minioClient.downloadObject(
                    DownloadObjectArgs.builder()
                            .bucket(bucketName)
                            .object(objectName)
                            .filename(fileName)
                            .build());
        } catch (ErrorResponseException | InsufficientDataException | InternalException | InvalidResponseException |
                 InvalidKeyException | IOException | NoSuchAlgorithmException | XmlParserException |
                 ServerException e) {
            log.error("downloadObject 异常:" + e.getMessage(), e);
        }
    }

    public InputStream getObject(String bucketName, String objectName) {
        try {
            return minioClient.getObject(GetObjectArgs.builder().bucket(bucketName).object(objectName).build());
        } catch (ErrorResponseException | InsufficientDataException | InternalException | InvalidResponseException |
                 InvalidKeyException | IOException | NoSuchAlgorithmException | XmlParserException |
                 ServerException e) {
            log.error("downloadObject 异常:" + e.getMessage(), e);
        }
        return null;
    }

    /**
     * 删除文件
     *
     * @param bucketName
     * @param objectName
     */
    public boolean removeObject(String bucketName, String objectName) {
        try {
            minioClient.removeObject(RemoveObjectArgs.builder().bucket(bucketName).object(objectName).build());
            log.info("已删除文件: bucket={}, object={}", bucketName, objectName);
            return true;
        } catch (Exception e) {
            log.error("removeObject 异常: bucket={}, object={}, error={}", bucketName, objectName, e.getMessage());
            return false;
        }
    }

    /**
     * 批量删除文件
     *
     * @param bucketName
     * @param objectNames
     */
    private void removeObjects(String bucketName, String... objectNames) {
        try {
            List<DeleteObject> objects = new LinkedList<>();
            for (String objectName : objectNames) {
                objects.add(new DeleteObject(objectName));
            }
            Iterable<Result<DeleteError>> results =
                    minioClient.removeObjects(RemoveObjectsArgs.builder().bucket(bucketName).objects(objects).build());
            for (Result<DeleteError> result : results) {
                DeleteError error = result.get();
                log.debug(error.toString());
            }
        } catch (ErrorResponseException | InsufficientDataException | InternalException | InvalidResponseException |
                 InvalidKeyException | IOException | NoSuchAlgorithmException | XmlParserException |
                 ServerException e) {
            log.error("removeObject 异常:" + e.getMessage(), e);
        }
    }
}
