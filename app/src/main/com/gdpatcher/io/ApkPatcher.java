package com.gdpatcher.io;

import com.android.apksig.ApkSigner;
import java.io.*;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.zip.*;

public class ApkPatcher {

    private static final String OLD_PLAIN = "www.boomlings.com";
    private static final String OLD_B64 = "aHR0cDovL3d3dy5ib29tbGluZ3MuY29tL2RhdGFiYXNl";

    public interface Progress { void onLog(String msg); }

    public static void patch(File inputApk, File outputApk, String newUrl,
                             InputStream keystoreStream, Progress progress) throws Exception {

        byte[] oldPlain = OLD_PLAIN.getBytes("UTF-8");
        byte[] newPlain = newUrl.getBytes("UTF-8");

        if (newPlain.length > oldPlain.length)
            throw new IllegalArgumentException("URL слишком длинный! Максимум " + oldPlain.length + " байт");

        String newB64Str = Base64.getEncoder().encodeToString(
                ("http://" + newUrl + "/database").getBytes("UTF-8"));
        byte[] oldB64 = OLD_B64.getBytes("UTF-8");
        byte[] newB64 = newB64Str.getBytes("UTF-8");

        if (newB64.length > oldB64.length)
            throw new IllegalArgumentException("Base64 слишком длинный! Максимум " + oldB64.length + " байт");

        progress.onLog("URL: " + newUrl + " (" + newPlain.length + "B)");
        progress.onLog("Base64: " + newB64Str);

        File tmpSo = new File(outputApk.getParentFile(), "libcocos2dcpp.so");
        String soEntryName = null;

        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(inputApk))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                if (e.getName().endsWith("libcocos2dcpp.so")) {
                    soEntryName = e.getName();
                    try (FileOutputStream fos = new FileOutputStream(tmpSo)) {
                        byte[] buf = new byte[8192]; int n;
                        while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                    }
                    break;
                }
            }
        }

        if (soEntryName == null) throw new IOException("libcocos2dcpp.so не найден");

        byte[] data = readAll(tmpSo);
        int countPlain = replaceBytes(data, oldPlain, newPlain);
        int countB64 = replaceBytes(data, oldB64, newB64);

        if (countPlain == 0 && countB64 == 0)
            throw new IOException("Строки сервера не найдены");

        progress.onLog("Заменено: plain=" + countPlain + ", b64=" + countB64);

        try (FileOutputStream fos = new FileOutputStream(tmpSo)) { fos.write(data); }

        File unsigned = new File(outputApk.getParentFile(), "unsigned.apk");
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(inputApk));
             ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(unsigned))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                zos.putNextEntry(new ZipEntry(e.getName()));
                if (e.getName().equals(soEntryName)) {
                    try (FileInputStream fis = new FileInputStream(tmpSo)) {
                        byte[] buf = new byte[8192]; int n;
                        while ((n = fis.read(buf)) > 0) zos.write(buf, 0, n);
                    }
                } else {
                    byte[] buf = new byte[8192]; int n;
                    while ((n = zis.read(buf)) > 0) zos.write(buf, 0, n);
                }
                zos.closeEntry();
            }
        }

        progress.onLog("Подписываю APK...");
        signApk(unsigned, outputApk, keystoreStream);
        progress.onLog("Готово: " + outputApk.getAbsolutePath());

        tmpSo.delete();
        unsigned.delete();
    }

    private static void signApk(File in, File out, InputStream ksStream) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(ksStream, "android".toCharArray());
        String alias = ks.aliases().nextElement();
        PrivateKey key = (PrivateKey) ks.getKey(alias, "android".toCharArray());
        X509Certificate cert = (X509Certificate) ks.getCertificate(alias);

        ApkSigner.SignerConfig config = new ApkSigner.SignerConfig.Builder(
                alias, key, Collections.singletonList(cert)).build();

        new ApkSigner.Builder(Collections.singletonList(config))
                .setInputApk(in)
                .setOutputApk(out)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .build()
                .sign();
    }

    private static int replaceBytes(byte[] data, byte[] oldB, byte[] newB) {
        int count = 0;
        for (int i = 0; i <= data.length - oldB.length; i++) {
            boolean match = true;
            for (int j = 0; j < oldB.length; j++)
                if (data[i+j] != oldB[j]) { match = false; break; }
            if (match) {
                for (int j = 0; j < newB.length; j++) data[i+j] = newB[j];
                for (int j = newB.length; j < oldB.length; j++) data[i+j] = 0x00;
                count++;
                i += oldB.length - 1;
            }
        }
        return count;
    }

    private static byte[] readAll(File f) throws IOException {
        byte[] b = new byte[(int) f.length()];
        try (FileInputStream fis = new FileInputStream(f)) { fis.read(b); }
        return b;
    }
}