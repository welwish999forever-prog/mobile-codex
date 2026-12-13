package dev.mobilecodex.app;

import java.nio.file.*;
import java.security.*;
public class CheckStudio {
    public static void main(String[] args) throws Exception {
        KeyStore ks=KeyStore.getInstance("PKCS12");
        char[] password="testonly".toCharArray();
        ks.load(Files.newInputStream(Paths.get(args[1])),password);
        Files.write(Paths.get(args[2]),OfflinePackage.build(Files.newInputStream(Paths.get(args[0])),
            "dev.welwish.p1234567890abcdef","示例程序","<!doctype html><h1>OK</h1>",
            (PrivateKey)ks.getKey("demo",password),ks.getCertificate("demo").getEncoded()));
    }
}
