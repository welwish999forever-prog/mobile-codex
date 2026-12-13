package dev.mobilecodex.app;

import android.content.res.AssetManager;
import android.webkit.WebResourceResponse;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** CodePet artwork and stable aliases for the 32 historical logical icon URLs. */
final class BuiltinIcons {
    private static volatile Map<String,String> entries;
    static boolean isEmoteFile(String name) {
        if (name == null || !name.matches("(?:gpt|claude|gemini)/[0-9]{2}\\.(?:png|webp)")) return false;
        int index = Integer.parseInt(name.substring(name.indexOf('/')+1, name.indexOf('/')+3));
        return index >= 1 && index <= 25 && name.endsWith(Set.of(1,5,6,9,11,12,14).contains(index) ? ".webp" : ".png");
    }
    static boolean isArtFile(String name) {
        return isEmoteFile(name) || "gpt/live.png".equals(name) || "gpt/pet.webp".equals(name);
    }
    static Map<String,String> files(AssetManager assets) throws IOException {
        if (entries != null) return entries;
        synchronized (BuiltinIcons.class) {
            if (entries != null) return entries;
            try (InputStream in = assets.open("web/agent-art/manifest.json")) {
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                byte[] block=new byte[4096]; int n;
                while((n=in.read(block))!=-1)bytes.write(block,0,n);
                JSONObject icons = new JSONObject(bytes.toString(StandardCharsets.UTF_8.name())).getJSONObject("legacyIcons");
                Map<String,String> mapping = new LinkedHashMap<>();
                for (Iterator<String> names = icons.keys(); names.hasNext();) {
                    String name = names.next(), asset = icons.getString(name);
                    if (!ChatIconStore.imageName(name) || !asset.startsWith("gpt/") || !isEmoteFile(asset)) throw new IOException("Invalid bundled icon mapping");
                    mapping.put(name, asset);
                }
                if (mapping.size() != 32) throw new IOException("Incomplete bundled icon mapping");
                entries = Map.copyOf(mapping); return entries;
            } catch (Exception error) { throw new IOException("Cannot read bundled icons", error); }
        }
    }
    // The old stickers include lettering in their pixels. Use uncaptioned Live
    // frames for GPT and the portrait area of the other two character sheets.
    private static final android.util.LruCache<String,byte[]> portraits = new android.util.LruCache<>(32);
    private static synchronized InputStream portrait(AssetManager assets, String name) throws IOException {
        boolean gpt = name.startsWith("gpt/");
        int state = Integer.parseInt(name.substring(name.indexOf('/')+1, name.indexOf('/')+3));
        int frame = switch (state) {
            case 5, 8, 12, 16 -> 20;
            case 4, 7, 9, 13, 18, 21, 25 -> 14;
            case 6, 10, 15, 17, 19, 20, 22 -> 8;
            case 11, 23, 24 -> 12;
            default -> 2;
        };
        String folder = name.substring(0,name.indexOf('/'));
        boolean webp=name.endsWith(".webp");
        String key=folder+":"+(gpt?frame:0)+":"+webp;
        byte[] cached=portraits.get(key);
        if(cached!=null)return new ByteArrayInputStream(cached);
        String asset=gpt?"gpt/live.png":folder+"/01.webp";
        try(InputStream in=assets.open("web/agent-art/"+asset)){
            android.graphics.BitmapRegionDecoder reader=android.graphics.BitmapRegionDecoder.newInstance(in,false);
            if(reader==null)throw new IOException("Avatar unavailable");
            try {
                int x=(frame%6)*512,y=(frame/6)*512;
                android.graphics.Rect region=gpt?new android.graphics.Rect(x+10,y+18,x+502,y+510)
                    :new android.graphics.Rect(0,reader.getHeight()*32/100,reader.getWidth(),reader.getHeight());
                android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();
                opts.inSampleSize=gpt?2:1;
                android.graphics.Bitmap icon=reader.decodeRegion(region,opts);
                if(icon==null)throw new IOException("Avatar unavailable");
                try(ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    if(!icon.compress(webp?android.graphics.Bitmap.CompressFormat.WEBP:android.graphics.Bitmap.CompressFormat.PNG,100,out))
                        throw new IOException("Avatar encoding failed");
                    cached=out.toByteArray(); portraits.put(key,cached);
                    return new ByteArrayInputStream(cached);
                }finally{icon.recycle();}
            }finally{reader.recycle();}
        }
    }
    static InputStream openArt(AssetManager assets, String name) throws IOException {
        if (!isArtFile(name)) throw new FileNotFoundException("Unknown artwork");
        if (isEmoteFile(name)) return portrait(assets,name);
        return assets.open("web/agent-art/" + name);
    }
    static WebResourceResponse artResponse(AssetManager assets, String name) throws IOException {
        return new WebResourceResponse(name.endsWith(".webp") ? "image/webp" : "image/png", null, 200, "OK",
            Map.of("Cache-Control", "no-store", "X-Content-Type-Options", "nosniff"), openArt(assets,name));
    }
    static WebResourceResponse response(AssetManager assets, String name) throws IOException {
        String file = files(assets).get(name);
        if (file == null) throw new FileNotFoundException("Unknown icon");
        return artResponse(assets,file);
    }
}
