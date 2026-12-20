package net.kdt.pojavlaunch.authenticator.elyby;

import static net.kdt.pojavlaunch.PojavApplication.sExecutorService;

import android.util.Log;

import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.authenticator.listener.DoneListener;
import net.kdt.pojavlaunch.authenticator.listener.ErrorListener;
import net.kdt.pojavlaunch.authenticator.listener.ProgressListener;
import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.UUID;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class ElyByBackgroundLogin {
    private static final String AUTH_URL = "https://authserver.ely.by/auth/authenticate";
    private static final String REFRESH_URL = "https://authserver.ely.by/auth/refresh";

private final String username;
private final String password;
    private final MinecraftAccount accountToRefresh;

public ElyByBackgroundLogin(String username, String password) {
    this.username = username;
    this.password = password;
        this.accountToRefresh = null;
}

public ElyByBackgroundLogin(MinecraftAccount account) {
        this.username = null;
        this.password = null;
        this.accountToRefresh = account;
    }

    public void performLogin(
        ProgressListener progressListener,
        DoneListener doneListener,
        ErrorListener errorListener) {

    sExecutorService.execute(() -> {
        try {
            if (progressListener != null) {
                Tools.runOnUiThread(() -> progressListener.onLoginProgress(1));
            }

            MinecraftAccount account = accountToRefresh == null ? authenticate() : refresh();
            if (account.isElyBy) ensureAuthlibInjector();

            account.save();

            if (doneListener != null) {
                Tools.runOnUiThread(() -> doneListener.onLoginDone(account));
            }

        } catch (Exception e) {
            Log.e("ElyByAuth", "Login failed", e);

            if (errorListener != null) {
                Tools.runOnUiThread(() -> errorListener.onLoginError(e));
            }
        }
    });
}
    private File ensureAuthlibInjector() throws IOException {
        String url = "https://github.com/yushijinhun/authlib-injector/releases/download/v1.2.8/authlib-injector-1.2.8.jar";
        String hash = "9c7f4343e6c82034958ffb48c14a2cb0c85928be7283103ce17da00c6d5a7b10";
        File folder = new File(Tools.DIR_HOME_LIBRARY, "authlib-injector");
        if (!folder.exists() && !folder.mkdirs()) throw new IOException("Cannot create Authlib Injector folder");
        File jar = new File(folder, "authlib-injector-1.2.8.jar");
        if (Tools.compareSHA256(jar, hash)) return jar;
        if (jar.exists() && !jar.delete()) throw new IOException("Cannot remove invalid Authlib Injector file");
        File temp = new File(folder, "authlib-injector-1.2.8.jar.part");
        if (temp.exists()) temp.delete();
        try {
            Tools.downloadFile(url, temp.getAbsolutePath());
            if (!Tools.compareSHA256(temp, hash)) throw new IOException("Authlib Injector SHA-256 verification failed");
            if (!temp.renameTo(jar)) throw new IOException("Cannot finalize Authlib Injector download");
            return jar;
        } catch (IOException e) {
            temp.delete();
            throw e;
        }
    }

    private String readResponse(HttpURLConnection conn, int status) throws IOException {
        InputStream stream = status >= 200 && status < 300 ? conn.getInputStream() : conn.getErrorStream();
        if (stream == null) return "";
        try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toString("UTF-8");
        }
    }

    private MinecraftAccount refresh() throws Exception {
        MinecraftAccount account = accountToRefresh;
        JSONObject request = new JSONObject();
        request.put("accessToken", account.accessToken);
        request.put("clientToken", account.clientToken);
        request.put("requestUser", true);
        byte[] body = request.toString().getBytes(StandardCharsets.UTF_8);
        HttpURLConnection conn = (HttpURLConnection) new URL(REFRESH_URL).openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(15000);
        conn.setDoOutput(true);
        int status;
        String response;
        try {
            try (OutputStream out = conn.getOutputStream()) { out.write(body); }
            status = conn.getResponseCode();
            response = readResponse(conn, status);
        } finally {
            conn.disconnect();
        }
        if (status < 200 || status >= 300) throw new IOException("Ely.by session refresh failed. Please log in again. HTTP " + status);
        JSONObject result = new JSONObject(response);
        JSONObject profile = result.optJSONObject("selectedProfile");
        if (profile == null) profile = accountProfile(result);
        account.accessToken = result.getString("accessToken");
        account.clientToken = result.optString("clientToken", account.clientToken);
        account.profileId = profile.getString("id");
        account.username = profile.getString("name");
        account.isElyBy = true;
        account.isMicrosoft = false;
        return account;
    }

    private JSONObject accountProfile(JSONObject result) throws Exception {
        org.json.JSONArray profiles = result.optJSONArray("availableProfiles");
        if (profiles == null || profiles.length() == 0) throw new IOException("Ely.by returned no Minecraft profile.");
        return profiles.getJSONObject(0);
    }

    private MinecraftAccount authenticate() throws Exception {
        JSONObject request = new JSONObject();
        request.put("username", username);
        request.put("password", password);
        String clientToken = UUID.randomUUID().toString();
        request.put("clientToken", clientToken);
        request.put("requestUser", true);
        byte[] body = request.toString().getBytes(StandardCharsets.UTF_8);
        HttpURLConnection conn = (HttpURLConnection) new URL(AUTH_URL).openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(15000);
        conn.setDoOutput(true);
        int status;
        String response;
        try {
            try (OutputStream out = conn.getOutputStream()) { out.write(body); }
            status = conn.getResponseCode();
            response = readResponse(conn, status);
        } finally {
            conn.disconnect();
        }
        if (status < 200 || status >= 300) {
            if (status == 401 && response.contains("two factor auth")) throw new IOException("Ely.by two-factor authentication is not supported yet.");
            throw new IOException("Ely.by authentication failed. Check your username and password. HTTP " + status);
        }
        JSONObject result = new JSONObject(response);
        JSONObject profile = result.optJSONObject("selectedProfile");
        if (profile == null) profile = accountProfile(result);
        MinecraftAccount account = new MinecraftAccount();
        account.accessToken = result.getString("accessToken");
        account.clientToken = result.optString("clientToken", clientToken);
        account.profileId = profile.getString("id");
        account.username = profile.getString("name");
        account.isMicrosoft = false;
        account.isElyBy = true;
        return account;
}
}
