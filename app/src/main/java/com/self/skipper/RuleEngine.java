package com.self.skipper;

import android.content.Context;
import android.graphics.Rect;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 规则引擎：加载内置规则，在界面控件树里匹配“跳过/关闭”节点并模拟点击。
 * 规则分两层：global 全局规则 + 按包名的 app 规则，app 规则字段追加在全局之后。
 */
public class RuleEngine {

    public static class Rule {
        public List<String> skipTexts = new ArrayList<>();
        public List<String> skipRegex = new ArrayList<>();
        public List<String> skipViewId = new ArrayList<>();
        public List<String> popupTexts = new ArrayList<>();
    }

    private Rule global = new Rule();
    private final Map<String, Rule> appRules = new HashMap<>();
    /** 最近一次成功点击命中的特征描述，供日志记录。 */
    public String lastHit = "";
    private int screenW = 0;
    private int screenH = 0;

    public void load(Context ctx) {
        appRules.clear();
        try {
            DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
            screenW = dm.widthPixels;
            screenH = dm.heightPixels;
            InputStream in = ctx.getAssets().open("default_rules.json");
            String json = readAll(in);
            JSONObject root = new JSONObject(json);
            if (root.has("global")) {
                global = parseRule(root.getJSONObject("global"));
            }
            if (root.has("apps")) {
                JSONArray apps = root.getJSONArray("apps");
                for (int i = 0; i < apps.length(); i++) {
                    JSONObject o = apps.getJSONObject(i);
                    String pkg = o.optString("packageName");
                    if (!TextUtils.isEmpty(pkg)) {
                        appRules.put(pkg, parseRule(o));
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private Rule parseRule(JSONObject o) throws Exception {
        Rule r = new Rule();
        r.skipTexts = strList(o, "skipTexts");
        r.skipRegex = strList(o, "skipRegex");
        r.skipViewId = strList(o, "skipViewId");
        r.popupTexts = strList(o, "popupTexts");
        return r;
    }

    private List<String> strList(JSONObject o, String key) throws Exception {
        List<String> out = new ArrayList<>();
        if (o.has(key)) {
            JSONArray a = o.getJSONArray(key);
            for (int i = 0; i < a.length(); i++) {
                out.add(a.getString(i));
            }
        }
        return out;
    }

    /**
     * 在控件树里查找并点击目标节点。
     *
     * @param popupMode false=找跳过开屏广告；true=找弹窗关闭按钮（第二梯队）
     * @return 是否成功点到
     */
    public boolean handle(AccessibilityNodeInfo root, String pkgName, boolean popupMode) {
        if (root == null) return false;
        List<AccessibilityNodeInfo> nodes = new ArrayList<>();
        traverse(root, nodes);
        Rule app = appRules.get(pkgName);
        for (AccessibilityNodeInfo n : nodes) {
            String hit = matchHit(n, global, app, popupMode);
            if (!hit.isEmpty() && click(n)) {
                lastHit = hit;
                return true;
            }
        }
        return false;
    }

    /** 返回命中的特征描述，未命中返回空串。 */
    private String matchHit(AccessibilityNodeInfo n, Rule g, Rule app, boolean popupMode) {
        String text = str(n.getText()).trim();
        String desc = str(n.getContentDescription()).trim();
        String id = n.getViewIdResourceName();
        String hay = text + "|" + desc;
        // 只对短文案做文字/正则匹配：跳过按钮都是“跳过/跳过 5s/以后再说”这类短标签，
        // 聊天消息等长文本里出现“跳过”二字不能当按钮点。
        boolean shortLabel = text.length() <= 10 && desc.length() <= 10;

        if (shortLabel) {
            List<String> keys = popupMode
                    ? merge(g.popupTexts, app == null ? null : app.popupTexts)
                    : merge(g.skipTexts, app == null ? null : app.skipTexts);
            for (String k : keys) {
                if (!TextUtils.isEmpty(k) && hay.contains(k)) return "文本[" + k + "]";
            }

            if (!popupMode) {
                for (String r : merge(g.skipRegex, app == null ? null : app.skipRegex)) {
                    try {
                        if (Pattern.compile(r, Pattern.CASE_INSENSITIVE).matcher(hay).find()) return "正则[" + r + "]";
                    } catch (Exception ignore) {
                    }
                }
            }
        }

        if (!popupMode && id != null) {
            List<String> ids = merge(g.skipViewId, app == null ? null : app.skipViewId);
            for (String vid : ids) {
                if (id.contains(vid)) return "视图ID[" + vid + "]";
            }
        }
        return "";
    }

    private List<String> merge(List<String> a, List<String> b) {
        List<String> out = new ArrayList<>(a == null ? new ArrayList<String>() : a);
        if (b != null) out.addAll(b);
        return out;
    }

    /** 节点自身不可点时，向上找可点击的父节点；按屏幕占比排除整页大容器，避免点到广告容器触发跳转。 */
    private boolean click(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo n = node;
        int guard = 0;
        while (n != null && guard < 6) {
            if (n.isClickable()) {
                Rect b = new Rect();
                n.getBoundsInScreen(b);
                double screenArea = (double) screenW * screenH;
                double nodeArea = (double) b.width() * b.height();
                if (screenArea > 0 && nodeArea / screenArea > 0.25) {
                    // 超过四分之一屏幕视为大容器，继续往上找，找不到就不点
                    n = n.getParent();
                    guard++;
                    continue;
                }
                return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
            n = n.getParent();
            guard++;
        }
        return false;
    }

    private void traverse(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out) {
        if (node == null) return;
        out.add(node);
        for (int i = 0; i < node.getChildCount(); i++) {
            traverse(node.getChild(i), out);
        }
    }

    private String str(CharSequence c) {
        return c == null ? "" : c.toString();
    }

    private String readAll(InputStream in) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append('\n');
        br.close();
        return sb.toString();
    }
}