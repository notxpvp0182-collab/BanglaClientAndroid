package com.banglaclient.app.ui;

import com.banglaclient.app.Tools;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipFile;

/** Gets a version's original title panorama from Mojang's own client jar, once. */
public final class BcMojang {
    private static final Set<String> BUSY = new HashSet<>();

    public static File file(String version) {
        return new File(Tools.DIR_DATA, "bc_pano_" + version + ".png");
    }

    public static synchronized void fetch(String version, Runnable done) {
        if (!BUSY.add(version)) return;
        new Thread(() -> {
            File jar = new File(Tools.DIR_DATA, "bc_pano_" + version + ".jar");
            File part = new File(Tools.DIR_DATA, "bc_pano_" + version + ".part");
            try {
                JSONArray all = new JSONObject(text("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"))
                        .getJSONArray("versions");
                for (int i = 0; i < all.length(); i++) {
                    JSONObject v = all.getJSONObject(i);
                    if (!v.getString("id").equals(version)) continue;
                    String url = new JSONObject(text(v.getString("url")))
                            .getJSONObject("downloads").getJSONObject("client").getString("url");
                    try (InputStream in = open(url)) { copy(in, new FileOutputStream(jar)); }
                    try (ZipFile zip = new ZipFile(jar);
                         InputStream in = zip.getInputStream(zip.getEntry(
                                 "assets/minecraft/textures/gui/title/background/panorama_0.png"))) {
                        copy(in, new FileOutputStream(part));
                    }
                    if (part.renameTo(file(version))) done.run();
                    break;
                }
            } catch (Exception ignored) {
                // Offline or unknown version: the built-in picture stays
            } finally {
                jar.delete();
                part.delete();
                synchronized (BcMojang.class) { BUSY.remove(version); }
            }
        }).start();
    }

    /** "online / max" for a server, or null when it cannot be reached. */
    public static String players(String host) {
        try {
            JSONObject o = new JSONObject(text("https://api.mcsrvstat.us/3/" + host));
            if (!o.getBoolean("online")) return null;
            JSONObject p = o.getJSONObject("players");
            return p.getInt("online") + " / " + p.getInt("max");
        } catch (Exception e) {
            return null;
        }
    }

    private static InputStream open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestProperty("User-Agent", "BanglaClient/1.0");
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        return c.getInputStream();
    }

    private static String text(String url) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = open(url)) { copy(in, out); }
        return out.toString("UTF-8");
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        try (OutputStream o = out) {
            byte[] b = new byte[16384];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
        }
    }
}
