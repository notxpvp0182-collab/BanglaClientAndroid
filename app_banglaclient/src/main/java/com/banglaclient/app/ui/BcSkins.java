package com.banglaclient.app.ui;

import android.util.Base64;

import com.banglaclient.app.Tools;

import org.json.JSONObject;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.UUID;

/**
 * Skins and capes for offline accounts. While the game runs, a small local sign-in
 * server hands them to Minecraft through authlib-injector (client side only).
 */
public final class BcSkins {
    private static ServerSocket sServer;

    public static File skin(String user) { return file(user, "skin"); }
    public static File cape(String user) { return file(user, "cape"); }
    public static File slimMarker(String user) { return file(user, "slim"); }

    private static File file(String user, String kind) {
        File dir = new File(Tools.DIR_DATA, "bc_skins");
        dir.mkdirs();
        return new File(dir, user.replaceAll("[^A-Za-z0-9_]", "_") + "." + kind + ".png");
    }

    public static boolean has(String user) {
        return skin(user).isFile() || cape(user).isFile();
    }

    public static String offlineUuid(String user) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + user).getBytes(StandardCharsets.UTF_8)).toString();
    }

    /** @return the address to give authlib-injector */
    public static synchronized String start(String user) throws Exception {
        if (sServer != null) sServer.close();
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair keys = generator.generateKeyPair();
        ServerSocket server = new ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"));
        sServer = server;
        String base = "http://127.0.0.1:" + server.getLocalPort();
        Thread thread = new Thread(() -> {
            while (!server.isClosed()) {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(5000);
                    serve(socket, base, user, keys);
                } catch (Exception ignored) {}
            }
        }, "bc-skin-server");
        thread.setDaemon(true);
        thread.start();
        return base;
    }

    private static void serve(Socket socket, String base, String user, KeyPair keys) throws Exception {
        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), "ISO-8859-1"));
        String request = in.readLine();
        if (request == null) return;
        for (String line; (line = in.readLine()) != null && !line.isEmpty(); ) {}
        String path = request.split(" ")[1];
        String id = offlineUuid(user).replace("-", "");
        OutputStream out = socket.getOutputStream();
        if (path.equals("/")) {
            String pem = "-----BEGIN PUBLIC KEY-----\n"
                    + Base64.encodeToString(keys.getPublic().getEncoded(), Base64.DEFAULT)
                    + "-----END PUBLIC KEY-----\n";
            json(out, new JSONObject()
                    .put("meta", new JSONObject().put("serverName", "Bangla Client").put("implementationName", "bangla").put("implementationVersion", "1"))
                    .put("skinDomains", new org.json.JSONArray().put("127.0.0.1"))
                    .put("signaturePublickey", pem).toString());
        } else if (path.startsWith("/textures/")) {
            File file = path.endsWith("-cape") ? cape(user) : skin(user);
            send(out, "200 OK", "image/png", bytes(file));
        } else if (path.startsWith("/sessionserver/session/minecraft/profile/" + id)) {
            JSONObject textures = new JSONObject();
            if (skin(user).isFile()) {
                JSONObject s = new JSONObject().put("url", base + "/textures/" + hash(skin(user)));
                if (slimMarker(user).isFile()) s.put("metadata", new JSONObject().put("model", "slim"));
                textures.put("SKIN", s);
            }
            if (cape(user).isFile())
                textures.put("CAPE", new JSONObject().put("url", base + "/textures/" + hash(cape(user)) + "-cape"));
            String value = Base64.encodeToString(new JSONObject().put("timestamp", System.currentTimeMillis())
                    .put("profileId", id).put("profileName", user).put("textures", textures)
                    .toString().getBytes("UTF-8"), Base64.NO_WRAP);
            Signature signature = Signature.getInstance("SHA1withRSA");
            signature.initSign(keys.getPrivate());
            signature.update(value.getBytes("UTF-8"));
            json(out, new JSONObject().put("id", id).put("name", user).put("properties", new org.json.JSONArray()
                    .put(new JSONObject().put("name", "textures").put("value", value)
                            .put("signature", Base64.encodeToString(signature.sign(), Base64.NO_WRAP)))).toString());
        } else if (path.startsWith("/api/profiles/minecraft")) {
            json(out, "[]");
        } else {
            send(out, "204 No Content", "text/plain", new byte[0]);
        }
    }

    private static void json(OutputStream out, String body) throws IOException {
        send(out, "200 OK", "application/json; charset=utf-8", body.getBytes("UTF-8"));
    }

    private static void send(OutputStream out, String status, String type, byte[] body) throws IOException {
        out.write(("HTTP/1.1 " + status + "\r\nContent-Type: " + type + "\r\nContent-Length: " + body.length
                + "\r\nConnection: close\r\n\r\n").getBytes("ISO-8859-1"));
        out.write(body);
        out.flush();
    }

    private static byte[] bytes(File f) throws IOException {
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
            byte[] b = new byte[(int) f.length()];
            in.readFully(b);
            return b;
        }
    }

    private static String hash(File f) throws Exception {
        StringBuilder s = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes(f))) s.append(String.format("%02x", b & 255));
        return s.toString();
    }
}
