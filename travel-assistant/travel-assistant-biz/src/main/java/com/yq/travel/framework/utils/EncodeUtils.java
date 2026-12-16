package com.yq.travel.framework.utils;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.security.MessageDigest;

public class EncodeUtils {

    private static final String DefaultCharset = "utf-8";

    private EncodeUtils() {
    }

    public static String getMd5Code(String content, String key) throws Exception {
        if (null == content) {
            return null;
        }
        if (null == key) {
            key = "";
        }
        String toMd5str = content + key;
        MessageDigest md = MessageDigest.getInstance("MD5");
        md.update(toMd5str.getBytes(DefaultCharset));
        StringBuilder buf = new StringBuilder();
        for (byte b : md.digest()) {
            buf.append(String.format("%02x", b & 0xff));
        }
        return buf.toString();
    }

    public static String getSha1Code(String content) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-1");
        digest.update(content.getBytes(DefaultCharset));
        StringBuilder builder = new StringBuilder();

        for (byte b : digest.digest()) {
            String shaHex = Integer.toHexString(b & 0xFF);
            if (shaHex.length() < 2) {
                builder.append(0);
            }
            builder.append(shaHex);
        }
        return builder.toString();
    }

    /**
     * char array 转byte array
     *
     * @param chars
     * @return
     */
    public static byte[] getBytes(char[] chars, String charsetName) {
        Charset charset = Charset.forName(charsetName);
        CharBuffer charBuffer = CharBuffer.allocate(chars.length);
        charBuffer.put(chars);
        charBuffer.flip();
        ByteBuffer byteBuffer = charset.encode(charBuffer);
        return byteBuffer.array();
    }

    /**
     * byte array 转char array
     *
     * @param bytes
     * @return
     */
    public static char[] getChars(byte[] bytes, String charsetName) {
        Charset charset = Charset.forName(charsetName);
        ByteBuffer byteBuffer = ByteBuffer.allocate(bytes.length);
        byteBuffer.put(bytes);
        byteBuffer.flip();
        CharBuffer charBuffer = charset.decode(byteBuffer);
        return charBuffer.array();
    }

}
