package com.banglaclient.app.fragments;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import com.banglaclient.app.Tools;
import com.banglaclient.app.instances.Instance;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Mod, resource pack and shader handling for one instance, from Modrinth and CurseForge. */
final class BcContent {
    static final String[] KINDS = {"mod", "resourcepack", "shader"};
    static final String[] KIND_NAMES = {"Mods", "Resource packs", "Shaders"};
    private static final String[] DIRS = {"mods", "resourcepacks", "shaderpacks"};
    private static final int[] CF_CLASS = {6, 12, 6552, 4471};

    static final class Project {
        String id, title, description, icon;
        long downloads;
    }

    interface Progress {
        void at(String file, long done, long total);
    }

    static volatile Progress progress;

    static File dir(Instance i, int kind) {
        return new File(i.getGameDirectory(), DIRS[kind]);
    }

    static String loader(Instance i) {
        String v = String.valueOf(i.versionId).toLowerCase(Locale.ROOT);
        if (v.contains("fabric")) return "fabric";
        if (v.contains("quilt")) return "quilt";
        if (v.contains("neoforge")) return "neoforge";
        if (v.contains("forge")) return "forge";
        return "vanilla";
    }

    static String gameVersion(Instance i, String latestRelease) {
        String v = i.versionId;
        if (v == null || v.startsWith("latest_")) return latestRelease;
        try {
            File json = new File(Tools.DIR_HOME_VERSION, v + "/" + v + ".json");
            String parent = new JSONObject(Tools.read(json.getAbsolutePath())).optString("inheritsFrom");
            if (!parent.isEmpty()) return parent;
        } catch (IOException | JSONException ignored) {}
        String l = loader(i);
        if (l.equals("fabric") || l.equals("quilt")) return v.substring(v.lastIndexOf('-') + 1);
        if (l.equals("neoforge")) {
            Matcher m = Pattern.compile("neoforge-(\\d+)\\.(\\d+)").matcher(v);
            if (m.find()) return "1." + m.group(1) + (m.group(2).equals("0") ? "" : "." + m.group(2));
        }
        return v.split("-")[0];
    }

    private static String enc(String s) throws IOException {
        return URLEncoder.encode(s, "UTF-8");
    }

