package dev.mobilecodex.app;

import java.io.*;
import java.nio.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import static java.nio.charset.StandardCharsets.*;

/** Builds a small, single-dex offline app. APK Signature Scheme v2, RSA/SHA256. */
final class OfflinePackage {
    static byte[] build(InputStream template, String id, String title, String html, PrivateKey key, byte[] cert) throws Exception {
        if (!id.matches("dev[.]welwish[.]p[0-9a-f]{16}") || title.trim().isEmpty() || title.length()>32)
            throw new IOException("Invalid app identity");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        boolean manifest=false, dex=false;
        try (ZipInputStream in = new ZipInputStream(template); ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (ZipEntry e; (e=in.getNextEntry())!=null;) {
                String name=e.getName();
                if (!name.equals("AndroidManifest.xml") && !name.equals("classes.dex")) continue;
                ByteArrayOutputStream buf=new ByteArrayOutputStream();
                byte[] block=new byte[8192];
                for(int n;(n=in.read(block))!=-1;) buf.write(block,0,n);
                byte[] data=buf.toByteArray();
                if (name.equals("AndroidManifest.xml")) {
                    replace(data,"dev.welwish.p0000000000000000",id);
                    replace(data,"WWOfflineApplication000000000000",String.format(Locale.ROOT,"%-32s",title));
                    manifest=true;
                } else dex=true;
                out.putNextEntry(new ZipEntry(name)); out.write(data); out.closeEntry();
            }
            if(!manifest || !dex) throw new IOException("Incomplete template");
            out.putNextEntry(new ZipEntry("assets/index.html")); out.write(html.getBytes(UTF_8)); out.closeEntry();
        }
        return sign(bytes.toByteArray(),key,cert);
    }
    private static void replace(byte[] data,String from,String to) throws IOException {
        byte[] match=from.getBytes(UTF_16LE),value=to.getBytes(UTF_16LE);
        if(match.length!=value.length) throw new IOException("Label length");
        outer: for(int i=0;i<=data.length-match.length;i++){
            for(int j=0;j<match.length;j++) if(data[i+j]!=match[j]) continue outer;
            System.arraycopy(value,0,data,i,value.length); return;
        }
        throw new IOException("Template string missing: "+from);
    }
    private static byte[] le(int v){return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array();}
    private static byte[] join(byte[]... parts){
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        for(byte[] p:parts) out.write(p,0,p.length);
        return out.toByteArray();
    }
    private static byte[] field(byte[]... parts){byte[] v=join(parts);return join(le(v.length),v);}
    private static byte[] sign(byte[] apk,PrivateKey key,byte[] cert) throws Exception {
        int end=apk.length-22;
        ByteBuffer buf=ByteBuffer.wrap(apk).order(ByteOrder.LITTLE_ENDIAN);
        if(buf.getInt(end)!=0x06054b50)throw new IOException("Invalid ZIP");
        int cd=buf.getInt(end+16);
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        ByteArrayOutputStream chunks=new ByteArrayOutputStream();
        int pos=0;
        for(int limit:new int[]{cd,end,apk.length}) while(pos<limit){
            int n=Math.min(1048576,limit-pos);
            sha.update((byte)0xa5); sha.update(le(n)); sha.update(apk,pos,n);
            chunks.write(sha.digest());pos+=n;
        }
        sha.update((byte)0x5a);sha.update(le(chunks.size()/32));
        byte[] digest=sha.digest(chunks.toByteArray()), alg=le(0x0103);
        byte[] signed=join(field(field(alg,field(digest))),field(field(cert)),field());
        Signature rsa=Signature.getInstance("SHA256withRSA");
        rsa.initSign(key);rsa.update(signed);
        byte[] pub=java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(cert)).getPublicKey().getEncoded();
        byte[] signer=field(field(signed),field(field(alg,field(rsa.sign()))),field(pub));
        byte[] pair=join(le(0x7109871a),field(signer));
        byte[] entry=join(le(pair.length),le(0),pair);
        byte[] size=join(le(entry.length+24),le(0));
        byte[] block=join(size,entry,size,"APK Sig Block 42".getBytes(US_ASCII));
        buf.putInt(end+16,cd+block.length);
        return join(Arrays.copyOf(apk,cd),block,Arrays.copyOfRange(apk,cd,apk.length));
    }
}
