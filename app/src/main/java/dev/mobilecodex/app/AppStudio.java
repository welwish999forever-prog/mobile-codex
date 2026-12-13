package dev.mobilecodex.app;

import android.content.Context;
import android.security.keystore.*;
import java.io.*;
import java.security.*;
import java.util.*;

final class AppStudio {
    static File output(Context context, String id) throws IOException {
        if(!id.matches("dev[.]welwish[.]p[0-9a-f]{16}")) throw new IOException("Invalid ID");
        File dir = new File(context.getCacheDir(),"studio");
        if(!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Storage unavailable");
        return new File(dir,id+".apk");
    }
    static synchronized String build(Context context, String scope, String name, String html) throws Exception {
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(scope.getBytes("UTF-8"));
        StringBuilder id=new StringBuilder("dev.welwish.p");
        for(int i=0;i<8;i++)id.append(String.format(Locale.ROOT,"%02x",hash[i]&255));
        String alias="welwish-offline-v1";
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if(!store.containsAlias(alias)){
            KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA","AndroidKeyStore");
            generator.initialize(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
                .setKeySize(2048).setDigests(KeyProperties.DIGEST_SHA256).setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .setCertificateNotAfter(new Date(4102444800000L)).build());
            generator.generateKeyPair();
        }
        File dest=output(context,id.toString());
        try(InputStream template=context.getAssets().open("offline.bin")){
            byte[] apk=OfflinePackage.build(template,id.toString(),name,html,(PrivateKey)store.getKey(alias,null),store.getCertificate(alias).getEncoded());
            File tmp=File.createTempFile("studio",".apk",dest.getParentFile());
            try {
                java.nio.file.Files.write(tmp.toPath(),apk);
                android.content.pm.PackageInfo info=context.getPackageManager().getPackageArchiveInfo(tmp.getAbsolutePath(),android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
                if(info==null||!id.toString().equals(info.packageName)||info.signingInfo==null||
                   !Arrays.equals(info.signingInfo.getApkContentsSigners()[0].toByteArray(),store.getCertificate(alias).getEncoded()))
                    throw new IOException("APK verification failed");
                java.nio.file.Files.move(tmp.toPath(),dest.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } finally { tmp.delete(); }
        }
        return id.toString();
    }
}
