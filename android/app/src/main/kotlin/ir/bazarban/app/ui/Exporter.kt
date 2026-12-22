package ir.bazarban.app.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * معادل download() در وب: چون روی اندروید دانلود مرورگری نداریم، فایل را در cache می‌نویسیم
 * و صفحه‌ی اشتراک‌گذاری را باز می‌کنیم تا کاربر خودش جای ذخیره (فایل‌ها، ایمیل، درایو و ...) را انتخاب کند.
 */
fun shareExportedFile(context: Context, bytes: ByteArray, fileName: String, mimeType: String) {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(dir, fileName)
    file.writeBytes(bytes)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(Intent.createChooser(intent, "ذخیره یا اشتراک‌گذاری فایل").apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
}
