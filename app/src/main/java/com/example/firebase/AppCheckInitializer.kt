package com.example.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "JarvisAppCheck"

/**
 * Configures Firebase App Check before any Firebase SDK calls or ViewModels are instantiated.
 * Uses synchronous SharedPreferences.commit() in debug mode so the pre-registered debug token
 * is guaranteed to be readable immediately by DebugAppCheckProviderFactory.
 */
fun configureAppCheck(context: Context, intent: Intent? = null) {
    try {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }
        val app = FirebaseApp.getInstance()

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")
                ?.takeIf { it.isNotBlank() }

            if (debugToken != null) {
                val prefsName = "com.google.firebase.appcheck.debug.store.${app.persistenceKey}"
                appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                    .edit()
                    .putString("com.google.firebase.appcheck.debug.DEBUG_SECRET", debugToken)
                    .commit()
            }

            Firebase.appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "Installed DebugAppCheckProviderFactory.")
        } else {
            val siteKeyResId = appContext.resources.getIdentifier(
                "recaptcha_site_key",
                "string",
                appContext.packageName
            )
            val siteKey = if (siteKeyResId != 0) {
                appContext.getString(siteKeyResId).takeIf { it.isNotBlank() }
            } else {
                null
            }

            if (siteKey != null) {
                Firebase.appCheck.installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                Log.d(TAG, "Installed RecaptchaAppCheckProviderFactory.")
            } else {
                Log.w(TAG, "Missing recaptcha_site_key resource in release build; App Check not installed.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to configure Firebase App Check", e)
    }
}
