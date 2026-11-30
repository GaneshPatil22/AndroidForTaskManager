package com.corelearnly.brain.feature.voice

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.corelearnly.brain.MainActivity
import com.corelearnly.brain.R

/** Opens Brain's capture with the mic listening. Used by the tile, shortcuts and widgets. */
fun captureIntent(context: Context, voice: Boolean): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(MainActivity.ACTION_CAPTURE)
        .putExtra(MainActivity.EXTRA_VOICE, voice)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

/** Quick Settings tile: pull down from anywhere, tap, speak (BRIEF §6.2, §6.3). */
class CaptureTileService : TileService() {
    override fun onStartListening() {
        qsTile?.apply { state = Tile.STATE_INACTIVE; label = "Speak to Brain"; updateTile() }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val open = {
            val intent = captureIntent(this, voice = true)
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            } else {
                @Suppress("DEPRECATION") startActivityAndCollapse(intent)
            }
        }
        if (isLocked) unlockAndRun(open) else open()
    }
}

/** Long-press the app icon: "Capture" and "Speak a task". */
object Shortcuts {
    fun publish(context: Context) {
        runCatching {
            ShortcutManagerCompat.setDynamicShortcuts(
                context,
                listOf(
                    ShortcutInfoCompat.Builder(context, "speak")
                        .setShortLabel("Speak a task").setLongLabel("Speak to Brain")
                        .setIcon(IconCompat.createWithResource(context, R.drawable.ic_mic))
                        .setIntent(captureIntent(context, voice = true)).build(),
                    ShortcutInfoCompat.Builder(context, "capture")
                        .setShortLabel("Capture").setLongLabel("Dump anything")
                        .setIcon(IconCompat.createWithResource(context, R.drawable.ic_add))
                        .setIntent(captureIntent(context, voice = false)).build(),
                ),
            )
        }
    }
}
