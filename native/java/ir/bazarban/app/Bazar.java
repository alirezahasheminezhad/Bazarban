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
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RemoteViews;
import android.widget.TextView;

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
            List<Price> prices = prices(c, d, cfg);
            markChanges(c, prices);
            updateWidgets(c, d, cfg, prices);
            showLock(c, d, prices);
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

    /* ---------- همه‌ی قیمت‌ها: ویجت فشرده و اعلان صفحه‌ی قفل ---------- */
    private static final class Price {
        final String section, key, name, value;
        final double number;
        int dir;  // جهت آخرین تغییر

        Price(String section, String key, String name, double number, int digits) {
            this.section = section;
            this.key = key;
            this.name = name;
            this.number = number;
            this.value = fa(number, digits);
        }

        Price(String section, String name, String value) {
            this.section = section;
            this.key = null;
            this.name = name;
            this.value = value;
            this.number = 0;
        }

        String arrow() {
            return dir > 0 ? " ▲" : dir < 0 ? " ▼" : "";
        }
    }

    private static final String FX = "ارز (تومان)", GOLD = "طلا، نفت و رمزارز", SPICE = "ادویه", WORLD = "بازار جهانی";

    private static List<Price> prices(Context c, JSONObject d, JSONObject cfg) {
        double rate = rate(d);
        double[] e = estimates(d, cfg);
        JSONObject fx = d.optJSONObject("fx");
        JSONObject btc = fx == null ? null : fx.optJSONObject("btc");
        double btcUsd = btc == null ? 0 : live(btc.optJSONArray("usd"), "btc_usd", new java.util.HashSet<>());
        double t = d.optDouble("usd_per_ton", 0), b = d.optDouble("pepper_usd_per_ton", 0);
        List<Price> r = new ArrayList<>();
        r.add(new Price(FX, "rate", "نرخ بازاربان", rate, 0));
        r.add(new Price(FX, "usd", "دلار", avg(d, "usd"), 0));
        r.add(new Price(FX, "usdt", "تتر", avg(d, "usdt"), 0));
        r.add(new Price(FX, "aed", "درهم", avg(d, "aed"), 0));
        r.add(new Price(FX, "e_aed", "دلار از درهم", e[2], 0));
        r.add(new Price(FX, "e_btc", "دلار از بیت‌کوین", e[3], 0));
        r.add(new Price(FX, "afn", "افغانی", avg(d, "afn"), 0));
        r.add(new Price(FX, "pkr", "روپیه", avg(d, "pkr"), 0));
        r.add(new Price(GOLD, "gold", "طلای ۱۸", avg(d, "gold"), 0));
        r.add(new Price(GOLD, "coin", "سکه", avg(d, "coin"), 0));
        r.add(new Price(GOLD, "brent", "نفت ($)", avg(d, "brent"), 2));
        r.add(new Price(GOLD, "btc", "بیت‌کوین ($)", btcUsd, 0));
        r.add(new Price(SPICE, "turmeric", "زردچوبه ($/تن)", t, 0));
        r.add(new Price(SPICE, "pepper", "فلفل ($/تن)", b, 0));
        r.add(new Price(SPICE, "t_cargo", "زردچوبه تمام‌شده", perKg(c, cfg, "t", t, rate), 0));
        r.add(new Price(SPICE, "p_cargo", "فلفل تمام‌شده", perKg(c, cfg, "b", b, rate), 0));
        for (String[] w : rows(c, Widgets.World.class, d, cfg)) r.add(new Price(WORLD, w[0], w[1]));
        return r;
    }

    /** فلش هر قیمت: مقایسه با آخرین عدد متفاوتی که روی همین گوشی دیده شده. */
    private static void markChanges(Context c, List<Price> prices) {
        SharedPreferences p = prefs(c);
        SharedPreferences.Editor e = p.edit();
        for (Price x : prices) {
            if (x.key == null || !(x.number > 0)) continue;
            String last = p.getString("last:" + x.key, null);
            x.dir = p.getInt("dir:" + x.key, 0);
            if (last != null && !x.value.equals(last)) {
                x.dir = x.number > p.getFloat("num:" + x.key, 0) ? 1 : -1;
                e.putInt("dir:" + x.key, x.dir);
            }
            e.putString("last:" + x.key, x.value).putFloat("num:" + x.key, (float) x.number);
        }
        e.apply();
    }

    private static CharSequence marked(Price p) {
        SpannableString s = new SpannableString(p.value + p.arrow());
        if (p.dir != 0) s.setSpan(new ForegroundColorSpan(p.dir > 0 ? 0xFF5BE3A4 : 0xFFFF8A9B),
                p.value.length(), s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    private static View compactView(Context c, JSONObject d, List<Price> prices) {
        View v = inflate(c, R.layout.bzb_compact);
        set(v, R.id.time, when(d));
        ViewGroup list = v.findViewById(R.id.rows);
        LayoutInflater in = LayoutInflater.from(list.getContext());
        String section = null;
        View line = null;
        for (Price p : prices) {
            if (!p.section.equals(section)) {
                section = p.section;
                line = null;
                TextView head = (TextView) in.inflate(R.layout.bzb_compact_head, list, false);
                head.setText(section);
                list.addView(head);
            }
            if (p.key == null) {  // بازار جهانی: نام‌ها بلندند، هرکدام یک سطر
                View wide = in.inflate(R.layout.bzb_row, list, false);
                int side = Math.round(6 * c.getResources().getDisplayMetrics().density);
                wide.setPadding(side, side / 2, side, side / 2);
                set(wide, R.id.name, p.name);
                set(wide, R.id.value, p.value);
                ((TextView) wide.findViewById(R.id.name)).setTextSize(10);
                ((TextView) wide.findViewById(R.id.value)).setTextSize(10);
                list.addView(wide);
            } else if (line == null) {
                line = in.inflate(R.layout.bzb_compact_row, list, false);
                set(line, R.id.name1, p.name);
                set(line, R.id.value1, marked(p));
                list.addView(line);
            } else {
                set(line, R.id.name2, p.name);
                set(line, R.id.value2, marked(p));
                line = null;
            }
        }
        return v;
    }

    private static final int LOCK_ID = 100;

    /** اعلان همیشگی و بی‌صدا؛ تنها راهی که قیمت‌ها روی صفحه‌ی قفل همه‌ی گوشی‌ها دیده می‌شود. */
    private static void showLock(Context c, JSONObject d, List<Price> prices) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (!prefs(c).getBoolean("lock", false)) {
            nm.cancel(LOCK_ID);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        if (Build.VERSION.SDK_INT >= 26) {
            // اعلان «بی‌صدا» را HyperOS و چند رابط دیگر روی صفحه‌ی قفل نشان نمی‌دهند؛ پس سطح عادی ولی بدون صدا و لرزش.
            // سطح کانالِ ساخته‌شده عوض نمی‌شود، برای همین شناسه تازه است و قبلی پاک می‌شود.
            NotificationChannel ch = new NotificationChannel("lock2", "قیمت‌ها روی صفحه‌ی قفل", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setShowBadge(false);
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
            nm.deleteNotificationChannel("lock");
        }
        StringBuilder big = new StringBuilder();
        String title = "", gold = "";
        int column = 0;
        for (Price p : prices) {
            if (p.key == null) continue;  // بازار جهانی در اعلان جا نمی‌شود
            String text = p.name + " " + p.value + p.arrow();
            if (p.key.equals("rate")) title = text;
            if (p.key.equals("gold")) gold = text;
            // \u200F: سطر از راست چیده شود
            if (column++ % 2 == 0) big.append(big.length() == 0 ? "\u200F" : "\n\u200F").append(text);
            else big.append("  •  ").append(text);
        }
        Notification.Builder n = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, "lock2") : new Notification.Builder(c);
        nm.notify(LOCK_ID, n.setSmallIcon(R.drawable.bzb_stat)
                .setContentTitle(title)
                .setContentText(gold)
                .setSubText(when(d))
                .setStyle(new Notification.BigTextStyle().bigText(big))
                .setContentIntent(openApp(c))
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .build());
    }

    private static final Class<?>[] KINDS = {Widgets.Dollar.class, Widgets.Cargo.class,
            Widgets.Currency.class, Widgets.Metals.class, Widgets.World.class};
    private static final String[] TITLES = {"دلار", "قیمت تمام‌شده", "ارزها", "طلا، سکه و نفت", "بازار جهانی ادویه"};

    static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /* لانچرها فونت سفارشی RemoteViews را نادیده می‌گیرند؛ پس چیدمان همین‌جا با وزیرمتن رسم و به‌صورت تصویر فرستاده می‌شود. */
    private static void set(View root, int id, CharSequence text) {
        ((TextView) root.findViewById(id)).setText(text);
    }

    private static void texts(View v, StringBuilder out) {
        if (v instanceof TextView) out.append(((TextView) v).getText()).append("، ");
        else if (v instanceof ViewGroup)
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) texts(((ViewGroup) v).getChildAt(i), out);
    }

    private static void push(Context c, AppWidgetManager m, int id, View view, int defW, int defH) {
        Bundle o = m.getAppWidgetOptions(id);
        // حالت عمودی گوشی: عرضِ کمینه و ارتفاعِ بیشینه
        int wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        float density = c.getResources().getDisplayMetrics().density;
        int w = Math.round((wDp > 0 ? wDp : defW) * density), h = Math.round((hDp > 0 ? hDp : defH) * density);

        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        // اگر محتوا بلندتر از ویجت است کوچک می‌شود تا پایینش بریده نشود
        float scale = Math.min(1f, h / (float) view.getMeasuredHeight());
        int lw = Math.round(w / scale), lh = Math.round(h / scale);
        view.measure(View.MeasureSpec.makeMeasureSpec(lw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(lh, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, lw, lh);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.scale(scale, scale);
        view.draw(canvas);

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.bzb_widget_img);
        v.setImageViewBitmap(R.id.img, bmp);
        StringBuilder spoken = new StringBuilder();
        texts(view, spoken);
        v.setContentDescription(R.id.img, spoken);  // تصویر برای صفحه‌خوان متن ندارد
        v.setOnClickPendingIntent(R.id.img, openApp(c));
        m.updateAppWidget(id, v);
    }

    private static View inflate(Context c, int layout) {
        return LayoutInflater.from(new ContextThemeWrapper(c, android.R.style.Theme_DeviceDefault)).inflate(layout, null);
    }

    private static View allView(Context c, JSONObject d, JSONObject cfg) {
        View v = inflate(c, R.layout.bzb_widget_all);
        double rate = rate(d);
        set(v, R.id.time, when(d));
        set(v, R.id.rate, fa(rate, 0));
        double[] e = estimates(d, cfg);
        double[] present = java.util.Arrays.stream(e).filter(x -> x > 0).sorted().toArray();
        double median = present.length == 0 ? 0 : (present[(present.length - 1) / 2] + present[present.length / 2]) / 2;
        int[] views = {R.id.e_usd, R.id.e_usdt, R.id.e_aed, R.id.e_btc};
        for (int i = 0; i < views.length; i++) {
            set(v, views[i], fa(e[i], 0));
            // قرمز = بیش از ۵٪ دور از بقیه و خارج از میانگین
            ((TextView) v.findViewById(views[i])).setTextColor(e[i] > 0 && Math.abs(e[i] / median - 1) > 0.05 ? 0xFFFF8A9B : 0xFFFFFFFF);
        }
        set(v, R.id.gold, fa(avg(d, "gold"), 0));
        set(v, R.id.oil, fa(avg(d, "brent"), 2));
        set(v, R.id.afn, fa(avg(d, "afn"), 0));
        set(v, R.id.pkr, fa(avg(d, "pkr"), 0));
        set(v, R.id.t_cargo, fa(perKg(c, cfg, "t", d.optDouble("usd_per_ton", 0), rate), 0));
        set(v, R.id.p_cargo, fa(perKg(c, cfg, "b", d.optDouble("pepper_usd_per_ton", 0), rate), 0));
        return v;
    }

    private static void updateWidgets(Context c, JSONObject d, JSONObject cfg, List<Price> prices) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (int id : m.getAppWidgetIds(new ComponentName(c, Widgets.Compact.class))) push(c, m, id, compactView(c, d, prices), 300, 380);
        for (int id : m.getAppWidgetIds(new ComponentName(c, Widgets.All.class))) push(c, m, id, allView(c, d, cfg), 300, 420);
        for (int i = 0; i < KINDS.length; i++) {
            for (int id : m.getAppWidgetIds(new ComponentName(c, KINDS[i]))) {
                View v = inflate(c, R.layout.bzb_widget);
                set(v, R.id.title, TITLES[i]);
                set(v, R.id.time, when(d));
                ViewGroup list = v.findViewById(R.id.rows);
                for (String[] r : rows(c, KINDS[i], d, cfg)) {
                    View line = LayoutInflater.from(list.getContext()).inflate(R.layout.bzb_row, list, false);
                    set(line, R.id.name, r[0]);
                    set(line, R.id.value, r[1]);
                    list.addView(line);
                }
                push(c, m, id, v, 250, 200);
            }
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
