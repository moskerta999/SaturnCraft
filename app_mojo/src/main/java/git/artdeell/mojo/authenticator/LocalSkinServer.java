package git.artdeell.mojo.authenticator;

import android.util.Base64;
import android.util.Log;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lightweight local Yggdrasil HTTP server used with authlib-injector
 * to apply a custom skin texture while preserving the player's own username.
 */
public class LocalSkinServer {
    private static final String TAG = "LocalSkinServer";
    private static LocalSkinServer sInstance;

    private final ServerSocket mServerSocket;
    private final ExecutorService mExecutor = Executors.newCachedThreadPool();
    private final String mUsername;
    private final String mProfileUuid;
    private final byte[] mSkinBytes;
    private final boolean mSlim;
    private volatile boolean mRunning = true;

    private LocalSkinServer(String username, String profileUuid, byte[] skinBytes, boolean slim) throws IOException {
        this.mUsername = username != null ? username : "Steve";
        this.mProfileUuid = (profileUuid != null ? profileUuid : "00000000000000000000000000000000").replace("-", "");
        this.mSkinBytes = skinBytes;
        this.mSlim = slim;
        this.mServerSocket = new ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"));
        startAcceptLoop();
    }

    public static synchronized LocalSkinServer start(String username, String profileUuid, File skinFile, boolean slim) throws IOException {
        stopActive();
        byte[] bytes = readAllBytes(skinFile);
        sInstance = new LocalSkinServer(username, profileUuid, bytes, slim);
        return sInstance;
    }

    public static synchronized void stopActive() {
        if (sInstance != null) {
            sInstance.stop();
            sInstance = null;
        }
    }

    public int getPort() {
        return mServerSocket.getLocalPort();
    }

    public String getInjectorUrl() {
        return "http://127.0.0.1:" + getPort();
    }

    private void startAcceptLoop() {
        Thread acceptThread = new Thread(() -> {
            while (mRunning && !mServerSocket.isClosed()) {
                try {
                    Socket client = mServerSocket.accept();
                    mExecutor.execute(() -> handleClient(client));
                } catch (IOException e) {
                    if (mRunning) {
                        Log.w(TAG, "Accept error", e);
                    }
                }
            }
        }, "LocalSkinServer-Accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    private void handleClient(Socket client) {
        try (Socket socket = client;
             BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             OutputStream out = socket.getOutputStream()) {

            String requestLine = reader.readLine();
            if (requestLine == null || requestLine.isEmpty()) return;

            String line;
            int contentLength = 0;
            while ((line = reader.readLine()) != null && !line.isEmpty()) {
                if (line.toLowerCase().startsWith("content-length:")) {
                    try {
                        contentLength = Integer.parseInt(line.substring("content-length:".length()).trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            if (contentLength > 0) {
                char[] skipBuf = new char[Math.min(contentLength, 8192)];
                int remaining = contentLength;
                while (remaining > 0) {
                    int read = reader.read(skipBuf, 0, Math.min(remaining, skipBuf.length));
                    if (read <= 0) break;
                    remaining -= read;
                }
            }

            String[] parts = requestLine.split(" ");
            String path = parts.length >= 2 ? parts[1] : "/";
            int queryIdx = path.indexOf('?');
            if (queryIdx >= 0) {
                path = path.substring(0, queryIdx);
            }

            if ("/".equals(path) || "/api/yggdrasil".equals(path) || "/api/yggdrasil/".equals(path)) {
                writeJson(out, 200, buildMetadataJson());
            } else if (path.equals("/textures/skin.png")) {
                writeBytes(out, 200, "image/png", mSkinBytes);
            } else if (path.contains("/sessionserver/session/minecraft/profile/")) {
                writeJson(out, 200, buildProfileJson());
            } else if (path.contains("/sessionserver/session/minecraft/hasJoined")
                    || path.contains("/sessionserver/session/minecraft/join")) {
                writeNoContent(out);
            } else {
                writeBytes(out, 404, "text/plain", new byte[0]);
            }
        } catch (IOException e) {
            Log.d(TAG, "Client handling finished: " + e.getMessage());
        }
    }

    private String buildMetadataJson() {
        JsonObject root = new JsonObject();
        JsonObject meta = new JsonObject();
        meta.addProperty("serverName", "SaturnCraft Local Skin");
        meta.addProperty("implementationName", "SaturnCraftSkinProxy");
        meta.addProperty("implementationVersion", "1.0.0");
        root.add("meta", meta);

        JsonArray skinDomains = new JsonArray();
        skinDomains.add("127.0.0.1");
        skinDomains.add("localhost");
        root.add("skinDomains", skinDomains);
        return root.toString();
    }

    private String buildProfileJson() {
        JsonObject texturesPayload = new JsonObject();
        texturesPayload.addProperty("timestamp", System.currentTimeMillis());
        texturesPayload.addProperty("profileId", mProfileUuid);
        texturesPayload.addProperty("profileName", mUsername);

        JsonObject skinObj = new JsonObject();
        skinObj.addProperty("url", "http://127.0.0.1:" + getPort() + "/textures/skin.png");
        if (mSlim) {
            JsonObject metadata = new JsonObject();
            metadata.addProperty("model", "slim");
            skinObj.add("metadata", metadata);
        }

        JsonObject textures = new JsonObject();
        textures.add("SKIN", skinObj);
        texturesPayload.add("textures", textures);

        String encodedValue = Base64.encodeToString(
                texturesPayload.toString().getBytes(StandardCharsets.UTF_8),
                Base64.NO_WRAP
        );

        JsonObject property = new JsonObject();
        property.addProperty("name", "textures");
        property.addProperty("value", encodedValue);

        JsonArray properties = new JsonArray();
        properties.add(property);

        JsonObject profile = new JsonObject();
        profile.addProperty("id", mProfileUuid);
        profile.addProperty("name", mUsername);
        profile.add("properties", properties);
        return profile.toString();
    }

    private void writeJson(OutputStream out, int status, String json) throws IOException {
        writeBytes(out, status, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
    }

    private void writeNoContent(OutputStream out) throws IOException {
        String headers = "HTTP/1.1 204 No Content\r\n" +
                "Connection: close\r\n\r\n";
        out.write(headers.getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    private void writeBytes(OutputStream out, int status, String contentType, byte[] body) throws IOException {
        String statusText = status == 200 ? "OK" : "Not Found";
        String headers = "HTTP/1.1 " + status + " " + statusText + "\r\n" +
                "Content-Type: " + contentType + "\r\n" +
                "Content-Length: " + body.length + "\r\n" +
                "X-Authlib-Injector-API-Location: " + getInjectorUrl() + "/\r\n" +
                "Connection: close\r\n\r\n";
        out.write(headers.getBytes(StandardCharsets.UTF_8));
        if (body.length > 0) {
            out.write(body);
        }
        out.flush();
    }

    public void stop() {
        mRunning = false;
        try {
            mServerSocket.close();
        } catch (IOException ignored) {
        }
        mExecutor.shutdownNow();
    }

    private static byte[] readAllBytes(File file) throws IOException {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int read;
            while ((read = fis.read(buf)) != -1) {
                bos.write(buf, 0, read);
            }
            return bos.toByteArray();
        }
    }
}
