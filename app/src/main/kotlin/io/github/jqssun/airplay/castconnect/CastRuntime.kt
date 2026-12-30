package io.github.jqssun.airplay.castconnect

import android.content.Context
import com.google.android.gms.cast.tv.CastReceiverContext
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability

object CastRuntime {
    private var initialized = false
    @Volatile var foreground = false
        internal set
    @Synchronized fun initialize(context: Context): Boolean {
        if (initialized) return true
        return try {
            if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) != ConnectionResult.SUCCESS) return false
            CastReceiverContext.initInstance(context.applicationContext)
            initialized = true
            true
        } catch (_: Exception) { false } catch (_: LinkageError) { false }
    }
}
