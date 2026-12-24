package ir.bazarban.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** کار پس‌زمینه: گرفتن قیمت، به‌روزرسانی ویجت‌ها و اعلان جهش قیمت. */
final class Bazar {
    private Bazar() {}

    private static final String RAW = "https://raw.githubusercontent.com/alirezahasheminezhad/Bazarban/";
    private static final String MIRROR = "https://bazarban-data.ezaccess14ea188.workers.dev/";
    private static final String CHANNEL = "jump";
    static final int JOB_PERIODIC = 1, JOB_NOW = 2;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("bazarban", Context.MODE_PRIVATE);
    }

    static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        ComponentName svc = new ComponentName(c, RefreshJob.class);
        // فقط اگر قبلاً زمان‌بندی نشده؛ وگرنه هر بار باز کردن برنامه شمارش را از صفر می‌کرد
        for (JobInfo j : js.getAllPendingJobs()) if (j.getId() == JOB_PERIODIC) return;
        js.schedule(new JobInfo.Builder(JOB_PERIODIC, svc)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(15 * 60 * 1000L)
                .setPersisted(true)
                .build());
    }

    static void refreshSoon(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        js.schedule(new JobInfo.Builder(JOB_NOW, new ComponentName(c, RefreshJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setOverrideDeadline(10_000)
                .build());
    }

    /* ---------- دریافت: فقط وقتی فایل عوض شده دانلود می‌شود (ETag)، هر فایل جدا ---------- */
    private static String get(Context c, String path) {
        SharedPreferences p = prefs(c);
        for (String base : new String[]{RAW, MIRROR}) {
            HttpURLConnection h = null;
            try {
                h = (HttpURLConnection) new URL(base + path).openConnection();
                h.setConnectTimeout(8000);
                h.setReadTimeout(8000);
                String etag = p.getString("etag:" + base + path, null);
                if (etag != null && p.contains("body:" + path)) h.setRequestProperty("If-None-Match", etag);
                int code = h.getResponseCode();
                if (code == 304) return p.getString("body:" + path, null);
                if (code != 200) continue;
                try (InputStream in = h.getInputStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                    String body = out.toString("UTF-8");
                    new JSONObject(body);  // پاسخ خراب ذخیره نشود
                    p.edit().putString("body:" + path, body)
                            .putString("etag:" + base + path, h.getHeaderField("ETag")).apply();
                    return body;
                }
            } catch (Exception e) {
                // مسیر بعدی
            } finally {
                if (h != null) h.disconnect();
            }
        }
        return p.getString("body:" + path, null);
    }

    static void refresh(Context c) {
        String data = get(c, "data/data.json");
        String config = get(c, "main/config.json");
        if (data == null) return;
        try {
            JSONObject d = new JSONObject(data);
            JSONObject cfg = config == null ? new JSONObject() : new JSONObject(config);
            updateWidgets(c, d, cfg);
            checkJumps(c, d);
        } catch (Exception e) {
            android.util.Log.w("bazarban", e);
        }
    }

    /* ---------- محاسبه ---------- */
    private static String fa(double v, int digits) {
        if (!(v > 0)) return "—";
        NumberFormat f = NumberFormat.getNumberInstance(new Locale("fa", "IR"));
        f.setMaximumFractionDigits(digits);
        return f.format(v);
    }

    private static JSONObject lastHistory(JSONObject d) {
        JSONArray h = d.optJSONArray("history");
        for (int i = h == null ? -1 : h.length() - 1; i >= 0; i--) {
            JSONObject x = h.optJSONObject(i);
            if (x != null && x.optDouble("r", 0) > 0) return x;
        }
        return null;
    }

    /** نرخ نهایی ربات (آخرین سطر تاریخچه)، وگرنه دلار ارزدیجیتال. */
    private static double rate(JSONObject d) {
        JSONObject h = lastHistory(d);
        return h != null ? h.optDouble("r") : d.optDouble("usd_toman", 0);
    }

    private static JSONObject item(JSONObject d, String id) {
        JSONObject fx = d.optJSONObject("fx");
        JSONArray items = fx == null ? null : fx.optJSONArray("items");
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONObject x = items.optJSONObject(i);
            if (x != null && id.equals(x.optString("id"))) return x;
        }
        return null;
    }

    private static double avg(JSONObject d, String id) {
        JSONObject x = item(d, id);
        return x == null ? 0 : x.optDouble("avg", 0);
    }

    /** همان model() برنامه: قیمت تمام‌شده‌ی هر کیلو. */
    private static double perKg(Context c, JSONObject cfg, String key, double price, double rate) {
        try {
            JSONObject calc = null;
            String local = prefs(c).getString("calc", null);
            if (local != null) calc = new JSONObject(local).optJSONObject(key);
            if (calc == null) calc = cfg.getJSONObject("products").getJSONObject(key);
            double tons = calc.optDouble("tons", 0), cnt = calc.optDouble("cnt", 0), wt = tons * cnt;
            if (!(wt > 0) || !(price > 0) || !(rate > 0)) return 0;
            double goods = price * wt;
            double extra = calc.optInt("oon", 0) != 0
                    ? goods * calc.optDouble("opct", 0) / 100 + calc.optDouble("ofix", 0) * cnt : 0;
            double base = (goods + extra) * rate, total = base;
            JSONArray costs = calc.optJSONArray("costs");
            for (int i = 0; costs != null && i < costs.length(); i++) {
                JSONObject x = costs.getJSONObject(i);
                if (x.optInt("on", 0) == 0) continue;
                double v = x.optDouble("v", 0);
                String t = x.optString("t");
                total += t.equals("pct") ? base * v / 100 : t.equals("cont") ? v * cnt
                        : t.equals("ton") ? v * wt : t.equals("kg") ? v * wt * 1000 : v;
            }
            return total / wt / 1000;
        } catch (Exception e) {
            return 0;
        }
    }

    /* ---------- چهار برآورد دلار (همان computeRate برنامه) ---------- */
    private static double live(JSONArray rows, String group, java.util.Set<String> off) {
        java.util.Map<String, Double> seen = new java.util.LinkedHashMap<>();
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject x = rows.optJSONObject(i);
            if (x == null) continue;
            String s = x.optString("s");
            double v = x.optDouble("v", 0);
            if (v > 0 && !off.contains("fx|" + group + "|" + s) && !seen.containsKey(s)) seen.put(s, v);
        }
        double[] a = new double[seen.size()];
        int n = 0;
        for (double v : seen.values()) a[n++] = v;
        return Jump.trimmedMean(a);
    }

    /** دلار، تتر، از درهم، از بیت‌کوین؛ منابع خاموش‌شده در تنظیمات حساب نمی‌شوند. */
    private static double[] estimates(JSONObject d, JSONObject cfg) {
        java.util.Set<String> off = new java.util.HashSet<>();
        JSONArray o = cfg.optJSONArray("off");
        for (int i = 0; o != null && i < o.length(); i++) off.add(o.optString(i));
        JSONObject s = cfg.optJSONObject("fx");
        if (s == null) s = new JSONObject();
        double[] e = new double[4];
        String[] direct = {"usd", "usdt", "aed"};
        for (int i = 0; i < direct.length; i++) {
            JSONObject x = item(d, direct[i]);
            if (x != null && s.optBoolean(direct[i], true)) e[i] = live(x.optJSONArray("sources"), direct[i], off);
        }
        double factor = s.optDouble("aed_factor", 3.6725);
        e[2] *= factor >= 3 && factor <= 4.5 ? factor : 3.6725;
        JSONObject fx = d.optJSONObject("fx");
        JSONObject btc = fx == null ? null : fx.optJSONObject("btc");
        if (btc != null && s.optBoolean("btc", true)) {
            double irt = live(btc.optJSONArray("toman"), "btc_irt", off), usd = live(btc.optJSONArray("usd"), "btc_usd", off);
            if (irt > 0 && usd > 0) e[3] = irt / usd;
        }
        return e;
    }

    /* ---------- ویجت‌ها ---------- */
    private static String when(JSONObject d) {
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            in.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date t = in.parse(d.optString("published", d.optString("updated")));
            SimpleDateFormat out = new SimpleDateFormat("HH:mm", new Locale("fa", "IR"));
            out.setTimeZone(TimeZone.getTimeZone("Asia/Tehran"));
            return out.format(t);
        } catch (Exception e) {
            return "";
        }
    }

    private static void row(List<String[]> rows, String name, String value) {
        rows.add(new String[]{name, value});
    }

    private static List<String[]> rows(Context c, Class<?> kind, JSONObject d, JSONObject cfg) {
        List<String[]> r = new ArrayList<>();
        if (kind == Widgets.Dollar.class) {
            JSONObject h = lastHistory(d);
            row(r, "نرخ نهایی", fa(rate(d), 0));
            row(r, "دلار", fa(avg(d, "usd"), 0));
            row(r, "تتر", fa(avg(d, "usdt"), 0));
            row(r, "دلار ارزدیجیتال", fa(h != null ? h.optDouble("ra", 0) : d.optDouble("usd_toman", 0), 0));
        } else if (kind == Widgets.Cargo.class) {
            double rate = rate(d);
            double t = d.optDouble("usd_per_ton", 0), b = d.optDouble("pepper_usd_per_ton", 0);
            row(r, "زردچوبه (تومان/کیلو)", fa(perKg(c, cfg, "t", t, rate), 0));
            row(r, "فلفل (تومان/کیلو)", fa(perKg(c, cfg, "b", b, rate), 0));
            row(r, "زردچوبه جهانی ($/تن)", fa(t, 0));
            row(r, "فلفل جهانی ($/تن)", fa(b, 0));
        } else if (kind == Widgets.Currency.class) {
            row(r, "درهم", fa(avg(d, "aed"), 0));
            row(r, "افغانی", fa(avg(d, "afn"), 0));
            row(r, "روپیه پاکستان", fa(avg(d, "pkr"), 0));
            row(r, "دلار", fa(avg(d, "usd"), 0));
            row(r, "تتر", fa(avg(d, "usdt"), 0));
        } else if (kind == Widgets.Metals.class) {
            row(r, "طلای ۱۸ (گرم)", fa(avg(d, "gold"), 0));
            row(r, "سکه امامی", fa(avg(d, "coin"), 0));
            row(r, "نفت برنت ($)", fa(avg(d, "brent"), 2));
        } else {
            JSONObject w = d.optJSONObject("world");
            for (java.util.Iterator<String> k = w == null ? null : w.keys(); k != null && k.hasNext(); ) {
                JSONObject group = w.optJSONObject(k.next());
                JSONArray items = group == null ? null : group.optJSONArray("items");
                for (int i = 0, taken = 0; items != null && i < items.length() && taken < 2 && r.size() < 8; i++) {
                    JSONObject x = items.optJSONObject(i);
                    if (x == null) continue;
                    String value = x.has("usd_ton") ? fa(x.optDouble("usd_ton"), 0) + " $/تن"
                            : x.has("kg_min") ? fa(x.optDouble("kg_min"), 0) + "–" + fa(x.optDouble("kg_max"), 0) + " PKR"
                            : x.has("lkr_kg") ? fa(x.optDouble("lkr_kg"), 0) + " LKR"
                            : x.has("price") ? fa(x.optDouble("price"), 2) + " " + x.optString("unit") : null;
                    if (value == null) continue;
                    String name = x.optString("spice", x.optString("commodity", x.optString("name_fa", x.optString("name"))));
                    String market = x.optString("market_fa", x.optString("market"));
                    row(r, market.isEmpty() ? name : name + " · " + market, value);
                    taken++;
                }
            }
        }
        return r;
    }

    private static final Class<?>[] KINDS = {Widgets.Dollar.class, Widgets.Cargo.class,
            Widgets.Currency.class, Widgets.Metals.class, Widgets.World.class};
    private static final String[] TITLES = {"دلار", "قیمت تمام‌شده", "ارزها", "طلا، سکه و نفت", "بازار جهانی ادویه"};

    static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static void updateAll(Context c, AppWidgetManager m, JSONObject d, JSONObject cfg) {
        int[] ids = m.getAppWidgetIds(new ComponentName(c, Widgets.All.class));
        if (ids.length == 0) return;
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.bzb_widget_all);
        double rate = rate(d);
        v.setTextViewText(R.id.time, when(d));
        v.setTextViewText(R.id.rate, fa(rate, 0));
        double[] e = estimates(d, cfg);
        double[] present = java.util.Arrays.stream(e).filter(x -> x > 0).sorted().toArray();
        double median = present.length == 0 ? 0 : (present[(present.length - 1) / 2] + present[present.length / 2]) / 2;
        int[] views = {R.id.e_usd, R.id.e_usdt, R.id.e_aed, R.id.e_btc};
        for (int i = 0; i < views.length; i++) {
            v.setTextViewText(views[i], fa(e[i], 0));
            // قرمز = بیش از ۵٪ دور از بقیه و خارج از میانگین
            v.setTextColor(views[i], e[i] > 0 && Math.abs(e[i] / median - 1) > 0.05 ? 0xFFFF8A9B : 0xFFFFFFFF);
        }
        v.setTextViewText(R.id.gold, fa(avg(d, "gold"), 0));
        v.setTextViewText(R.id.oil, fa(avg(d, "brent"), 2));
        v.setTextViewText(R.id.afn, fa(avg(d, "afn"), 0));
        v.setTextViewText(R.id.pkr, fa(avg(d, "pkr"), 0));
        v.setTextViewText(R.id.t_cargo, fa(perKg(c, cfg, "t", d.optDouble("usd_per_ton", 0), rate), 0));
        v.setTextViewText(R.id.p_cargo, fa(perKg(c, cfg, "b", d.optDouble("pepper_usd_per_ton", 0), rate), 0));
        v.setOnClickPendingIntent(R.id.root, openApp(c));
        m.updateAppWidget(ids, v);
    }

    private static void updateWidgets(Context c, JSONObject d, JSONObject cfg) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        updateAll(c, m, d, cfg);
        for (int i = 0; i < KINDS.length; i++) {
            int[] ids = m.getAppWidgetIds(new ComponentName(c, KINDS[i]));
            if (ids.length == 0) continue;
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.bzb_widget);
            v.setTextViewText(R.id.title, TITLES[i]);
            v.setTextViewText(R.id.time, when(d));
            v.removeAllViews(R.id.rows);
            for (String[] r : rows(c, KINDS[i], d, cfg)) {
                RemoteViews line = new RemoteViews(c.getPackageName(), R.layout.bzb_row);
                line.setTextViewText(R.id.name, r[0]);
                line.setTextViewText(R.id.value, r[1]);
                v.addView(R.id.rows, line);
            }
            v.setOnClickPendingIntent(R.id.root, openApp(c));
            m.updateAppWidget(ids, v);
        }
    }

    /* ---------- اعلان جهش قیمت ---------- */
    private static void checkJumps(Context c, JSONObject d) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean("alerts", false)) return;
        if (Build.VERSION.SDK_INT >= 33
                && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        double threshold = p.getFloat("pct", 1f);
        String[] keys = {"rate", "gold", "coin", "turmeric", "pepper"};
        String[] names = {"دلار", "طلای ۱۸", "سکه امامی", "زردچوبه جهانی", "فلفل جهانی"};
        double[] now = {rate(d), avg(d, "gold"), avg(d, "coin"),
                d.optDouble("usd_per_ton", 0), d.optDouble("pepper_usd_per_ton", 0)};
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "جهش قیمت", NotificationManager.IMPORTANCE_HIGH));
        }
        SharedPreferences.Editor e = p.edit();
        for (int i = 0; i < keys.length; i++) {
            if (!(now[i] > 0)) continue;
            double base = p.getFloat("base:" + keys[i], 0);
            double pct = Jump.check(base, now[i], threshold);
            if (base > 0 && pct == 0) continue;
            e.putFloat("base:" + keys[i], (float) now[i]);
            if (pct == 0) continue;
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
            nm.notify(i + 1, b.setSmallIcon(R.drawable.bzb_stat)
                    .setContentTitle((pct > 0 ? "▲ " : "▼ ") + names[i] + " " + fa(Math.abs(pct), 1) + "٪")
                    .setContentText((pct > 0 ? "افزایش: از " : "کاهش: از ") + fa(base, 0) + " به " + fa(now[i], 0))
                    .setContentIntent(openApp(c))
                    .setAutoCancel(true)
                    .build());
        }
        e.apply();
    }
}
