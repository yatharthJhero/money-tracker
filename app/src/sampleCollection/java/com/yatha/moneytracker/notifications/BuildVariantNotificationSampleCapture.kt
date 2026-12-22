package com.yatha.moneytracker.notifications

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.yatha.moneytracker.validation.NotificationSampleInput
import com.yatha.moneytracker.validation.SAMPLE_SESSION_DURATION_MILLIS
import com.yatha.moneytracker.validation.SampleCollectionSession
import com.yatha.moneytracker.validation.SampleCollectionState
import com.yatha.moneytracker.validation.SampleSessionEndReason
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow

internal object BuildVariantNotificationSampleCapture {
    fun create(context: Context): NotificationSampleCapture {
        DebugNotificationSampleLab.initialize(context)
        return DebugCaptureBridge
    }
}

private object DebugCaptureBridge : NotificationSampleCapture {
    override fun accepts(sourcePackageName: String): Boolean =
        DebugNotificationSampleLab.accepts(sourcePackageName)

    override fun capture(snapshot: PostedNotificationSnapshot) {
        DebugNotificationSampleLab.capture(snapshot)
    }

    override fun close() {
        if (DebugNotificationSampleLab.state.value.active) {
            DebugNotificationSampleLab.end(SampleSessionEndReason.LISTENER_STOPPED)
        }
    }
}

/** Process-memory-only coordinator shared by the debug listener bridge and review activity. */
internal object DebugNotificationSampleLab {
    private val session = SampleCollectionSession(SystemClock::elapsedRealtime)
    private val handler = Handler(Looper.getMainLooper())
    private var applicationContext: Context? = null
    private val expirationAction = Runnable {
        session.refresh()
    }

    val state: StateFlow<SampleCollectionState>
        get() = session.state

    @Synchronized
    fun initialize(context: Context) {
        applicationContext = context.applicationContext
    }

    @Synchronized
    fun start(sourcePackageName: String): Boolean {
        val started = session.start(setOf(sourcePackageName))
        handler.removeCallbacks(expirationAction)
        if (started) handler.postDelayed(expirationAction, SAMPLE_SESSION_DURATION_MILLIS)
        return started
    }

    fun accepts(sourcePackageName: String): Boolean = session.accepts(sourcePackageName)

    fun capture(snapshot: PostedNotificationSnapshot) {
        val context = applicationContext ?: return
        val versionName = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(snapshot.sourcePackageName, 0).versionName
        }.getOrNull()
        session.capture(
            NotificationSampleInput(
                sourcePackageName = snapshot.sourcePackageName,
                applicationVersion = versionName,
                androidApiLevel = Build.VERSION.SDK_INT,
                localeTag = Locale.getDefault().toLanguageTag(),
                title = snapshot.title,
                body = snapshot.expandedText ?: snapshot.text,
                sensitivityCheckOnlyContent = snapshot.text
                    ?.takeIf { snapshot.expandedText != null && it != snapshot.expandedText },
            ),
        )
    }

    fun updateRedactedText(id: Long, title: String?, body: String?): Boolean =
        session.updateRedactedText(id, title, body)

    fun setReviewed(id: Long, reviewed: Boolean): Boolean = session.setReviewed(id, reviewed)

    fun reviewedExportJson(): String? = session.reviewedExportJson()

    fun refresh() = session.refresh()

    @Synchronized
    fun end(reason: SampleSessionEndReason) {
        handler.removeCallbacks(expirationAction)
        session.end(reason)
    }
}
