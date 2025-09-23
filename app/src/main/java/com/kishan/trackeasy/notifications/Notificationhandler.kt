package com.kishan.trackeasy.notifications

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.auth.FirebaseAuth
import com.kishan.trackeasy.notifications.NotificationCenter
import androidx.core.app.NotificationCompat

object Notificationhandler {

    private lateinit var ctx: Context
    private val firestore = FirebaseFirestore.getInstance()
    private val auth get() = FirebaseAuth.getInstance()

    fun initialize(context: Context) {
        ctx = context.applicationContext
        NotificationCenter.initialize(ctx)
        startListenersIfNeeded()
    }

    private fun prefs(): SharedPreferences = ctx.getSharedPreferences("trackeasy_prefs", Context.MODE_PRIVATE)

    private fun startListenersIfNeeded() {
        val uid = auth.currentUser?.uid ?: return
        // Example: listen for new transactions and notify
        firestore.collection("users").document(uid).collection("transactions")
            .addSnapshotListener { snapshots, error ->
                if (error != null || snapshots == null) return@addSnapshotListener
                val lines = mutableListOf<String>()
                for (doc in snapshots.documentChanges) {
                    val change = doc.type
                    val data = doc.document.data
                    if (change.name == "ADDED") {
                        val amount = data["amount"] ?: continue
                        val note = data["note"] ?: ""
                        val line = "₹$amount — ${note}"
                        lines.add(line)
                        // show per-transaction notification (grouped)
                        NotificationCenter.show(
                            context = ctx,
                            title = "New transaction",
                            message = line.toString(),
                            channelId = NotificationCenter.CHANNEL_GENERAL,
                            groupKey = NotificationCenter.GROUP_TRANSACTIONS,
                            priority = NotificationCompat.PRIORITY_DEFAULT
                        )
                    }
                }
                if (lines.isNotEmpty()) {
                    // show a grouped summary (optional)
                    NotificationCenter.showSummary(
                        ctx, lines,
                        totalCount = TODO()
                    )
                }
            }
    }
}
