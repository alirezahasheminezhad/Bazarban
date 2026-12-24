package ir.bazarban.app;

/** قاعده‌ی «جهش قیمت»: تغییر نسبت به آخرین مقدارِ اعلان‌شده. بدون وابستگی به اندروید تا در CI تست شود. */
public final class Jump {
    private Jump() {}

    /** میانگین پس از حذف مقدارهای بیش از ۵٪ دور از میانه؛ همان trimOut برنامه. خالی = صفر. */
    public static double trimmedMean(double[] values) {
        if (values.length == 0) return 0;
        double[] s = values.clone();
        java.util.Arrays.sort(s);
        double median = (s[(s.length - 1) / 2] + s[s.length / 2]) / 2, sum = 0;
        int n = 0;
        for (double v : s) if (s.length < 2 || Math.abs(v / median - 1) <= 0.05) { sum += v; n++; }
        if (n == 0) { for (double v : s) sum += v; n = s.length; }
        return sum / n;
    }

    /** درصد تغییر اگر به آستانه رسیده باشد، وگرنه صفر. */
    public static double check(double base, double now, double threshold) {
        if (!(base > 0) || !(now > 0)) return 0;
        double pct = (now / base - 1) * 100;
        return Math.abs(pct) >= threshold - 1e-9 ? pct : 0;
    }
}
