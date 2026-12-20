package com.auth.nagarsetu;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Patterns;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/**
 * Handles citizen sign-in via Firebase Email/Password authentication
 * and routes authenticated users to {@link DashboardActivity}.
 */
public class LoginActivity extends AppCompatActivity {

    private static final String DEMO_EMAIL = "abc@gmail.com";
    private static final String DEMO_PASSWORD = "123456";

    private ScrollView loginRoot;

    private View loginContent;

    private TextInputLayout tilEmail, tilPassword;

    private TextInputEditText etEmail, etPassword;

    private MaterialButton btnLogin;

    private MaterialButton btnDemoLogin;

    private View tvForgotPassword, tvRegister;

    private FirebaseAuth firebaseAuth;

    private OnBackPressedCallback inputBackCallback;

    private ViewTreeObserver.OnGlobalLayoutListener keyboardLayoutListener;

    private boolean wasKeyboardVisible = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        firebaseAuth = FirebaseAuth.getInstance();

        EdgeToEdge.enable(
                this,
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        );
        setContentView(R.layout.activity_login);
        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(true);
            insetsController.setAppearanceLightNavigationBars(true);
        }

        // Initialize views
        initializeViews();

        // Set click listeners
        setupClickListeners();

        // Handle keyboard dismissal and Back press reset
        setupKeyboardAndBackBehavior();

        if (firebaseAuth.getCurrentUser() != null) {
            btnLogin.setEnabled(false);
            if (btnDemoLogin != null) {
                btnDemoLogin.setEnabled(false);
            }
            btnLogin.setText("Checking session...");
            AuthSessionGuard.verifyActiveSession(this, true, new AuthSessionGuard.SessionCallback() {
                @Override
                public void onValid(@NonNull FirebaseUser user) {
                    if (!isFinishing() && !isDestroyed()) {
                        navigateToDashboard();
                    }
                }

                @Override
                public void onInvalid(String reason) {
                    if (!isFinishing() && !isDestroyed()) {
                        setLoginLoading(false);
                    }
                }
            });
        }
    }

    private void initializeViews() {
        loginRoot = findViewById(R.id.login_root);
        loginContent = findViewById(R.id.login_content);

        ViewCompat.setOnApplyWindowInsetsListener(loginRoot, (v, windowInsets) -> {
            Insets systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            int bottomInset = Math.max(systemBars.bottom, ime.bottom);
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, bottomInset);
            return windowInsets;
        });

        tilEmail = findViewById(R.id.tilEmail);
        tilPassword = findViewById(R.id.tilPassword);

        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);

        btnLogin = findViewById(R.id.btnLogin);
        btnDemoLogin = findViewById(R.id.btnDemoLogin);

        tvForgotPassword = findViewById(R.id.tvForgotPassword);
        tvRegister = findViewById(R.id.tvRegister);
    }

    private void setupClickListeners() {
        // Login button
        btnLogin.setOnClickListener(v -> validateAndSignIn());

        // Demo Login button
        btnDemoLogin.setOnClickListener(v -> performDemoLogin());

        // Forgot password
        tvForgotPassword.setOnClickListener(v -> handleForgotPassword());

        // Register navigation
        tvRegister.setOnClickListener(v -> {
            Intent intent = new Intent(LoginActivity.this, RegisterActivity.class);
            startActivity(intent);
        });

        etEmail.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                tilEmail.setError(null);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        etPassword.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                tilPassword.setError(null);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void validateAndSignIn() {
        tilEmail.setError(null);
        tilPassword.setError(null);

        String email = String.valueOf(etEmail.getText()).trim();
        String password = String.valueOf(etPassword.getText()).trim();

        boolean isValid = true;

        if (email.isEmpty()) {
            tilEmail.setError("Please enter your email address");
            isValid = false;
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            tilEmail.setError("Enter a valid email address");
            isValid = false;
        }

        if (password.isEmpty()) {
            tilPassword.setError("Please enter your password");
            isValid = false;
        }

        if (!isValid) {
            return;
        }

        hideKeyboard();
        setLoginLoading(true);
        signInWithCredentials(email, password, false);
    }

    private void performDemoLogin() {
        tilEmail.setError(null);
        tilPassword.setError(null);
        etEmail.setText(DEMO_EMAIL);
        etPassword.setText(DEMO_PASSWORD);
        hideKeyboard();
        setDemoLoginLoading(true);
        signInWithCredentials(DEMO_EMAIL, DEMO_PASSWORD, true);
    }

    private void signInWithCredentials(@NonNull String email,
                                       @NonNull String password,
                                       boolean isDemoLogin) {
        firebaseAuth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        if (isDemoLogin && firebaseAuth.getCurrentUser() != null) {
                            ensureDemoUserProfileAndNavigate(firebaseAuth.getCurrentUser());
                        } else {
                            navigateToDashboard();
                        }
                    } else {
                        setLoginLoading(false);
                        handleLoginError(task.getException());
                    }
                });
    }

    private void ensureDemoUserProfileAndNavigate(@NonNull FirebaseUser user) {
        DocumentReference userRef = FirebaseFirestore.getInstance()
                .collection("users")
                .document(user.getUid());
        userRef.get()
                .addOnSuccessListener(snapshot -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    if (snapshot != null && snapshot.exists()) {
                        navigateToDashboard();
                        return;
                    }
                    Map<String, Object> profile = new HashMap<>();
                    profile.put("uid", user.getUid());
                    profile.put("email", user.getEmail() != null ? user.getEmail() : DEMO_EMAIL);
                    profile.put("fullName", "Demo Citizen");
                    profile.put("role", "citizen");
                    profile.put("createdAt", FieldValue.serverTimestamp());
                    userRef.set(profile)
                            .addOnSuccessListener(unused -> {
                                if (!isFinishing() && !isDestroyed()) {
                                    navigateToDashboard();
                                }
                            })
                            .addOnFailureListener(e -> {
                                if (!isFinishing() && !isDestroyed()) {
                                    navigateToDashboard();
                                }
                            });
                })
                .addOnFailureListener(e -> {
                    if (!isFinishing() && !isDestroyed()) {
                        navigateToDashboard();
                    }
                });
    }

    private void handleLoginError(Exception exception) {
        if (exception instanceof FirebaseAuthInvalidUserException) {
            tilEmail.setError("Email not found. Please register first.");
            tilEmail.requestFocus();
            Toast.makeText(
                    this,
                    "Account not found. Please register first.",
                    Toast.LENGTH_LONG
            ).show();
        } else if (exception instanceof FirebaseAuthInvalidCredentialsException) {
            String errorCode = ((FirebaseAuthInvalidCredentialsException) exception).getErrorCode();
            if ("ERROR_WRONG_PASSWORD".equals(errorCode)) {
                tilPassword.setError("Wrong password (tap the eye icon to check)");
                tilPassword.requestFocus();
                Toast.makeText(
                        this,
                        "Wrong password. Tap the eye icon to view what you entered.",
                        Toast.LENGTH_LONG
                ).show();
            } else if ("ERROR_INVALID_EMAIL".equals(errorCode)) {
                tilEmail.setError("Enter a valid email address");
                tilEmail.requestFocus();
            } else {
                // Returned as ERROR_INVALID_CREDENTIAL when Firebase Email Enumeration Protection is enabled
                tilPassword.setError("Wrong password or account not registered (tap the eye icon to check)");
                Toast.makeText(
                        this,
                        "Wrong password or email not found. Tap the eye icon to view your entered password.",
                        Toast.LENGTH_LONG
                ).show();
            }
        } else if (exception instanceof FirebaseNetworkException) {
            Toast.makeText(
                    this,
                    "Network error. Please check your internet connection.",
                    Toast.LENGTH_LONG
            ).show();
        } else {
            String message = exception != null && exception.getLocalizedMessage() != null
                    ? exception.getLocalizedMessage()
                    : "Login failed. Please try again.";
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        }
    }

    private void handleForgotPassword() {
        tilEmail.setError(null);
        String prefilledEmail = String.valueOf(etEmail.getText()).trim();

        EditText resetEmailInput = new EditText(this);
        resetEmailInput.setHint("Enter your registered email");
        resetEmailInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        if (!prefilledEmail.isEmpty()) {
            resetEmailInput.setText(prefilledEmail);
            resetEmailInput.setSelection(prefilledEmail.length());
        }

        FrameLayout wrapper = new FrameLayout(this);
        int padH = Math.round(20 * getResources().getDisplayMetrics().density);
        int padV = Math.round(8 * getResources().getDisplayMetrics().density);
        wrapper.setPadding(padH, padV, padH, 0);
        wrapper.addView(resetEmailInput);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Reset Password")
                .setMessage("Enter the email address linked to your Nagar Setu account. We will send you a password reset link.")
                .setView(wrapper)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Send Reset Link", null)
                .create();

        dialog.setOnShowListener(d -> {
            android.widget.Button positiveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positiveBtn.setOnClickListener(v -> {
                String email = resetEmailInput.getText().toString().trim();
                if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                    resetEmailInput.setError("Enter a valid email address");
                    resetEmailInput.requestFocus();
                    return;
                }

                positiveBtn.setEnabled(false);
                positiveBtn.setText("Sending...");

                firebaseAuth.sendPasswordResetEmail(email)
                        .addOnCompleteListener(this, task -> {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            if (task.isSuccessful()) {
                                dialog.dismiss();
                                etEmail.setText(email);
                                new MaterialAlertDialogBuilder(LoginActivity.this)
                                        .setTitle("Reset Link Sent")
                                        .setMessage("A password reset email has been sent to "
                                                + email
                                                + ".\n\nPlease check your Inbox and Spam folder, click the link to set a new password, and then log in.")
                                        .setPositiveButton("OK", null)
                                        .show();
                            } else {
                                positiveBtn.setEnabled(true);
                                positiveBtn.setText("Send Reset Link");
                                Exception ex = task.getException();
                                String message;
                                if (ex instanceof FirebaseAuthInvalidUserException) {
                                    message = "No account found with this email address.";
                                } else if (ex instanceof FirebaseNetworkException) {
                                    message = "Network error. Please check your internet connection.";
                                } else if (ex != null && ex.getLocalizedMessage() != null) {
                                    message = ex.getLocalizedMessage();
                                } else {
                                    message = "Could not send password reset email.";
                                }
                                resetEmailInput.setError(message);
                                Toast.makeText(LoginActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        });
            });
        });

        dialog.show();
    }

    private void setLoginLoading(boolean isLoading) {
        btnLogin.setEnabled(!isLoading);
        btnLogin.setText(isLoading ? "Logging in..." : "Login    →");
        if (btnDemoLogin != null) {
            btnDemoLogin.setEnabled(!isLoading);
            if (!isLoading) {
                btnDemoLogin.setText("Demo Login");
            }
        }
    }

    private void setDemoLoginLoading(boolean isLoading) {
        btnLogin.setEnabled(!isLoading);
        if (btnDemoLogin != null) {
            btnDemoLogin.setEnabled(!isLoading);
            btnDemoLogin.setText(isLoading ? "Signing in as Demo User..." : "Demo Login");
        }
    }

    private void navigateToDashboard() {
        Intent intent = new Intent(LoginActivity.this, DashboardActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void hideKeyboard() {
        View view = getCurrentFocus();
        if (view != null) {
            InputMethodManager imm =
                    (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
            }
        }
    }

    private void setupKeyboardAndBackBehavior() {
        inputBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                hideKeyboard();
                resetInputToOriginalPosition();
            }
        };
        getOnBackPressedDispatcher().addCallback(this, inputBackCallback);

        View.OnFocusChangeListener focusChangeListener = (v, hasFocus) ->
                updateBackCallbackState(wasKeyboardVisible);
        etEmail.setOnFocusChangeListener(focusChangeListener);
        etPassword.setOnFocusChangeListener(focusChangeListener);

        final View decorView = getWindow().getDecorView();
        keyboardLayoutListener = () -> {
            Rect visibleFrame = new Rect();
            decorView.getWindowVisibleDisplayFrame(visibleFrame);
            int rootHeight = decorView.getRootView().getHeight();
            if (rootHeight <= 0) {
                return;
            }
            int keypadHeight = rootHeight - visibleFrame.bottom;
            boolean isKeyboardVisible = keypadHeight > rootHeight * 0.15;

            if (wasKeyboardVisible && !isKeyboardVisible) {
                resetInputToOriginalPosition();
            }
            wasKeyboardVisible = isKeyboardVisible;
            updateBackCallbackState(isKeyboardVisible);
        };
        loginRoot.getViewTreeObserver().addOnGlobalLayoutListener(keyboardLayoutListener);
    }

    private void updateBackCallbackState(boolean isKeyboardVisible) {
        if (inputBackCallback != null) {
            boolean hasInputFocus = etEmail.hasFocus() || etPassword.hasFocus();
            inputBackCallback.setEnabled(isKeyboardVisible || hasInputFocus);
        }
    }

    private void resetInputToOriginalPosition() {
        etEmail.clearFocus();
        etPassword.clearFocus();
        if (loginContent != null) {
            loginContent.requestFocus();
        }
        if (loginRoot != null) {
            loginRoot.post(() -> loginRoot.smoothScrollTo(0, 0));
        }
        updateBackCallbackState(false);
    }

    @Override
    protected void onDestroy() {
        if (loginRoot != null && keyboardLayoutListener != null) {
            loginRoot.getViewTreeObserver().removeOnGlobalLayoutListener(keyboardLayoutListener);
        }
        super.onDestroy();
    }
}
