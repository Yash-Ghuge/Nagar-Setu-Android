package com.auth.nagarsetu;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory;

/**
 * Debug App Check installer using RecaptchaAppCheckProviderFactory so any test phone
 * can verify App Check without manual debug-token registration.
 */
final class AppCheckHelper {

    private static final String TAG = "NagarSetuAppCheck";
    private static final String RECAPTCHA_SITE_KEY = "6LftI0MuAAAAAO7x-iCPJsTgQ8Z7ta614JTf9sCv";

    private AppCheckHelper() {
    }

    static void install(@NonNull Context context) {
        try {
            FirebaseAppCheck firebaseAppCheck = FirebaseAppCheck.getInstance();
            firebaseAppCheck.installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(RECAPTCHA_SITE_KEY)
            );
            Log.d(TAG, "Installed RecaptchaAppCheckProviderFactory for debug build");
        } catch (Exception e) {
            Log.e(TAG, "Failed to install RecaptchaAppCheckProviderFactory", e);
        }
    }
}
