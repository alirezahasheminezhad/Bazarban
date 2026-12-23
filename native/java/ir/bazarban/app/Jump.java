package ir.bazarban.app;

/** قاعده‌ی «جهش قیمت»: تغییر نسبت به آخرین مقدارِ اعلان‌شده. بدون وابستگی به اندروید تا در CI تست شود. */
public final class Jump {
    private Jump() {}

    /** درصد تغییر اگر به آستانه رسیده باشد، وگرنه صفر. */
    public static double check(double base, double now, double threshold) {
        if (!(base > 0) || !(now > 0)) return 0;
        double pct = (now / base - 1) * 100;
        return Math.abs(pct) >= threshold - 1e-9 ? pct : 0;
    }
}
