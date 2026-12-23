package com.wright.bark;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.google.firebase.messaging.FirebaseMessaging;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private boolean dark;
    private int bg, card, codeBg, text, sub, btnBg, selected, unselected;
    private FrameLayout content;
    private TextView[] tabViews = new TextView[3];
    private int tab = 0;
    private String token = "";

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    @Override
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        bg = dark ? Color.parseColor("#000000") : Color.parseColor("#F5F5F5");
        card = dark ? Color.parseColor("#161616") : Color.WHITE;
        codeBg = dark ? Color.parseColor("#202226") : Color.parseColor("#F1F3F6");
        text = dark ? Color.parseColor("#F5F5F5") : Color.parseColor("#212121");
        sub = dark ? Color.parseColor("#BDBDBD") : Color.parseColor("#757575");
        btnBg = dark ? Color.parseColor("#1C1F24") : Color.parseColor("#F7F8FA");
        selected = dark ? Color.parseColor("#F5F5F5") : Color.parseColor("#212121");
        unselected = Color.parseColor("#9E9E9E");
        BarkMessagingService.ensureChannel(this);
        token = HistoryStore.prefs(this).getString("token", "");
        fetchToken();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        buildRoot();
        showTab(0);
    }

    @Override protected void onResume() { super.onResume(); if (content != null) showTab(tab); }

    private void fetchToken() {
        try {
            FirebaseMessaging.getInstance().getToken().addOnCompleteListener(t -> {
                if (t.isSuccessful() && t.getResult() != null) {
                    token = t.getResult();
                    HistoryStore.prefs(this).edit().putString("token", token).apply();
                    if (tab == 0 && content != null) showTab(0);
                }
            });
        } catch (Exception ignored) {}
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(radius));
        return g;
    }

    private TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private LinearLayout cardBox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(card, 22));
        l.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = dp(16);
        l.setLayoutParams(p);
        return l;
    }

    private Button btn(String s) {
        Button b = new Button(this);
        b.setText(s); b.setTextSize(15); b.setTextColor(text);
        b.setBackground(round(btnBg, 18));
        b.setAllCaps(false);
        b.setLayoutParams(new LinearLayout.LayoutParams(0, dp(44), 1f));
        return b;
    }

    private void buildRoot() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(card);
        bar.setPadding(0, dp(6), 0, dp(10));
        String[] names = {"服务", "历史消息", "设置"};
        String[] icons = {"◉", "☰", "⚙"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView t = tv(icons[i] + "\n" + names[i], 11, unselected, false);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(v -> showTab(idx));
            tabViews[i] = t;
            bar.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(bar);
        setContentView(root);
    }

    private ScrollView page(LinearLayout inner) {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(bg);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(16), dp(16), dp(32));
        sv.addView(inner);
        return sv;
    }

    private TextView header(String s) {
        TextView t = tv(s, 28, text, true);
        t.setPadding(0, dp(8), 0, dp(16));
        return t;
    }

    private void showTab(int idx) {
        tab = idx;
        for (int i = 0; i < 3; i++) tabViews[i].setTextColor(i == idx ? selected : unselected);
        content.removeAllViews();
        if (idx == 0) content.addView(homePage());
        else if (idx == 1) content.addView(historyPage());
        else content.addView(settingsPage());
    }

    private View homePage() {
        LinearLayout inner = new LinearLayout(this);
        inner.addView(header("Bark"));
        // 权限卡
        LinearLayout perm = cardBox();
        boolean granted = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        perm.addView(tv(granted ? "通知权限已开启" : "通知权限未开启", 17, text, true));
        TextView pd = tv(granted ? "推送可以正常弹出" : "开启后才能收到推送通知", 13, sub, false);
        pd.setPadding(0, dp(6), 0, dp(12)); perm.addView(pd);
        if (!granted) {
            LinearLayout row = new LinearLayout(this);
            Button ask = btn("申请权限");
            ask.setOnClickListener(v -> {
                if (Build.VERSION.SDK_INT >= 33)
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            });
            Button go = btn("去设置");
            go.setOnClickListener(v -> {
                Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                startActivity(i);
            });
            row.addView(ask); View sp = new View(this); sp.setLayoutParams(new LinearLayout.LayoutParams(dp(10), 1));
            row.addView(sp); row.addView(go);
            perm.addView(row);
        }
        inner.addView(perm);
        // 示例卡
        LinearLayout ex = cardBox();
        ex.addView(tv("设备 Key", 17, text, true));
        TextView code = tv(token.isEmpty() ? "正在获取 FCM Token…" : token, 12, text, false);
        code.setTypeface(Typeface.MONOSPACE);
        code.setBackground(round(codeBg, 14));
        code.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.topMargin = dp(14); cp.bottomMargin = dp(14);
        code.setLayoutParams(cp);
        ex.addView(code);
        LinearLayout row2 = new LinearLayout(this);
        Button copy = btn("复制");
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && !token.isEmpty()) {
                cm.setPrimaryClip(ClipData.newPlainText("bark-token", token));
                Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
            }
        });
        Button test = btn("测试推送");
        test.setOnClickListener(v -> {
            HistoryStore.add(this, "Bark 测试", "这是一条测试推送", "", "", "");
            BarkMessagingService.showNotification(this, "Bark 测试", "这是一条测试推送", "", "");
        });
        row2.addView(copy); View sp2 = new View(this); sp2.setLayoutParams(new LinearLayout.LayoutParams(dp(10), 1));
        row2.addView(sp2); row2.addView(test);
        ex.addView(row2);
        inner.addView(ex);
        // 设置入口卡
        LinearLayout set = cardBox();
        String[][] rows = {{"服务器", "#D6EAFF"}, {"加密", "#DEF2F6"}, {"铃声", "#FFEED6"}};
        for (int i = 0; i < rows.length; i++) {
            final String name = rows[i][0];
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setMinimumHeight(dp(44));
            TextView ic = tv("●", 18, Color.parseColor("#2196F3"), false);
            ic.setGravity(Gravity.CENTER);
            ic.setBackground(round(dark ? Color.parseColor("#0F345C") : Color.parseColor(rows[i][1]), 8));
            r.addView(ic, new LinearLayout.LayoutParams(dp(32), dp(32)));
            TextView label = tv(name, 17, text, false);
            label.setPadding(dp(12), 0, 0, 0);
            r.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.addView(tv("›", 20, unselected, false));
            r.setOnClickListener(v -> Toast.makeText(this, name + "：FCM 通道", Toast.LENGTH_SHORT).show());
            set.addView(r);
        }
        inner.addView(set);
        // 文档卡
        LinearLayout doc = cardBox();
        doc.addView(tv("文档", 17, text, true));
        TextView dd = tv("查看 Bark 推送接口用法", 15, sub, false);
        dd.setPadding(0, dp(6), 0, dp(14)); doc.addView(dd);
        LinearLayout row3 = new LinearLayout(this);
        Button d1 = btn("使用文档");
        d1.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://bark.day.app"))));
        Button d2 = btn("源代码");
        d2.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Finb/Bark"))));
        row3.addView(d1); View sp3 = new View(this); sp3.setLayoutParams(new LinearLayout.LayoutParams(dp(10), 1));
        row3.addView(sp3); row3.addView(d2);
        doc.addView(row3);
        inner.addView(doc);
        return page(inner);
    }

    private View historyPage() {
        LinearLayout inner = new LinearLayout(this);
        inner.addView(header("历史消息"));
        List<HistoryStore.Item> items = HistoryStore.list(this);
        if (items.isEmpty()) {
            inner.addView(tv("暂无消息", 15, sub, false));
        }
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
        for (int i = 0; i < items.size(); i++) {
            final int idx = i;
            HistoryStore.Item it = items.get(i);
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setBackground(round(card, 10));
            c.setPadding(dp(12), dp(16), dp(12), dp(16));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.bottomMargin = dp(10); c.setLayoutParams(p);
            if (it.group != null && !it.group.isEmpty())
                c.addView(tv(it.group, 11, Color.parseColor("#2196F3"), true));
            c.addView(tv(it.title == null || it.title.isEmpty() ? "Bark" : it.title, 16, text, true));
            if (it.body != null && !it.body.isEmpty()) {
                TextView b = tv(it.body, 14, text, false);
                b.setPadding(0, dp(6), 0, 0); c.addView(b);
            }
            TextView d = tv(fmt.format(new Date(it.time)), 11, unselected, false);
            d.setPadding(0, dp(12), 0, 0); c.addView(d);
            c.setOnClickListener(v -> {
                if (it.url != null && !it.url.isEmpty())
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(it.url)));
            });
            c.setOnLongClickListener(v -> {
                HistoryStore.remove(this, idx);
                Toast.makeText(this, "已删除", Toast.LENGTH_SHORT).show();
                showTab(1);
                return true;
            });
            inner.addView(c);
        }
        if (!items.isEmpty()) {
            Button clear = btn("清空历史");
            clear.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
            clear.setOnClickListener(v -> { HistoryStore.clear(this); showTab(1); });
            inner.addView(clear);
        }
        return page(inner);
    }

    private LinearLayout settingRow(String left, String right) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(44));
        r.setPadding(dp(13), 0, dp(13), 0);
        r.addView(tv(left, 17, text, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (right != null) r.addView(tv(right, 15, sub, false));
        return r;
    }

    private View settingsPage() {
        LinearLayout inner = new LinearLayout(this);
        inner.addView(header("设置"));
        int count = HistoryStore.list(this).size();
        inner.addView(tv("历史消息", 12, sub, false));
        LinearLayout g1 = cardBox(); g1.setPadding(0, 0, 0, 0);
        ((LinearLayout.LayoutParams) g1.getLayoutParams()).topMargin = dp(8);
        g1.setBackground(round(card, 10));
        g1.addView(settingRow("已保存", count + " 条"));
        inner.addView(g1);
        inner.addView(tv("信息", 12, sub, false));
        LinearLayout g2 = cardBox(); g2.setPadding(0, 0, 0, 0);
        ((LinearLayout.LayoutParams) g2.getLayoutParams()).topMargin = dp(8);
        g2.setBackground(round(card, 10));
        String masked = token.length() > 12
                ? token.substring(0, 6) + "…" + token.substring(token.length() - 6) : token;
        g2.addView(settingRow("Device Token", masked.isEmpty() ? "获取中" : masked));
        g2.addView(settingRow("通道", "FCM"));
        inner.addView(g2);
        inner.addView(tv("其他", 12, sub, false));
        LinearLayout g3 = cardBox(); g3.setPadding(0, 0, 0, 0);
        ((LinearLayout.LayoutParams) g3.getLayoutParams()).topMargin = dp(8);
        g3.setBackground(round(card, 10));
        LinearLayout doc = settingRow("文档", "›");
        doc.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://bark.day.app"))));
        g3.addView(doc);
        LinearLayout src = settingRow("源代码", "›");
        src.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://github.com/zhuzihao130619-tech/bark-android"))));
        g3.addView(src);
        inner.addView(g3);
        TextView foot = tv("Bark Android 1.0.0\nMIT License", 12, sub, false);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, dp(24), 0, 0);
        inner.addView(foot);
        return page(inner);
    }
}
