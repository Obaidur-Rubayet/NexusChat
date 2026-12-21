package com.example

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

class NexusChatApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val appCheck = FirebaseAppCheck.getInstance()
        if (BuildConfig.DEBUG) {
            // Optional pre-registered debug token, supplied at build time via APP_CHECK_DEBUG_TOKEN.
            // Without it the debug provider generates a fresh token and prints it to logcat.
            if (BuildConfig.APP_CHECK_DEBUG_TOKEN.isNotBlank()) {
                val prefsName =
                    "com.google.firebase.appcheck.debug.store.${FirebaseApp.getInstance().persistenceKey}"
                getSharedPreferences(prefsName, MODE_PRIVATE).edit()
                    .putString(
                        "com.google.firebase.appcheck.debug.DEBUG_SECRET",
                        BuildConfig.APP_CHECK_DEBUG_TOKEN
                    )
                    .commit()
            }
            appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
        } else {
            appCheck.installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(RECAPTCHA_SITE_KEY)
            )
        }
    }

    private companion object {
        // reCAPTCHA Enterprise site key for Android package com.nexuschat (public value, embedded in APK).
        const val RECAPTCHA_SITE_KEY = "6LdxkksuAAAAAL0zofZdvvE63_ggM9obcieXjcbf"
    }
}
