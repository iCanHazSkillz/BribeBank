package com.homeflixlab.bribebank.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.homeflixlab.bribebank.MainActivity
import com.homeflixlab.bribebank.R
import com.homeflixlab.bribebank.core.push.PushDestination

/** Long-press shortcuts on the app icon, for the kind of account that's signed in. */
object AppShortcuts {

    private data class Spec(val id: String, val short: Int, val long: Int, val icon: Int, val destination: PushDestination)

    private val KID = listOf(
        Spec("done", R.string.shortcut_done_short, R.string.shortcut_done_long, R.drawable.shortcut_done, PushDestination.Home),
        Spec("shop", R.string.shortcut_shop, R.string.shortcut_shop, R.drawable.shortcut_shop, PushDestination.Shop),
    )
    private val PARENT = listOf(
        Spec("inbox", R.string.shortcut_inbox, R.string.shortcut_inbox, R.drawable.shortcut_inbox, PushDestination.Inbox),
        Spec("give", R.string.shortcut_give_short, R.string.shortcut_give_long, R.drawable.shortcut_give, PushDestination.Give),
    )

    /** [isParent] null = signed out: no shortcuts. */
    fun update(context: Context, isParent: Boolean?) {
        val specs = when (isParent) {
            null -> emptyList()
            true -> PARENT
            false -> KID
        }
        runCatching {
            ShortcutManagerCompat.setDynamicShortcuts(
                context,
                specs.mapIndexed { rank, spec ->
                    ShortcutInfoCompat.Builder(context, spec.id)
                        .setShortLabel(context.getString(spec.short))
                        .setLongLabel(context.getString(spec.long))
                        .setIcon(IconCompat.createWithResource(context, spec.icon))
                        .setRank(rank)
                        .setIntent(
                            Intent(context, MainActivity::class.java)
                                .setAction(Intent.ACTION_VIEW)
                                .setData(Uri.parse(spec.destination.toUri())),
                        )
                        .build()
                },
            )
        }
    }
}
