package com.auth.nagarsetu;

import android.app.Application;

import com.google.firebase.FirebaseApp;

/**
 * Application class initializing Firebase and variant-specific App Check provider
 * (Debug provider in debug builds, Play Integrity provider in release builds).
 */
public class NagarSetuApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        FirebaseApp.initializeApp(this);
        AppCheckHelper.install(this);
    }
}
