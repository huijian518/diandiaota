package com.self.skipper;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private TextView statusView;
    private TextView statsView;
    private TextView totalNumber;
    private TextView subtitle;
    private TextView step1Desc;
    private TextView step2Desc;
    private TextView step3Desc;
    private TextView step4Desc;
    private final List<TextView> chipViews = new ArrayList<>();
    private final List<String> chipKeys = Arrays.asList("xiaomi", "huawei", "oppo", "vivo", "stock");
    private Map<String, String[]> guideMap;
    private Switch enabledSwitch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusView = findViewById(R.id.status);
        statsView = findViewById(R.id.stats);
        totalNumber = findViewById(R.id.totalNumber);
        subtitle = findViewById(R.id.subtitle);
        step1Desc = findViewById(R.id.step1Desc);
        step2Desc = findViewById(R.id.step2Desc);
        step3Desc = findViewById(R.id.step3Desc);
        step4Desc = findViewById(R.id.step4Desc);
        enabledSwitch = findViewById(R.id.enabledSwitch);
        subtitle.setText("v" + BuildConfig.VERSION_NAME + " · 跟着下面四步设置，开屏广告自动跳过");
        initGuides();
        Button btnAccessibility = findViewById(R.id.btnAccessibility);
        Button btnDetailBattery = findViewById(R.id.btnDetailBattery);
        Button btnDetailAuto = findViewById(R.id.btnDetailAuto);
        Button btnExportLog = findViewById(R.id.btnExportLog);
        btnExportLog.setOnClickListener(v -> exportLog());
        Button btnCheckUpdate = findViewById(R.id.btnCheckUpdate);
        btnCheckUpdate.setOnClickListener(v -> checkUpdate());

        final SharedPreferences sp = getSharedPreferences(SkipAdService.PREF, MODE_PRIVATE);
        enabledSwitch.setChecked(sp.getBoolean(SkipAdService.KEY_ENABLED, true));
        enabledSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                sp.edit().putBoolean(SkipAdService.KEY_ENABLED, checked).apply();
            }
        });

        btnAccessibility.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        Intent detail = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        detail.setData(Uri.fromParts("package", getPackageName(), null));
        btnDetailBattery.setOnClickListener(v -> startActivity(detail));
        btnDetailAuto.setOnClickListener(v -> startActivity(detail));
    }

    private void initGuides() {
        guideMap = new LinkedHashMap<>();
        guideMap.put("xiaomi", new String[]{
                "设置 → 无障碍 → 已下载的服务，找到“点掉它”打开开关。若提示“受限制的设置”，先到 应用信息 → 高级设置 里允许，再回来开。",
                "设置 → 应用 → 应用管理 → 点掉它 → 省电策略，选“无限制”。",
                "在同应用信息页打开“自启动”。",
                "上滑进后台，下拉“点掉它”卡片点锁定（出现小锁图标）。"
        });
        guideMap.put("huawei", new String[]{
                "设置 → 辅助功能 → 无障碍 → 已安装的服务，找到“点掉它”打开。",
                "手机管家 → 应用启动管理 → 点掉它，关掉“自动管理”，打开“允许后台活动”。",
                "在同一弹框里打开“允许自启动”“允许关联启动”。",
                "多任务界面下拉“点掉它”卡片加锁。"
        });
        guideMap.put("oppo", new String[]{
                "设置 → 其他设置 → 无障碍 → 已下载服务，找到“点掉它”打开。",
                "设置 → 应用 → 应用管理 → 点掉它 → 电池，打开“允许后台活动”。",
                "设置 → 应用 → 自启动管理，打开点掉它。",
                "最近任务里下拉卡片（或点卡片菜单）选“锁定”。"
        });
        guideMap.put("vivo", new String[]{
                "设置 → 快捷与辅助 → 无障碍 → 已下载服务，找到“点掉它”打开。",
                "设置 → 电池 → 后台耗电管理，找到点掉它，允许后台高耗电。",
                "设置 → 应用 → 自启动，打开点掉它。",
                "最近任务下拉“点掉它”卡片加锁。"
        });
        guideMap.put("stock", new String[]{
                "设置 → 无障碍 → 已下载的应用，找到“点掉它”打开。",
                "设置 → 应用 → 点掉它 → 电池，选“不受限制”。",
                "原生系统一般无需单独设置自启动。",
                "最近任务里给“点掉它”卡片加锁（若有此选项）。"
        });

        chipViews.add(findViewById(R.id.chipXiaomi));
        chipViews.add(findViewById(R.id.chipHuawei));
        chipViews.add(findViewById(R.id.chipOppo));
        chipViews.add(findViewById(R.id.chipVivo));
        chipViews.add(findViewById(R.id.chipStock));

        for (int i = 0; i < chipViews.size(); i++) {
            final String key = chipKeys.get(i);
            chipViews.get(i).setOnClickListener(v -> applyBrand(key));
        }
        applyBrand(detectBrand());
    }

    private void applyBrand(String key) {
        String[] g = guideMap.get(key);
        if (g == null) return;
        step1Desc.setText(g[0]);
        step2Desc.setText(g[1]);
        step3Desc.setText(g[2]);
        step4Desc.setText(g[3]);
        for (int i = 0; i < chipViews.size(); i++) {
            boolean on = chipKeys.get(i).equals(key);
            chipViews.get(i).setBackgroundResource(on ? R.drawable.chip_on : R.drawable.chip_off);
            chipViews.get(i).setTextColor(on ? Color.WHITE : getResources().getColor(R.color.badge_off_text));
        }
    }

    private String detectBrand() {
        String m = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.toLowerCase(Locale.getDefault());
        if (m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")) return "xiaomi";
        if (m.contains("huawei") || m.contains("honor")) return "huawei";
        if (m.contains("oppo") || m.contains("oneplus") || m.contains("realme")) return "oppo";
        if (m.contains("vivo") || m.contains("iqoo")) return "vivo";
        return "stock";
    }

    private void exportLog() {
        try {
            String text = LogStore.buildExport(this);
            String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
            File dir = new File(getFilesDir(), "export");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "点掉它日志_" + stamp + ".txt");
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(text.getBytes("UTF-8"));
            fos.close();

            Uri uri = Uri.parse("content://" + ShareProvider.AUTHORITY + "/export/" + f.getName());
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, "导出日志发给..."));
        } catch (Exception e) {
            Toast.makeText(this, "导出失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void checkUpdate() {
        Toast.makeText(this, "正在检查更新…", Toast.LENGTH_SHORT).show();
        UpdateChecker.check((ok, info, err) -> {
            if (!ok) {
                Toast.makeText(this, "检查更新失败（" + err + "），请检查网络后再试", Toast.LENGTH_LONG).show();
                return;
            }
            if (info.versionCode <= BuildConfig.VERSION_CODE) {
                Toast.makeText(this, "已是最新版本 v" + BuildConfig.VERSION_NAME, Toast.LENGTH_SHORT).show();
                return;
            }
            String msg = info.notes == null || info.notes.isEmpty() ? "有新版本可用，是否立即更新？" : info.notes;
            new AlertDialog.Builder(this)
                    .setTitle("发现新版本 v" + info.versionName)
                    .setMessage(msg)
                    .setPositiveButton("立即更新", (d, w) -> downloadAndInstall(info))
                    .setNegativeButton("稍后", null)
                    .show();
        });
    }

    private void downloadAndInstall(final UpdateChecker.Info info) {
        Toast.makeText(this, "正在下载新版本…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            final byte[] data = UpdateChecker.downloadApk(info);
            runOnUiThread(() -> {
                if (data == null) {
                    Toast.makeText(this, "下载失败，请稍后再试", Toast.LENGTH_LONG).show();
                    return;
                }
                try {
                    File dir = new File(getFilesDir(), "update");
                    if (!dir.exists()) dir.mkdirs();
                    File f = new File(dir, "update.apk");
                    FileOutputStream fos = new FileOutputStream(f);
                    fos.write(data);
                    fos.close();
                    installApk(f);
                } catch (Exception e) {
                    Toast.makeText(this, "保存安装包失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private void installApk(File f) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this)
                    .setTitle("需要允许安装")
                    .setMessage("系统要求先允许“点掉它”安装未知应用，跳过去打开开关，回来再点一次检查更新。")
                    .setPositiveButton("去设置", (d, w) -> {
                        Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(i);
                    })
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }
        Uri uri = Uri.parse("content://" + ShareProvider.AUTHORITY + "/update/" + f.getName());
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        i.setClipData(ClipData.newUri(getContentResolver(), "apk", uri));
        startActivity(i);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        boolean on = isAccessibilityOn();
        if (on) {
            statusView.setText("已开启");
            statusView.setBackgroundResource(R.drawable.badge_on);
            statusView.setTextColor(getResources().getColor(R.color.badge_on_text));
        } else {
            statusView.setText("未开启");
            statusView.setBackgroundResource(R.drawable.badge_off);
            statusView.setTextColor(getResources().getColor(R.color.badge_off_text));
        }

        SharedPreferences sp = getSharedPreferences(SkipAdService.PREF, MODE_PRIVATE);
        int total = sp.getInt(SkipAdService.KEY_TOTAL, 0);
        totalNumber.setText(total > 0 ? String.valueOf(total) : "0");

        Map<String, Integer> per = new LinkedHashMap<>();
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            if (e.getKey().startsWith(SkipAdService.KEY_PKG_PREFIX)) {
                String pkg = e.getKey().substring(SkipAdService.KEY_PKG_PREFIX.length());
                per.put(pkg, (Integer) e.getValue());
            }
        }

        List<Map.Entry<String, Integer>> list = new ArrayList<>(per.entrySet());
        list.sort((a, b) -> b.getValue() - a.getValue());

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : list) {
            String pkg = e.getKey();
            String label = appLabel(pkg);
            sb.append("· ").append(label);
            if (!label.equals(pkg)) {
                sb.append("（").append(pkg).append("）");
            }
            sb.append("：").append(e.getValue()).append(" 次\n");
        }
        if (sb.length() == 0) {
            sb.append("暂无跳过记录");
        }
        statsView.setText(sb.toString());
    }

    private String appLabel(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(info).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private boolean isAccessibilityOn() {
        String svc = getPackageName() + "/" + SkipAdService.class.getName();
        String enabled = Settings.Secure.getString(
                getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return enabled != null && enabled.contains(svc);
    }
}