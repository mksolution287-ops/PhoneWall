package com.lumora.wallpapers

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging
import com.onesignal.OneSignal
import com.onesignal.debug.LogLevel


class PhoneWall : Application(), SingletonImageLoader.Factory {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.autoWallpaperScheduler.sync(container.preferences.current().autoChangeEnabled)
        }
        container.ads.start()

        FirebaseMessaging.getInstance().apply {
            subscribeToTopic("all_users")
            token.addOnSuccessListener { Log.d("FCM", "token=$it") }
        }

        // OneSignal
        OneSignal.Debug.logLevel = if (BuildConfig.DEBUG) LogLevel.VERBOSE else LogLevel.NONE
        OneSignal.initWithContext(this, BuildConfig.ONESIGNAL_APP_ID)
    }

    override fun newImageLoader(context: Context): ImageLoader = container.imageLoader
}
