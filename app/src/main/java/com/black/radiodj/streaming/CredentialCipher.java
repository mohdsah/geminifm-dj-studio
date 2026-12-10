package com.black.radiodj.streaming;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Enkripsi password pelayan menggunakan AES-GCM dengan kunci dalam Android Keystore.
 * Kunci tidak boleh dieksport. Format tersimpan: base64(iv) + ":" + base64(ciphertext).
 */
public final class CredentialCipher {

    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String ALIAS = "black_radio_server_credentials";
    private static final String TRANSFORM = "AES/GCM/NoPadding";
    private static final int TAG_BITS = 128;

    private CredentialCipher() {
    }

    private static SecretKey key() throws GeneralSecurityException, IOException {
        KeyStore ks = KeyStore.getInstance(KEYSTORE);
        ks.load(null);
        if (!ks.containsAlias(ALIAS)) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
            generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build());
            return generator.generateKey();
        }
        return (SecretKey) ks.getKey(ALIAS, null);
    }

    public static String encrypt(String plain) throws GeneralSecurityException, IOException {
        if (plain == null || plain.isEmpty()) {
            return "";
        }
        Cipher cipher = Cipher.getInstance(TRANSFORM);
        cipher.init(Cipher.ENCRYPT_MODE, key());
        byte[] ciphertext = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(cipher.getIV())
                + ":" + Base64.getEncoder().encodeToString(ciphertext);
    }

    public static String decrypt(String stored) throws GeneralSecurityException, IOException {
        if (stored == null || stored.isEmpty()) {
            return "";
        }
        int sep = stored.indexOf(':');
        if (sep <= 0) {
            throw new IOException("Format kredensial tidak sah");
        }
        byte[] iv = Base64.getDecoder().decode(stored.substring(0, sep));
        byte[] ciphertext = Base64.getDecoder().decode(stored.substring(sep + 1));
        Cipher cipher = Cipher.getInstance(TRANSFORM);
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, iv));
        return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
    }
}
