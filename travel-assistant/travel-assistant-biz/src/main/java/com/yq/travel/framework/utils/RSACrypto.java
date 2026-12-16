package com.yq.travel.framework.utils;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.*;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;

public class RSACrypto {


    public static String createSign(String content, String key) {
        try {
            // 读取私钥文件
//            String keyString = new String(readPrivateKeyFile(privateKeyFilePath));
            String privateKeyPEM = key
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replaceAll("\\s+", "");
            String base64Key = privateKeyPEM.replaceAll("[^a-zA-Z0-9/+=]", "");
            // 构建PKCS8EncodedKeySpec对象
            PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64Key));
            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            PrivateKey privateKey = keyFactory.generatePrivate(keySpec);
            // 创建Signature对象并初始化
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(privateKey);
            // 更新要签名的数据
            signature.update(content.getBytes());
            // 计算签名
            byte[] signedData = signature.sign();
            // 将签名结果转换为Base64字符�?
            return Base64.getEncoder().encodeToString(signedData);
        } catch (NoSuchAlgorithmException | InvalidKeySpecException
                 | SignatureException | InvalidKeyException e) {
            e.printStackTrace();
        }
        return "";
    }

    private static byte[] readPrivateKeyFile(String filePath) throws IOException {
        File file = new File(filePath);
        FileInputStream fis = new FileInputStream(file);
        byte[] data = new byte[(int) file.length()];
        fis.read(data);
        fis.close();
        return data;
    }

}
