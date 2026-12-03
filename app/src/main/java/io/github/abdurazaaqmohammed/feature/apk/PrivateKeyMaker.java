package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import android.content.SharedPreferences;
import android.sun.security.x509.AlgorithmId;
import android.sun.security.x509.CertificateAlgorithmId;
import android.sun.security.x509.CertificateIssuerName;
import android.sun.security.x509.CertificateSerialNumber;
import android.sun.security.x509.CertificateSubjectName;
import android.sun.security.x509.CertificateValidity;
import android.sun.security.x509.CertificateVersion;
import android.sun.security.x509.CertificateX509Key;
import android.sun.security.x509.X500Name;
import android.sun.security.x509.X509CertImpl;
import android.sun.security.x509.X509CertInfo;
import android.util.Base64;

import androidx.preference.PreferenceManager;

import java.io.File;
import java.io.FileOutputStream;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Date;

/**
 * Creates a private signing key that exists only on this device: RSA 3072, valid for 30 years,
 * stored as a pk8 + x509.pem pair in the app's private folder, then selected as the signing key.
 */
public final class PrivateKeyMaker {
    private PrivateKeyMaker() {}

    public static final String NAME = "mp-device-key";

    public static File pk8File(Context c) {
        return new File(new File(c.getFilesDir(), "keys"), NAME + ".pk8");
    }

    public static boolean isActive(Context c) {
        String p = PreferenceManager.getDefaultSharedPreferences(c).getString("keyPath", "");
        return p != null && p.equals(pk8File(c).getPath()) && pk8File(c).exists();
    }

    public static boolean usesBundled(Context c) {
        String p = PreferenceManager.getDefaultSharedPreferences(c).getString("keyPath", "");
        return p != null && p.endsWith("debug.keystore");
    }

    public static void create(Context c) throws Exception {
        File pk8 = pk8File(c);
        File dir = pk8.getParentFile();
        if (!dir.exists() && !dir.mkdirs()) throw new java.io.IOException("keys dir");
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(3072, new SecureRandom());
        KeyPair kp = gen.generateKeyPair();
        X500Name name = new X500Name("CN=MP Manager device key, O=MP Manager");
        Date from = new Date();
        Date to = new Date(from.getTime() + 30L * 365 * 24 * 3600 * 1000);
        X509CertInfo info = new X509CertInfo();
        info.set("version", new CertificateVersion(2));
        info.set("serialNumber", new CertificateSerialNumber(new SecureRandom().nextInt() & Integer.MAX_VALUE));
        info.set("algorithmID", new CertificateAlgorithmId(AlgorithmId.get("SHA256withRSA")));
        info.set("subject", new CertificateSubjectName(name));
        info.set("key", new CertificateX509Key(kp.getPublic()));
        info.set("validity", new CertificateValidity(from, to));
        info.set("issuer", new CertificateIssuerName(name));
        X509CertImpl cert = new X509CertImpl(info);
        cert.sign(kp.getPrivate(), "SHA256withRSA");
        File pem = new File(dir, NAME + ".x509.pem");
        try (FileOutputStream o = new FileOutputStream(pk8)) { o.write(kp.getPrivate().getEncoded()); }
        String b64 = Base64.encodeToString(((X509Certificate) cert).getEncoded(), Base64.DEFAULT);
        try (FileOutputStream o = new FileOutputStream(pem)) {
            o.write(("-----BEGIN CERTIFICATE-----\n" + b64 + "-----END CERTIFICATE-----\n").getBytes("UTF-8"));
        }
        SharedPreferences.Editor e = PreferenceManager.getDefaultSharedPreferences(c).edit();
        e.putString("keyPath", pk8.getPath()).remove("keyPass").remove("useBiometrics").putBoolean("save_password", false).apply();
    }

    /** The old shared key bundled with the app, kept for APKs that were signed with it. */
    public static void useBundled(Context c) {
        try {
            String p = io.github.abdurazaaqmohammed.util.io.FileUtils.getDebugKeystore(c).getPath();
            PreferenceManager.getDefaultSharedPreferences(c).edit()
                    .putString("keyPath", p).remove("keyPass").remove("useBiometrics").putBoolean("save_password", false).apply();
        } catch (java.io.IOException ignored) {
        }
    }

    /**
     * Makes the per-device key the default when the user never picked a key. A key the user chose
     * (imported, or the old bundled one) is left alone.
     */
    public static synchronized void ensureDefault(Context c) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(c);
        String p = prefs.getString("keyPath", "");
        boolean staleOwnKey = p != null && p.contains("/keys/" + NAME) && !new File(p).exists();
        if (p != null && !p.isEmpty() && !staleOwnKey) return;
        try {
            if (!pk8File(c).exists() || !new File(pk8File(c).getParentFile(), NAME + ".x509.pem").exists()) create(c);
            else prefs.edit().putString("keyPath", pk8File(c).getPath()).apply();
        } catch (Exception ignored) {
            // SignWrapper falls back to the bundled key if this fails.
        }
    }
}
