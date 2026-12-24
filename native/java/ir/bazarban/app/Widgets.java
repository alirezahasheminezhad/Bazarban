package ir.bazarban.app;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

/** یک ویجت برای هر بخش؛ محتوا را Bazar.refresh پر می‌کند. */
public final class Widgets {
    private Widgets() {}

    public abstract static class Base extends AppWidgetProvider {
        @Override
        public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
            Bazar.schedule(c);
            Bazar.refreshSoon(c);
        }
    }

    public static class Dollar extends Base {}
    public static class Cargo extends Base {}
    public static class Currency extends Base {}
    public static class Metals extends Base {}
    public static class World extends Base {}
    public static class All extends Base {}
}
