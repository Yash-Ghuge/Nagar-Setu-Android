package com.auth.nagarsetu.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.auth.nagarsetu.R;

/**
 * Municipal Authority helpline directory screen with tap-to-dial and tap-to-copy phone numbers.
 */
public class ContactAuthorityActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(
                this,
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        );
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getWindow().setNavigationBarContrastEnforced(false);
        }
        setContentView(R.layout.activity_contact_authority);
        hideSystemNavigationBar();

        View root = findViewById(R.id.contactAuthorityRoot);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            return insets;
        });

        findViewById(R.id.btnAuthorityBack).setOnClickListener(v -> finish());

        findViewById(R.id.btnCallControlRoom).setOnClickListener(v -> dialNumber("18002334590"));

        bindDeptRow(R.id.btnCallRoad, R.id.infoDeptRoad, "Roads & Highways Dept", "+917212548102", "+91 721-254-8102");
        bindDeptRow(R.id.btnCallWater, R.id.infoDeptWater, "Storm Water & Drainage", "+917212548145", "+91 721-254-8145");
        bindDeptRow(R.id.btnCallSafety, R.id.infoDeptSafety, "Public Safety & Lighting", "+917212548188", "+91 721-254-8188");
        bindDeptRow(R.id.btnCallTraffic, R.id.infoDeptTraffic, "Traffic & Signage Dept", "+917212548214", "+91 721-254-8214");
        bindDeptRow(R.id.btnCallSanitation, R.id.infoDeptSanitation, "Sanitation & Waste Dept", "+917212548260", "+91 721-254-8260");
    }

    private void bindDeptRow(int callBtnId,
                             int infoRowId,
                             @NonNull String label,
                             @NonNull String dialable,
                             @NonNull String displayNumber) {
        findViewById(callBtnId).setOnClickListener(v -> dialNumber(dialable));
        findViewById(infoRowId).setOnClickListener(v -> copyNumber(label, displayNumber));
    }

    private void dialNumber(@NonNull String phoneNumber) {
        Intent dialIntent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phoneNumber));
        if (dialIntent.resolveActivity(getPackageManager()) != null) {
            startActivity(dialIntent);
        } else {
            copyNumber("Helpline", phoneNumber);
        }
    }

    private void copyNumber(@NonNull String label, @NonNull String phoneNumber) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(label, phoneNumber));
            Toast.makeText(this, label + " number copied", Toast.LENGTH_SHORT).show();
        }
    }

    private void hideSystemNavigationBar() {
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        );
        controller.hide(WindowInsetsCompat.Type.navigationBars());
    }
}
