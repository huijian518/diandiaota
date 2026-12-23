package com.self.skipper;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 无障碍服务：事件回调 + 主动轮询双保险，尽快在控件树里找到跳过/关闭按钮并点击。
 */
public class SkipAdService extends AccessibilityService {

    public static final String PREF = "skipper_pref";
    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_TOTAL = "stat_total";
    public static final String KEY_PKG_PREFIX = "stat_pkg:";

    /** 同一应用防抖间隔，避免一次广告被反复点 */
    private static final long DEBOUNCE_MS = 1200;
    /** 不动作的应用：聊天类 App 正文里会出现“跳过”等字样，一刀切不碰 */
    private final Set<String> ignorePackages = new HashSet<>(Arrays.asList(
            "com.larus.nova"   // 豆包
    ));
    /** 轮询间隔：按钮晚渲染时，最多等一个轮询周期就被扫到 */
    private static final long POLL_INTERVAL_MS = 500;

    private final RuleEngine engine = new RuleEngine();
    private final Map<String, Long> lastClick = new ConcurrentHashMap<>();
    /** 各应用广告界面最早出现时间，用于计算跳过耗时。 */
    private final Map<String, Long> lastSeen = new ConcurrentHashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pollTask;
    private BroadcastReceiver screenReceiver;
    private boolean screenOn = true;

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        engine.load(this);
        loadInputMethodPackages();
        pollTask = new Runnable() {
            @Override
            public void run() {
                trySkip();
                handler.postDelayed(this, POLL_INTERVAL_MS);
            }
        };
        screenReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                    screenOn = false;
                    stopPoll();
                } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                    screenOn = true;
                    startPoll();
                }
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screenReceiver, f);
        startPoll();
    }

    /** 输入法窗口一律不动作：键盘/语音输入界面里点任何控件都可能把键盘弹回去。 */
    private void loadInputMethodPackages() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm == null) return;
            for (InputMethodInfo info : imm.getEnabledInputMethodList()) {
                if (info != null && info.getPackageName() != null) {
                    ignorePackages.add(info.getPackageName());
                }
            }
            String def = android.provider.Settings.Secure.getString(
                    getContentResolver(), android.provider.Settings.Secure.DEFAULT_INPUT_METHOD);
            if (def != null && def.contains("/")) {
                ignorePackages.add(def.substring(0, def.indexOf('/')));
            }
        } catch (Exception ignore) {
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        CharSequence pkg = event.getPackageName();
        if (pkg != null) {
            String p = pkg.toString();
            Long prev = lastSeen.get(p);
            if (prev == null) lastSeen.put(p, System.currentTimeMillis());
        }
        // 事件来了立刻扫一遍，不等轮询
        trySkip();
    }

    private void trySkip() {
        if (!screenOn) return;
        try {
            SharedPreferences sp = getSharedPreferences(PREF, MODE_PRIVATE);
            if (!sp.getBoolean(KEY_ENABLED, true)) return;

            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return;

            String pkgName = root.getPackageName() == null ? "" : root.getPackageName().toString();
            // 不在本应用界面内动作，避免误点自己的控件
            if (pkgName.equals(getPackageName())) return;
            if (ignorePackages.contains(pkgName)) return;

            long now = System.currentTimeMillis();
            Long last = lastClick.get(pkgName);
            if (last != null && now - last < DEBOUNCE_MS) return;

            // 第一梯队：跳过开屏广告；第二梯队：关弹窗
            boolean clicked = engine.handle(root, pkgName, false);
            if (!clicked) clicked = engine.handle(root, pkgName, true);

            if (clicked) {
                lastClick.put(pkgName, now);
                recordStat(sp, pkgName);

                Long seen = lastSeen.remove(pkgName);
                long elapsed = seen == null ? 0 : now - seen;
                if (elapsed < 0 || elapsed > 10000) elapsed = 0;
                String label = LogStore.appLabel(this, pkgName);
                LogStore.appendDetail(this, pkgName, label, engine.lastHit, elapsed);
            }
        } catch (Exception e) {
            // 单次扫描异常不中断轮询
            e.printStackTrace();
        }
    }

    private void recordStat(SharedPreferences sp, String pkgName) {
        int total = sp.getInt(KEY_TOTAL, 0) + 1;
        sp.edit().putInt(KEY_TOTAL, total).apply();
        if (!TextUtils.isEmpty(pkgName)) {
            int c = sp.getInt(KEY_PKG_PREFIX + pkgName, 0) + 1;
            sp.edit().putInt(KEY_PKG_PREFIX + pkgName, c).apply();
        }
    }

    @Override
    public void onInterrupt() {
        stopPoll();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        stopPoll();
        if (screenReceiver != null) {
            try { unregisterReceiver(screenReceiver); } catch (Exception ignore) {}
            screenReceiver = null;
        }
        return super.onUnbind(intent);
    }

    private void startPoll() {
        if (pollTask == null) return;
        handler.removeCallbacks(pollTask);
        handler.postDelayed(pollTask, POLL_INTERVAL_MS);
    }

    private void stopPoll() {
        if (pollTask != null) handler.removeCallbacks(pollTask);
    }
}