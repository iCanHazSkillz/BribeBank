package com.homeflixlab.bribebank.debug

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.homeflixlab.bribebank.core.push.PushMessage
import com.homeflixlab.bribebank.core.push.PushNotifier

/**
 * Debug builds only, and only from adb (the sender needs the DUMP permission, which the shell has):
 *
 *   adb shell am broadcast -a com.homeflixlab.bribebank.debug.FAKE_PUSH -p com.homeflixlab.bribebank.debug \
 *     --es type TASK_COMPLETED --es title "Task completed" --es body "Maya completed: Dishes" \
 *     --es targetId <assignmentId> --es tag task-completed --es actions APPROVE,SEND_BACK
 *
 *   adb shell am broadcast -a com.homeflixlab.bribebank.debug.PIN_WIDGET -p com.homeflixlab.bribebank.debug --es widget Tickets
 *
 * A fake push is shown exactly like a real one (it skips Firebase, nothing else).
 */
class DebugPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            "com.homeflixlab.bribebank.debug.FAKE_PUSH" -> {
                val fields = listOf("type", "title", "body", "tag", "targetId", "actions")
                    .mapNotNull { key -> intent.getStringExtra(key)?.let { key to it } }.toMap()
                PushMessage.parse(fields)?.let { PushNotifier(context.applicationContext).show(it) }
            }
            "com.homeflixlab.bribebank.debug.PIN_WIDGET" -> {
                val name = intent.getStringExtra("widget") ?: "Tickets"
                val provider = ComponentName(context, "com.homeflixlab.bribebank.widget.${name}WidgetReceiver")
                context.getSystemService(AppWidgetManager::class.java).requestPinAppWidget(provider, null, null)
            }
        }
    }
}
