package com.self.skipper;

import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * 检查更新：从 GitHub 仓库读取 latest.json，比较 versionCode；
 * 新版 APK 以 base64 文本形式放在仓库 release/ 下，下载后解码安装。
 * 直连 GitHub 不通时自动换 jsDelivr 镜像。
 */
public class UpdateChecker {

    private static final String OWNER = "huijian518";
    private static final String REPO = "diandiaota";
    private static final String BRANCH = "main";

    private static final String[] MIRRORS = {
            "https://cdn.jsdelivr.net/gh/" + OWNER + "/" + REPO + "@" + BRANCH + "/",
            "https://raw.githubusercontent.com/" + OWNER + "/" + REPO + "/" + BRANCH + "/",
            "https://fastly.jsdelivr.net/gh/" + OWNER + "/" + REPO + "@" + BRANCH + "/"
    };

    public static class Info {
        public int versionCode;
        public String versionName = "";
        public String notes = "";
        public String file = "";
        public String sha256 = "";
    }

    public interface Callback {
        /** 在主线程回调；ok=false 时 err 为简短原因。 */
        void done(boolean ok, Info info, String err);
    }

    public static void check(final Callback cb) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            String lastErr = "网络不可用";
            for (String base : MIRRORS) {
                try {
                    String json = fetchText(base + "latest.json");
                    JSONObject o = new JSONObject(json);
                    Info info = new Info();
                    info.versionCode = o.optInt("versionCode", 0);
                    info.versionName = o.optString("versionName", "");
                    info.notes = o.optString("notes", "");
                    info.file = o.optString("file", "");
                    info.sha256 = o.optString("sha256", "");
                    if (info.versionCode <= 0 || info.file.isEmpty()) {
                        lastErr = "版本信息格式不对";
                        continue;
                    }
                    final Info out = info;
                    main.post(() -> cb.done(true, out, null));
                    return;
                } catch (Exception e) {
                    lastErr = e.getClass().getSimpleName();
                }
            }
            final String err = lastErr;
            main.post(() -> cb.done(false, null, err));
        }).start();
    }

    /** 依次尝试各镜像下载 APK 的 base64 文本并解码；失败返回 null。 */
    public static byte[] downloadApk(Info info) {
        if (info == null || info.file.isEmpty()) return null;
        for (String base : MIRRORS) {
            try {
                String b64 = fetchText(base + info.file);
                if (b64 == null) continue;
                b64 = b64.replaceAll("\\s", "");
                byte[] data = Base64.decode(b64, Base64.DEFAULT);
                if (data == null || data.length < 1024) continue;
                if (!info.sha256.isEmpty()) {
                    String got = sha256Hex(data);
                    if (!got.equalsIgnoreCase(info.sha256)) continue;
                }
                return data;
            } catch (Exception ignore) {
            }
        }
        return null;
    }

    private static String fetchText(String urlStr) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(15000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "DianDiaoTa/" + BuildConfig.VERSION_NAME);
            int code = conn.getResponseCode();
            if (code != 200) throw new IllegalStateException("HTTP " + code);
            InputStream in = conn.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
            in.close();
            return new String(bos.toByteArray(), "UTF-8");
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String sha256Hex(byte[] data) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] d = md.digest(data);
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}