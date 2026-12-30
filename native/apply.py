"""کد بومی را روی پروژه‌ی اندرویدی که Capacitor در CI می‌سازد سوار می‌کند.  usage: apply.py <android-dir>"""
import pathlib
import shutil
import sys

here = pathlib.Path(__file__).parent
main = pathlib.Path(sys.argv[1]) / "app/src/main"


def patch(path, old, new):
    text = path.read_text()
    assert old in text, f"{path}: {old!r} not found (قالب Capacitor عوض شده)"
    path.write_text(text.replace(old, new, 1))


shutil.copytree(here / "java", main / "java", dirs_exist_ok=True)
shutil.copytree(here / "res", main / "res", dirs_exist_ok=True)

widgets = [("Dollar", "دلار"), ("Cargo", "قیمت تمام‌شده"), ("Currency", "ارزها"),
           ("Metals", "طلا، سکه و نفت"), ("World", "بازار جهانی ادویه"), ("All", "همه در یک نگاه"),
           ("Compact", "همه‌ی قیمت‌ها (فشرده)")]
entries = "".join(f'''
        <receiver android:name=".Widgets${cls}" android:label="{label}" android:exported="false">
            <intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE" /></intent-filter>
            <meta-data android:name="android.appwidget.provider" android:resource="@xml/bzb_info_{cls.lower()}" />
        </receiver>''' for cls, label in widgets)
entries += '''
        <service android:name=".RefreshJob" android:permission="android.permission.BIND_JOB_SERVICE" android:exported="false" />
    </application>'''

manifest = main / "AndroidManifest.xml"
patch(manifest, "</application>", entries)
patch(manifest, "</manifest>", '''    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />
</manifest>''')

# Files.java فایل‌ها را از cache با FileProvider خود Capacitor به اشتراک می‌گذارد
assert "cache-path" in (main / "res/xml/file_paths.xml").read_text(), "FileProvider cache-path در قالب Capacitor نیست"
assert ".fileprovider" in manifest.read_text(), "FileProvider در manifest نیست"

# اسپلش سرمه‌ای در اندروید ۱۲ به بالا (بدون چشمک سفید)
patch(main / "res/values/styles.xml", 'parent="Theme.SplashScreen">',
      'parent="Theme.SplashScreen">\n        <item name="windowSplashScreenBackground">#14214f</item>')
