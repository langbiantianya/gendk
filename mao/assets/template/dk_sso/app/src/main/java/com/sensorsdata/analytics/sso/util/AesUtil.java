package com.sensorsdata.analytics.sso.util;

import org.apache.commons.codec.binary.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

public class AesUtil {

    private static final String AES_KEY = "sensorsdata_key!";   // 16 字节，AES-128

    /**
     * AES/ECB/PKCS5Padding 加密，结果 Base64Url 编码（适合作 URL 参数）
     */
    public static String encrypt(String data) throws Exception {
        SecretKeySpec secretKey = new SecretKeySpec(AES_KEY.getBytes(StandardCharsets.UTF_8), "AES");
        Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
        cipher.init(Cipher.ENCRYPT_MODE, secretKey);
        byte[] encrypted = cipher.doFinal(data.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeBase64URLSafeString(encrypted);
    }

    /**
     * AES/ECB/PKCS5Padding 解密
     */
    public static String decrypt(String data) throws Exception {
        SecretKeySpec secretKey = new SecretKeySpec(AES_KEY.getBytes(StandardCharsets.UTF_8), "AES");
        Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
        cipher.init(Cipher.DECRYPT_MODE, secretKey);
        byte[] decoded = Base64.decodeBase64(data);
        return new String(cipher.doFinal(decoded), StandardCharsets.UTF_8);
    }
}
