package com.yq.travel.framework.utils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

public class AESUtils {

    private static final Logger log = LoggerFactory.getLogger(AESUtils.class);

    public static final String CIPHER_ALGORITHM = "AES/ECB/PKCS7Padding";

    /**
     * 解密(适用于公众号退款解�?
     */
    public static String decrypt(String data, String key) {
        try {
            SecretKeySpec keySpec = new SecretKeySpec(key.getBytes(), "AES"); // 生成加密解密需要的Key
            Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, keySpec);
            return new String(cipher.doFinal(Base64Util.decode(data)));
        } catch (Exception e) {
            log.error(e.getMessage(), e);
            return null;
        }
    }
}
