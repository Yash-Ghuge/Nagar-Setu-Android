package com.auth.nagarsetu;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Minimal splash screen displaying the Nagar Setu brand before navigating to login.
 */
public class SplashActivity extends AppCompatActivity {

    private static final long SPLASH_DELAY_MS = 2000L;
    private static final long FADE_IN_DURATION_MS = 450L;

    private final Handler navigationHandler = new Handler(Looper.getMainLooper());
    private final Runnable navigateToLoginRunnable = this::navigateToLogin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_splash);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.splash_root), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        View splashContent = findViewById(R.id.splash_content);
        splashContent.setAlpha(0f);
        splashContent.animate()
                .alpha(1f)
                .setDuration(FADE_IN_DURATION_MS)
                .start();

        navigationHandler.postDelayed(navigateToLoginRunnable, SPLASH_DELAY_MS);
    }

    private void navigateToLogin() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        Intent intent = new Intent(SplashActivity.this, LoginActivity.class);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onDestroy() {
        navigationHandler.removeCallbacks(navigateToLoginRunnable);
        super.onDestroy();
    }
}
