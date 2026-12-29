package com.thorgarage.launcher;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Keeps the itch.io key encrypted with a key that never leaves this device's secure storage. */
final class Vault {
    private static final String ALIAS = "itch";
    private Vault() {}

    private static SecretKey secret() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        SecretKey k = (SecretKey) ks.getKey(ALIAS, null);
        if (k != null) return k;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }

    static void save(SharedPreferences p, String value) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, secret());
        p.edit().putString("itch.iv", Base64.encodeToString(c.getIV(), Base64.NO_WRAP))
            .putString("itch.key", Base64.encodeToString(c.doFinal(value.getBytes("UTF-8")), Base64.NO_WRAP)).apply();
    }

    static String load(SharedPreferences p) {
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, secret(), new GCMParameterSpec(128, Base64.decode(p.getString("itch.iv", ""), Base64.NO_WRAP)));
            return new String(c.doFinal(Base64.decode(p.getString("itch.key", ""), Base64.NO_WRAP)), "UTF-8");
        } catch (Exception e) { return ""; }
    }
}
