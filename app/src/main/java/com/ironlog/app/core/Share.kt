package com.ironlog.app.core

import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Opens the system share sheet with [text], so an export can go straight into the
 * Claude app (or anywhere else: notes, email, clipboard via "Copy").
 * A null [text] means there was nothing to export, which gets a short toast instead.
 */
fun Context.shareExport(text: String?, subject: String) {
    if (text == null) {
        Toast.makeText(this, "Nothing logged in that range", Toast.LENGTH_SHORT).show()
        return
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    startActivity(Intent.createChooser(send, "Share workout log"))
}