    static InputStream open(String url, String cfKey) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestProperty("User-Agent", "BanglaClientAndroid");
        if (cfKey != null) c.setRequestProperty("x-api-key", cfKey);
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        if (c.getResponseCode() >= 400) throw new IOException("Server error " + c.getResponseCode());
        return c.getInputStream();
    }

    private static String get(String url, String cfKey) throws IOException {
        try (InputStream in = open(url, cfKey)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) != -1; ) out.write(b, 0, n);
            return out.toString("UTF-8");
        }
    }

    static String category = "", sort = "relevance", side = "";

    static List<Project> search(boolean curse, String cfKey, int kind, String query) throws Exception {
        List<Project> result = new ArrayList<>();
        if (curse) {
            JSONArray a = new JSONObject(get("https://api.curseforge.com/v1/mods/search?gameId=432&pageSize=30&sortField=2&sortOrder=desc&classId="
                    + CF_CLASS[kind] + "&searchFilter=" + enc(query), cfKey)).getJSONArray("data");
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Project p = new Project();
                p.id = o.getString("id");
                p.title = o.getString("name");
                p.description = o.optString("summary");
                JSONObject logo = o.optJSONObject("logo");
                if (logo != null) p.icon = logo.optString("thumbnailUrl");
                p.downloads = o.optLong("downloadCount");
                result.add(p);
            }
        } else {
            JSONArray a = new JSONObject(get("https://api.modrinth.com/v2/search?limit=30&query=" + enc(query)
                    + "&facets=" + enc("[[\"project_type:" + (kind == 3 ? "modpack" : KINDS[kind]) + "\"]" + (category.isEmpty() ? "" : ",[\"categories:" + category + "\"]") + (side.isEmpty() ? "" : ",[\"" + side + ":required\",\"" + side + ":optional\"]") + "]") + "&index=" + sort, null)).getJSONArray("hits");
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Project p = new Project();
                p.id = o.getString("project_id");
                p.title = o.getString("title");
                p.description = o.optString("description");
                p.icon = o.optString("icon_url");
                p.downloads = o.optLong("downloads");
                result.add(p);
            }
        }
        return result;
    }

    /** Installs the newest matching file, plus required dependencies. */
    static void install(boolean curse, String cfKey, int kind, Project p, Instance instance, String mc) throws Exception {
        String loader = loader(instance);
        if (kind == 0 && loader.equals("vanilla"))
            throw new IOException("This instance has no mod loader. Choose a Fabric, Forge, NeoForge or Quilt instance.");
        File target = dir(instance, kind);
        if (!target.isDirectory() && !target.mkdirs()) throw new IOException("Cannot create folder");
        if (curse) installCurse(cfKey, kind, p.id, p.icon, target, mc, loader, new HashSet<>());
        else installModrinth(kind, p.id, p.icon, target, mc, loader, new HashSet<>());
    }

    private static void installModrinth(int kind, String id, String icon, File target, String mc, String loader, Set<String> seen) throws Exception {
        if (!seen.add(id)) return;
        String url = "https://api.modrinth.com/v2/project/" + id + "/version?game_versions=" + enc("[\"" + mc + "\"]");
        if (kind == 0) url += "&loaders=" + enc("[\"" + loader + "\"]");
        JSONArray versions = new JSONArray(get(url, null));
        if (versions.length() == 0) throw new IOException("No file for Minecraft " + mc + (kind == 0 ? " / " + loader : ""));
        JSONObject v = versions.getJSONObject(0);
        JSONArray files = v.getJSONArray("files");
        JSONObject file = files.getJSONObject(0);
        for (int i = 0; i < files.length(); i++)
            if (files.getJSONObject(i).optBoolean("primary")) file = files.getJSONObject(i);
        save(file.getString("url"), file.getString("filename"), icon, target);
        JSONArray deps = v.optJSONArray("dependencies");
        for (int i = 0; kind == 0 && deps != null && i < deps.length(); i++) {
            JSONObject d = deps.getJSONObject(i);
            if (d.optString("dependency_type").equals("required") && !d.isNull("project_id"))
                installModrinth(kind, d.getString("project_id"), null, target, mc, loader, seen);
        }
    }

    private static void installCurse(String cfKey, int kind, String id, String icon, File target, String mc, String loader, Set<String> seen) throws Exception {
        if (!seen.add(id)) return;
        String url = "https://api.curseforge.com/v1/mods/" + id + "/files?pageSize=20&gameVersion=" + enc(mc);
        if (kind == 0) url += "&modLoaderType=" + (loader.equals("forge") ? 1 : loader.equals("fabric") ? 4 : loader.equals("quilt") ? 5 : 6);
        JSONArray files = new JSONObject(get(url, cfKey)).getJSONArray("data");
        if (files.length() == 0) throw new IOException("No file for Minecraft " + mc);
        JSONObject f = files.getJSONObject(0);
        if (f.isNull("downloadUrl")) throw new IOException("The author blocks third-party downloads. Try Modrinth.");
        save(f.getString("downloadUrl"), f.getString("fileName"), icon, target);
        JSONArray deps = f.optJSONArray("dependencies");
        for (int i = 0; kind == 0 && deps != null && i < deps.length(); i++) {
            JSONObject d = deps.getJSONObject(i);
            if (d.optInt("relationType") == 3)
                installCurse(cfKey, kind, d.getString("modId"), null, target, mc, loader, seen);
        }
    }

    private static void save(String url, String name, String icon, File target) throws IOException {
        if (name.contains("/") || name.contains("\\") || name.startsWith(".")) throw new IOException("Unsafe file name");
        File part = new File(target, name + ".part");
        HttpURLConnection connection = (HttpURLConnection) new URL(url.replace(" ", "%20")).openConnection();
        connection.setRequestProperty("User-Agent", "BanglaClientAndroid");
        connection.setRequestProperty("Accept-Encoding", "identity");
        connection.setReadTimeout(30000);
        if (connection.getResponseCode() >= 400) throw new IOException("Server error " + connection.getResponseCode());
        long total = connection.getContentLength(), done = 0, shown = 0;
        try (InputStream in = connection.getInputStream(); OutputStream os = new FileOutputStream(part)) {
            byte[] b = new byte[16384];
            for (int n; (n = in.read(b)) != -1; ) {
                os.write(b, 0, n);
                done += n;
                Progress listener = progress;
                if (listener != null && (done - shown > 65536 || done == total)) {
                    shown = done;
                    listener.at(name, done, total);
                }
            }
        }
        if (!part.renameTo(new File(target, name))) throw new IOException("Cannot save " + name);
        if (icon != null && !icon.isEmpty()) {
            File icons = new File(target, ".icons");
            if (icons.isDirectory() || icons.mkdirs()) {
                try { copy(open(icon, null), new File(icons, name)); } catch (IOException ignored) {}
            }
        }
    }

    private static void copy(InputStream source, File out) throws IOException {
        try (InputStream in = source; OutputStream os = new FileOutputStream(out)) {
            byte[] b = new byte[16384];
            for (int n; (n = in.read(b)) != -1; ) os.write(b, 0, n);
        }
    }

    /** Icon saved at install time, or the one packed inside the jar or zip. */
    static Bitmap icon(File file) {
        String name = file.getName().replace(".disabled", "");
        Bitmap saved = BitmapFactory.decodeFile(new File(file.getParentFile(), ".icons/" + name).getPath());
        if (saved != null) return saved;
        try (ZipFile zip = new ZipFile(file)) {
            String path = "pack.png";
            ZipEntry meta = zip.getEntry("fabric.mod.json");
            if (meta != null) {
                try (InputStream in = zip.getInputStream(meta)) {
                    Scanner s = new Scanner(in, "UTF-8").useDelimiter("\\A");
                    path = new JSONObject(s.next()).optString("icon", path);
                }
            }
            ZipEntry e = zip.getEntry(path);
            if (e == null) return null;
            try (InputStream in = zip.getInputStream(e)) {
                return BitmapFactory.decodeStream(in);
            }
        } catch (Exception e) {
            return null;
        }
    }
}
