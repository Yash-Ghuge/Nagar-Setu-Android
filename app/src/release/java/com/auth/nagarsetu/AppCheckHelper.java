package com.auth.nagarsetu;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory;

/**
 * Release-only App Check installer using RecaptchaAppCheckProviderFactory.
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
            Log.i(TAG, "Installed RecaptchaAppCheckProviderFactory for release build");
        } catch (Exception e) {
            Log.e(TAG, "Failed to install RecaptchaAppCheckProviderFactory", e);
        }
    }
}
