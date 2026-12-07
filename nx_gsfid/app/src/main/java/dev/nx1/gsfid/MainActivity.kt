package dev.nx1.gsfid

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.widget.TextView

/**
 * Shows this phone's Google Services Framework ID (decimal), which Google's uncertified-device registration page
 * (google.com/android/uncertified) asks for. Copies it to the clipboard. Read-only; nothing leaves the phone.
 */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = runCatching {
            contentResolver.query(Uri.parse("content://com.google.android.gsf.gservices"), null, null, arrayOf("android_id"), null)
                ?.use { c -> if (c.moveToFirst() && c.columnCount >= 2) c.getString(1) else null }
        }.getOrNull()
        val decimal = id?.toLongOrNull()?.toString()
        val text = if (decimal != null) "GSF ID\n\n$decimal\n\n(copied)" else "GSF ID not available yet.\nOpen Play Store once, wait a minute, try again."
        if (decimal != null) {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("GSF ID", decimal))
            Log.i("NxGsf", "gsf_id=$decimal")
        }
        setContentView(TextView(this).apply {
            this.text = text; textSize = 26f; gravity = Gravity.CENTER; setTextIsSelectable(true)
            setTextColor(Color.parseColor("#E8EEEA")); setBackgroundColor(Color.parseColor("#0E1210"))
        })
    }
}
