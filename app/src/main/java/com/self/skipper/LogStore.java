package com.self.skipper;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.text.TextUtils;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 跳过日志：逐条记录包名/应用名/命中特征/耗时，汇总各应用次数与平均耗时，供导出分析。
 * 明细落在私有目录 files/skipper_detail.log，次数与累计耗时存 SharedPreferences。
 */
public class LogStore {

    public static final String KEY_MS_PREFIX = "ms_pkg:";
    private static final String DETAIL_FILE = "skipper_detail.log";
    private static final int MAX_LINES = 3000;

    /** 记录一条跳过明细，并累加该应用累计耗时。 */
    public static void appendDetail(Context ctx, String pkg, String label, String hit, long elapsedMs) {
        if (TextUtils.isEmpty(pkg)) return;
        String safeLabel = TextUtils.isEmpty(label) ? pkg : label;
        String safeHit = TextUtils.isEmpty(hit) ? "规则匹配" : hit;
        long elapsed = elapsedMs < 0 ? 0 : elapsedMs;

        String line = timestamp() + " | " + safeLabel + " | " + pkg + " | " + safeHit + " | " + elapsed + "ms";
        appendLine(ctx, line);

        SharedPreferences sp = ctx.getSharedPreferences(SkipAdService.PREF, Context.MODE_PRIVATE);
        int ms = sp.getInt(KEY_MS_PREFIX + pkg, 0);
        sp.edit().putInt(KEY_MS_PREFIX + pkg, ms + (int) Math.min(elapsed, Integer.MAX_VALUE)).apply();
    }

    /** 生成导出文本：头部信息 + 按应用汇总 + 逐条明细。 */
    public static String buildExport(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(SkipAdService.PREF, Context.MODE_PRIVATE);
        int total = sp.getInt(SkipAdService.KEY_TOTAL, 0);

        // 汇总：次数 + 累计耗时
        Map<String, int[]> stat = new LinkedHashMap<>(); // pkg -> [count, ms]
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            String k = e.getKey();
            if (k.startsWith(SkipAdService.KEY_PKG_PREFIX)) {
                String pkg = k.substring(SkipAdService.KEY_PKG_PREFIX.length());
                int count = (Integer) e.getValue();
                int ms = sp.getInt(KEY_MS_PREFIX + pkg, 0);
                stat.put(pkg, new int[]{count, ms});
            }
        }
        List<Map.Entry<String, int[]>> sorted = new ArrayList<>(stat.entrySet());
        sorted.sort((a, b) -> b.getValue()[0] - a.getValue()[0]);

        StringBuilder sb = new StringBuilder();
        sb.append("点掉它 · 跳过日志\n");
        sb.append("导出时间：").append(timestamp()).append("\n");
        sb.append("App 版本：v").append(BuildConfig.VERSION_NAME).append("\n");
        sb.append("累计跳过：").append(total).append(" 次\n\n");

        sb.append("【按应用汇总】\n");
        sb.append("应用名（包名）                次数   累计耗时   平均耗时\n");
        for (Map.Entry<String, int[]> e : sorted) {
            String pkg = e.getKey();
            String label = appLabel(ctx, pkg);
            int count = e.getValue()[0];
            int ms = e.getValue()[1];
            long avg = count > 0 ? ms / count : 0;
            sb.append(label).append("（").append(pkg).append("）")
                    .append("   ").append(count).append(" 次")
                    .append("   ").append(ms).append("ms")
                    .append("   平均 ").append(avg).append("ms\n");
        }
        if (sorted.isEmpty()) sb.append("（暂无跳过记录）\n");

        sb.append("\n【逐条明细】\n");
        sb.append("时间                  应用名    包名              命中特征        耗时\n");
        List<String> lines = readDetail(ctx);
        if (lines.isEmpty()) {
            sb.append("（暂无明细）\n");
        } else {
            for (String l : lines) sb.append(l).append("\n");
        }
        return sb.toString();
    }

    public static String appLabel(Context ctx, String pkg) {
        try {
            PackageManager pm = ctx.getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(info).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private static void appendLine(Context ctx, String line) {
        List<String> lines = readDetail(ctx);
        lines.add(line);
        if (lines.size() > MAX_LINES) {
            lines = lines.subList(lines.size() - MAX_LINES, lines.size());
        }
        File dir = ctx.getFilesDir();
        File f = new File(dir, DETAIL_FILE);
        StringBuilder out = new StringBuilder();
        for (String l : lines) out.append(l).append("\n");
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(f);
            fos.write(out.toString().getBytes("UTF-8"));
        } catch (Exception ignore) {
        } finally {
            if (fos != null) try { fos.close(); } catch (Exception ignore) {}
        }
    }

    private static List<String> readDetail(Context ctx) {
        List<String> lines = new ArrayList<>();
        File f = new File(ctx.getFilesDir(), DETAIL_FILE);
        if (!f.exists()) return lines;
        BufferedReader br = null;
        try {
            br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String l;
            while ((l = br.readLine()) != null) {
                if (!l.trim().isEmpty()) lines.add(l);
            }
        } catch (Exception ignore) {
        } finally {
            if (br != null) try { br.close(); } catch (Exception ignore) {}
        }
        return lines;
    }

    private static String timestamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date());
    }
}