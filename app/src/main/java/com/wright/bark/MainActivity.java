package com.wright.bark;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * UI values ported from Finb/Bark (MIT) legacy (non-glass) branch:
 * HomeViewController / View/Home/* / Assets.xcassets Colors.
 */
public class MainActivity extends Activity {
    private static final String TAG = "BarkAndroid";
    private boolean dark;
    private int bg, card, codeBg, text, sub, tertiary, btnBg, border, divider;
    private FrameLayout content;
    private LinearLayout[] tabViews = new LinearLayout[3];
    private ImageView[] tabIcons = new ImageView[3];
    private TextView[] tabLabels = new TextView[3];
    private int tab = 0;
    private String token = "";
    private String tokenError = "";
    private boolean tokenLoading = false;
    private int exampleType = 0; // 0 GET 1 POST 2 JSON
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable tokenTimeout;

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }
    private int c(String hex) { return Color.parseColor(hex); }

    @Override
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        // Assets.xcassets/Colors exact values (light / dark)
        bg = dark ? c("#000000") : c("#F5F5F5");            // background
        card = dark ? c("#161616") : c("#FFFFFF");          // background_seconday
        codeBg = dark ? c("#202226") : c("#F1F3F6");        // home_code_panel
        text = dark ? c("#F5F5F5") : c("#212121");          // grey_darken4
        sub = dark ? c("#BDBDBD") : c("#757575");           // grey_darken1
        tertiary = dark ? c("#757575") : c("#BDBDBD");      // grey_lighten1
        btnBg = dark ? c("#1C1F24") : c("#F7F8FA");         // home_legacy_button
        border = dark ? c("#35383E") : c("#D6DAE1");        // home_legacy_border
        divider = dark ? c("#30333A") : c("#D9DDE3");       // home_divider
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(card);
        if (!dark) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        BarkMessagingService.ensureChannel(this);
        token = HistoryStore.prefs(this).getString("token", "");
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        buildRoot();
        showTab(0);
        fetchToken();
    }

    @Override protected void onResume() { super.onResume(); if (content != null) showTab(tab); }

    // ---------- FCM token ----------
    private void fetchToken() {
        if (tokenLoading) return;
        tokenLoading = true;
        tokenError = "";
        if (tokenTimeout != null) handler.removeCallbacks(tokenTimeout);
        tokenTimeout = () -> {
            if (tokenLoading && token.isEmpty()) {
                tokenLoading = false;
                tokenError = "获取超时（15 秒无响应），多为 GMS 连不上 FCM 服务器，检查网络/代理后点此重试";
                Log.w(TAG, "FCM getToken timeout");
                if (tab == 0 && content != null) showTab(0);
            }
        };
        handler.postDelayed(tokenTimeout, 15000);
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this);
                Log.w(TAG, "FirebaseApp was not auto-initialized, initialized manually");
            }
            FirebaseMessaging.getInstance().getToken()
                    .addOnSuccessListener(t -> {
                        tokenLoading = false;
                        handler.removeCallbacks(tokenTimeout);
                        if (t != null && !t.isEmpty()) {
                            token = t;
                            tokenError = "";
                            HistoryStore.prefs(this).edit().putString("token", token).apply();
                            Log.i(TAG, "FCM token ok, len=" + token.length());
                        } else {
                            tokenError = "FCM 返回空 Token，点此重试";
                            Log.w(TAG, "FCM token empty");
                        }
                        if (tab == 0 && content != null) showTab(0);
                    })
                    .addOnFailureListener(e -> {
                        tokenLoading = false;
                        handler.removeCallbacks(tokenTimeout);
                        tokenError = "获取失败：" + e.getClass().getSimpleName()
                                + (e.getMessage() != null ? " " + e.getMessage() : "") + "，点此重试";
                        Log.e(TAG, "FCM getToken failed", e);
                        if (tab == 0 && content != null) showTab(0);
                    });
        } catch (Exception e) {
            tokenLoading = false;
            handler.removeCallbacks(tokenTimeout);
            tokenError = "初始化失败：" + e.getMessage() + "，点此重试";
            Log.e(TAG, "FCM init failed", e);
        }
    }

    // ---------- helpers ----------
    private GradientDrawable round(int color, float radius, boolean stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        if (stroke) g.setStroke(Math.max(1, dp(0.5f)), border);
        return g;
    }

    /** Text size in DIP (not SP) so system font-scale does not blow up the layout. */
    private TextView tv(String s, float size, int color, int weight) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        if (weight == 2) t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        else if (weight == 1) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private ImageView icon(int res, int sizeDp, int tint) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(res);
        iv.setImageTintList(ColorStateList.valueOf(tint));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return iv;
    }

    private LinearLayout cardBox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(card, 22, true)); // GlassView legacy: radius 22 + hairline border
        l.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = dp(16);
        l.setLayoutParams(p);
        return l;
    }

    private View spacerW(int w) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(w), 1));
        return v;
    }

    /** HomeFlatButton legacy: bg legacyButton, radius 18, hairline, padding 12/14, spacing 7, title left icon right. */
    private LinearLayout flatButton(String title, int iconRes, View.OnClickListener click) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.HORIZONTAL);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setBackground(round(btnBg, 18, true));
        b.setPadding(dp(14), 0, dp(14), 0);
        b.setLayoutParams(new LinearLayout.LayoutParams(0, dp(44), 1f));
        TextView label = tv(title, 15, text, 0); // subheadline
        b.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (iconRes != 0) b.addView(icon(iconRes, 18, text));
        b.setOnClickListener(click);
        return b;
    }

    // ---------- root / tab bar ----------
    private void buildRoot() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout barWrap = new LinearLayout(this);
        barWrap.setOrientation(LinearLayout.VERTICAL);
        barWrap.setBackgroundColor(card);
        View line = new View(this);
        line.setBackgroundColor(dark ? c("#424242") : c("#EEEEEE")); // grey_lighten3
        barWrap.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f))));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(12), dp(6), dp(12), dp(6));
        // Tab icons from Bark repo: baseline_gite / Icon.history / baseline_manage_accounts
        int[] icons = {R.drawable.ic_tab_service, R.drawable.ic_history, R.drawable.ic_tab_settings};
        String[] names = {"服务器", "历史消息", "设置"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, dp(5), 0, dp(5));
            ImageView iv = icon(icons[i], 24, c("#9E9E9E"));
            TextView label = tv(names[i], 11, c("#9E9E9E"), 0);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, dp(2), 0, 0);
            item.addView(iv);
            item.addView(label);
            item.setOnClickListener(v -> showTab(idx));
            tabViews[i] = item; tabIcons[i] = iv; tabLabels[i] = label;
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), 1f);
            if (i > 0) p.leftMargin = dp(8);
            bar.addView(item, p);
        }
        barWrap.addView(bar);
        root.addView(barWrap);

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            content.setPadding(0, top, 0, 0);
            barWrap.setPadding(0, 0, 0, Math.max(bottom, dp(6)));
            return insets;
        });
        setContentView(root);
    }

    private void showTab(int idx) {
        tab = idx;
        int sel = text;              // tabBar.tintColor = grey.darken4
        int unsel = c("#9E9E9E");    // grey_base
        int capsule = dark ? c("#2C2C2E") : c("#E9E9EB");
        for (int i = 0; i < 3; i++) {
            boolean s = i == idx;
            tabIcons[i].setImageTintList(ColorStateList.valueOf(s ? sel : unsel));
            tabLabels[i].setTextColor(s ? sel : unsel);
            tabViews[i].setBackground(s ? round(capsule, 26, false) : null);
        }
        content.removeAllViews();
        if (idx == 0) content.addView(homePage());
        else if (idx == 1) content.addView(historyPage());
        else content.addView(settingsPage());
    }

    private ScrollView page(LinearLayout inner) {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(bg);
        sv.setClipToPadding(false);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16), dp(8), dp(16), dp(32));
        sv.addView(inner);
        return sv;
    }

    /** Large title row: title left, 40dp round add button right (HomeViewController newButton). */
    private View headerRow(String title, boolean showAdd) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = tv(title, 34, text, 2);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (showAdd) {
            FrameLayout add = new FrameLayout(this);
            add.setBackground(round(card, 20, true));
            ImageView iv = icon(R.drawable.ic_add, 22, text);
            FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER);
            add.addView(iv, ip);
            add.setOnClickListener(v -> Toast.makeText(this, "添加服务器：当前 FCM 通道", Toast.LENGTH_SHORT).show());
            row.addView(add, new LinearLayout.LayoutParams(dp(40), dp(40)));
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(8); p.bottomMargin = dp(16);
        row.setLayoutParams(p);
        return row;
    }

    // ---------- home ----------
    private View homePage() {
        LinearLayout inner = new LinearLayout(this);
        inner.addView(headerRow("api.day.app", true));
        inner.addView(permissionCard());
        inner.addView(exampleCard());
        inner.addView(settingsEntryCard());
        inner.addView(documentsCard());
        return page(inner);
    }

    private View permissionCard() {
        boolean granted = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        LinearLayout perm = cardBox();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // 44dp circle, icon inset 12 (HomePermissionCard)
        FrameLayout circle = new FrameLayout(this);
        int circleBg = granted
                ? (dark ? c("#12351C") : c("#E2F5E5"))   // systemGreen 12%
                : (dark ? c("#5C3C0F") : c("#FFEED6"));  // legacyAccentOrange
        GradientDrawable cg = new GradientDrawable();
        cg.setShape(GradientDrawable.OVAL);
        cg.setColor(circleBg);
        circle.setBackground(cg);
        ImageView bell = icon(R.drawable.ic_bell, 20, granted ? c("#34C759") : c("#FF9500"));
        circle.addView(bell, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        row.addView(circle, new LinearLayout.LayoutParams(dp(44), dp(44)));

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(12), 0, 0, 0);
        labels.addView(tv(granted ? "通知权限已开启" : "通知权限未开启", 17, text, 1));
        TextView detail = tv(granted ? "现在可以正常接收消息推送" : "开启后才能收到推送通知", 13, sub, 0);
        detail.setPadding(0, dp(2), 0, 0);
        labels.addView(detail);
        row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (!granted) {
            TextView go = tv("去设置", 15, c("#FF9500"), 1);
            go.setGravity(Gravity.CENTER);
            go.setBackground(round(btnBg, 18, true));
            go.setPadding(dp(14), 0, dp(14), 0);
            go.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)));
            go.setOnClickListener(v -> {
                if (Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
                }
                Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                startActivity(i);
            });
            row.addView(go);
        }
        perm.addView(row);
        return perm;
    }

    private String exampleCode() {
        String key = token.isEmpty() ? "<设备Key>" : token.substring(0, Math.min(22, token.length()));
        if (exampleType == 1) {
            return "curl -X POST https://api.day.app/push \\\n"
                    + "  -H \"Content-Type: application/json\" \\\n"
                    + "  -d '{\"device_key\":\"" + key + "\",\"title\":\"title\",\"body\":\"body\",\"group\":\"example\",\"ttl\":600}'";
        } else if (exampleType == 2) {
            return "{\n  \"device_key\": \"" + key + "\",\n  \"title\": \"title\",\n  \"body\": \"body\",\n  \"group\": \"example\",\n  \"ttl\": 600\n}";
        }
        return "curl -X GET https://api.day.app/" + key + "/title/body?group=example&ttl=600";
    }

    private CharSequence highlighted(String code) {
        SpannableString sp = new SpannableString(code);
        // CodeHighlighter colors: command #8250DF / flag #CF222E (light)
        int cmd = dark ? c("#D2A8FF") : c("#8250DF");
        int flag = dark ? c("#FF7B72") : c("#CF222E");
        int i = code.indexOf("curl");
        if (i >= 0) sp.setSpan(new ForegroundColorSpan(cmd), i, i + 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int j = code.indexOf("-X");
        if (j >= 0) sp.setSpan(new ForegroundColorSpan(flag), j, j + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int h = code.indexOf("-H");
        if (h >= 0) sp.setSpan(new ForegroundColorSpan(flag), h, h + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int d = code.indexOf("-d");
        if (d >= 0) sp.setSpan(new ForegroundColorSpan(flag), d, d + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sp;
    }

    private View exampleCard() {
        LinearLayout ex = cardBox();
        ex.addView(tv("使用示例", 17, text, 1));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(round(codeBg, 14, false));
        panel.setPadding(dp(14), dp(10), dp(14), dp(14));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pp.topMargin = dp(14); pp.bottomMargin = dp(14);
        panel.setLayoutParams(pp);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView bash = tv("bash", 10, sub, 1);
        bash.setTypeface(Typeface.MONOSPACE);
        top.addView(bash, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String[] types = {"GET", "POST", "JSON"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView seg = tv(types[i], 11, i == exampleType ? text : tertiary, 1);
            seg.setTypeface(Typeface.MONOSPACE);
            seg.setPadding(dp(7), dp(6), dp(7), dp(6));
            seg.setOnClickListener(v -> { exampleType = idx; showTab(0); });
            top.addView(seg);
        }
        panel.addView(top);

        TextView code = new TextView(this);
        code.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        code.setTypeface(Typeface.MONOSPACE);
        code.setTextColor(text);
        code.setIncludeFontPadding(false);
        code.setLineSpacing(0, 1.25f);
        code.setPadding(0, dp(6), 0, 0);
        if (!tokenError.isEmpty() && token.isEmpty()) {
            code.setText(tokenError);
            code.setTextColor(c("#CF222E"));
            panel.setOnClickListener(v -> { fetchToken(); showTab(0); });
        } else if (token.isEmpty()) {
            code.setText(highlighted(exampleCode()) + "\n\n正在获取 FCM Token…");
        } else {
            code.setText(highlighted(exampleCode()));
        }
        panel.addView(code);
        ex.addView(panel);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        // HomeSplitButton: title left padding14, separator, menu width42 chevron.down
        LinearLayout copyBtn = new LinearLayout(this);
        copyBtn.setOrientation(LinearLayout.HORIZONTAL);
        copyBtn.setGravity(Gravity.CENTER_VERTICAL);
        copyBtn.setBackground(round(btnBg, 18, true));
        copyBtn.setLayoutParams(new LinearLayout.LayoutParams(0, dp(44), 1f));
        TextView copyLabel = tv("复制", 15, text, 0);
        copyLabel.setPadding(dp(14), 0, 0, 0);
        copyBtn.addView(copyLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View sep = new View(this);
        sep.setBackgroundColor(divider);
        LinearLayout.LayoutParams sepP = new LinearLayout.LayoutParams(Math.max(1, dp(0.5f)), dp(20));
        copyBtn.addView(sep, sepP);
        FrameLayout menu = new FrameLayout(this);
        ImageView chev = icon(R.drawable.ic_chevron_down, 18, text);
        menu.addView(chev, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        copyBtn.addView(menu, new LinearLayout.LayoutParams(dp(42), dp(44)));
        copyBtn.setOnClickListener(v -> {
            if (token.isEmpty()) {
                Toast.makeText(this, tokenError.isEmpty() ? "Token 还没获取到" : "Token 获取失败，点代码区重试", Toast.LENGTH_SHORT).show();
                return;
            }
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("bark-token", token));
                Toast.makeText(this, "已复制设备 Key", Toast.LENGTH_SHORT).show();
            }
        });
        row.addView(copyBtn);
        row.addView(spacerW(10));
        row.addView(flatButton("发送测试", R.drawable.ic_send, v -> {
            HistoryStore.add(this, "Bark 测试", "这是一条测试推送", "", "", "");
            BarkMessagingService.showNotification(this, "Bark 测试", "这是一条测试推送", "", "");
            Toast.makeText(this, "已发送测试通知", Toast.LENGTH_SHORT).show();
        }));
        ex.addView(row);
        return ex;
    }

    private View settingsEntryCard() {
        LinearLayout set = cardBox();
        // HomeSettingsCard: rows 44, icon container 32 radius8, icon 18, spacing 4, divider indent 44
        Object[][] rows = {
                {"服务器列表", R.drawable.ic_server, c("#007AFF"), dark ? "#0F345C" : "#D6EAFF"},
                {"加密设置", R.drawable.ic_key, c("#30B0C7"), dark ? "#1E444B" : "#DEF2F6"},
                {"自定义铃声", R.drawable.ic_speaker, c("#FF9500"), dark ? "#5C3C0F" : "#FFEED6"},
        };
        for (int i = 0; i < rows.length; i++) {
            final String name = (String) rows[i][0];
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
            FrameLayout box = new FrameLayout(this);
            box.setBackground(round(c((String) rows[i][3]), 8, false));
            ImageView iv = icon((Integer) rows[i][1], 18, (Integer) rows[i][2]);
            box.addView(iv, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
            r.addView(box, new LinearLayout.LayoutParams(dp(32), dp(32)));
            TextView label = tv(name, 17, text, 0);
            label.setPadding(dp(12), 0, 0, 0);
            r.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.addView(icon(R.drawable.ic_chevron_right, 16, tertiary));
            r.setOnClickListener(v -> Toast.makeText(this, name + "：FCM 通道", Toast.LENGTH_SHORT).show());
            set.addView(r);
            if (i < rows.length - 1) {
                View d = new View(this);
                d.setBackgroundColor(divider);
                LinearLayout.LayoutParams dp2 = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f)));
                dp2.leftMargin = dp(44);
                dp2.topMargin = dp(2); dp2.bottomMargin = dp(2);
                d.setLayoutParams(dp2);
                set.addView(d);
            }
        }
        return set;
    }

    private View documentsCard() {
        LinearLayout doc = cardBox();
        doc.addView(tv("文档与示例", 17, text, 1));
        TextView dd = tv("查看推送参数和常见问题", 15, sub, 0);
        dd.setPadding(0, dp(6), 0, dp(14));
        doc.addView(dd);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(flatButton("推送参数", R.drawable.ic_book,
                v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://bark.day.app")))));
        row.addView(spacerW(10));
        row.addView(flatButton("常见问题", R.drawable.ic_help,
                v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://bark.day.app")))));
        doc.addView(row);
        return doc;
    }

    // ---------- history ----------
    private View historyPage() {
        LinearLayout inner = new LinearLayout(this);
        inner.addView(headerRow("历史消息", false));
        List<HistoryStore.Item> items = HistoryStore.list(this);
        if (items.isEmpty()) inner.addView(tv("暂无消息", 15, sub, 0));
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
        for (int i = 0; i < items.size(); i++) {
            final int idx = i;
            HistoryStore.Item it = items.get(i);
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setBackground(round(card, 10, true));
            c.setPadding(dp(12), dp(16), dp(12), dp(16));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.bottomMargin = dp(10);
            c.setLayoutParams(p);
            if (it.group != null && !it.group.isEmpty())
                c.addView(tv(it.group, 11, c("#2196F3"), 1));
            c.addView(tv(it.title == null || it.title.isEmpty() ? "Bark" : it.title, 16, text, 1));
            if (it.body != null && !it.body.isEmpty()) {
                TextView b = tv(it.body, 14, text, 0);
                b.setPadding(0, dp(6), 0, 0);
                c.addView(b);
            }
            TextView d = tv(fmt.format(new Date(it.time)), 11, c("#9E9E9E"), 1);
            d.setPadding(0, dp(12), 0, 0);
            c.addView(d);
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
            LinearLayout clear = flatButton("清空历史", R.drawable.ic_delete,
                    v -> { HistoryStore.clear(this); showTab(1); });
            clear.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
            inner.addView(clear);
        }
        return page(inner);
    }

    // ---------- settings ----------
    private LinearLayout settingRow(String left, String right, boolean blue) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        r.setPadding(dp(13), 0, dp(13), 0);
        r.addView(tv(left, 17, blue ? (dark ? c("#42A5F5") : c("#1E88E5")) : text, 0),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (right != null) r.addView(tv(right, 15, sub, 0));
        return r;
    }

    private LinearLayout groupCard() {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(round(card, 10, true));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(8); p.bottomMargin = dp(16);
        g.setLayoutParams(p);
        return g;
    }

    private View rowDivider() {
        View d = new View(this);
        d.setBackgroundColor(dark ? c("#424242") : c("#EEEEEE"));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.5f)));
        p.leftMargin = dp(13);
        d.setLayoutParams(p);
        return d;
    }

    private View settingsPage() {
        LinearLayout inner = new LinearLayout(this);
        inner.addView(headerRow("设置", false));
        int count = HistoryStore.list(this).size();

        inner.addView(tv("历史消息", 12, sub, 0));
        LinearLayout g1 = groupCard();
        g1.addView(settingRow("已保存", count + " 条", false));
        inner.addView(g1);

        inner.addView(tv("信息", 12, sub, 0));
        LinearLayout g2 = groupCard();
        String masked = token.length() > 12
                ? token.substring(0, 6) + "…" + token.substring(token.length() - 6)
                : (token.isEmpty() ? (tokenError.isEmpty() ? "获取中" : "获取失败") : token);
        LinearLayout tokenRow = settingRow("Device Token", masked, false);
        tokenRow.setOnClickListener(v -> {
            if (!token.isEmpty()) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("bark-token", token));
                Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
            } else { fetchToken(); Toast.makeText(this, "重新获取中", Toast.LENGTH_SHORT).show(); }
        });
        g2.addView(tokenRow);
        g2.addView(rowDivider());
        g2.addView(settingRow("通道", "FCM", false));
        inner.addView(g2);

        inner.addView(tv("其他", 12, sub, 0));
        LinearLayout g3 = groupCard();
        LinearLayout doc = settingRow("文档", "›", false);
        doc.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://bark.day.app"))));
        g3.addView(doc);
        g3.addView(rowDivider());
        LinearLayout src = settingRow("源代码", "›", false);
        src.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://github.com/zhuzihao130619-tech/bark-android"))));
        g3.addView(src);
        inner.addView(g3);

        TextView foot = tv("Bark Android 1.0.1\nMIT License", 12, sub, 0);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, dp(24), 0, 0);
        inner.addView(foot);
        return page(inner);
    }
}
