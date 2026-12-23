package com.wright.bark;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

public class HistoryStore {
    private static final String PREF = "bark";
    private static final String KEY = "history";

    public static class Item {
        public String title, body, url, group, icon;
        public long time;
    }

    public static synchronized void add(Context c, String title, String body, String url, String group, String icon) {
        try {
            JSONArray arr = loadRaw(c);
            JSONObject o = new JSONObject();
            o.put("title", title == null ? "" : title);
            o.put("body", body == null ? "" : body);
            o.put("url", url == null ? "" : url);
            o.put("group", group == null ? "" : group);
            o.put("icon", icon == null ? "" : icon);
            o.put("time", System.currentTimeMillis());
            JSONArray out = new JSONArray();
            out.put(o);
            for (int i = 0; i < arr.length() && i < 499; i++) out.put(arr.get(i));
            prefs(c).edit().putString(KEY, out.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static synchronized List<Item> list(Context c) {
        List<Item> r = new ArrayList<>();
        try {
            JSONArray arr = loadRaw(c);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Item it = new Item();
                it.title = o.optString("title"); it.body = o.optString("body");
                it.url = o.optString("url"); it.group = o.optString("group");
                it.icon = o.optString("icon"); it.time = o.optLong("time");
                r.add(it);
            }
        } catch (Exception ignored) {}
        return r;
    }

    public static synchronized void remove(Context c, int index) {
        try {
            JSONArray arr = loadRaw(c); JSONArray out = new JSONArray();
            for (int i = 0; i < arr.length(); i++) if (i != index) out.put(arr.get(i));
            prefs(c).edit().putString(KEY, out.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static synchronized void clear(Context c) {
        prefs(c).edit().remove(KEY).apply();
    }

    private static JSONArray loadRaw(Context c) throws Exception {
        String s = prefs(c).getString(KEY, "[]");
        return new JSONArray(s == null ? "[]" : s);
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }
}
