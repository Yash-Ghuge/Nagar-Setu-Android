package com.auth.nagarsetu;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Handles citizen account registration with Firebase Email/Password authentication,
 * unique username (User ID) reservation in Firestore, and keyboard/focus reset behavior.
 */
public class RegisterActivity extends AppCompatActivity {

    private static final String USERNAME_TAKEN_ERROR = "USERNAME_TAKEN";

    private ScrollView registerRoot;
    private View registerContent;
    private TextInputLayout tilFullName, tilUsername, tilRegisterMobile, tilEmail, tilRegisterPassword, tilConfirmPassword;
    private TextInputEditText etFullName, etUsername, etRegisterMobile, etEmail, etRegisterPassword, etConfirmPassword;
    private MaterialButton btnCreateAccount;
    private EditText[] inputFields;

    private FirebaseAuth firebaseAuth;
    private FirebaseFirestore firestore;

    private ViewTreeObserver.OnGlobalLayoutListener keyboardLayoutListener;
    private ViewTreeObserver.OnGlobalFocusChangeListener globalFocusChangeListener;
    private OnBackPressedCallback inputBackCallback;
    private boolean wasKeyboardVisible = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(
                this,
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        );
        setContentView(R.layout.activity_register);
        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (insetsController != null) {
            insetsController.setAppearanceLightStatusBars(true);
            insetsController.setAppearanceLightNavigationBars(true);
        }

        firebaseAuth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();

        initializeViews();
        setupClickListeners();
        setupKeyboardAndBackBehavior();
    }

    private void initializeViews() {
        registerRoot = findViewById(R.id.register_root);
        registerContent = findViewById(R.id.register_content);

        ViewCompat.setOnApplyWindowInsetsListener(registerRoot, (v, windowInsets) -> {
            Insets systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            int bottomInset = Math.max(systemBars.bottom, ime.bottom);
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, bottomInset);
            return windowInsets;
        });

        tilFullName = findViewById(R.id.tilFullName);
        tilUsername = findViewById(R.id.tilUsername);
        tilRegisterMobile = findViewById(R.id.tilRegisterMobile);
        tilEmail = findViewById(R.id.tilEmail);
        tilRegisterPassword = findViewById(R.id.tilRegisterPassword);
        tilConfirmPassword = findViewById(R.id.tilConfirmPassword);

        etFullName = findViewById(R.id.etFullName);
        etUsername = findViewById(R.id.etUsername);
        etRegisterMobile = findViewById(R.id.etRegisterMobile);
        etEmail = findViewById(R.id.etEmail);
        etRegisterPassword = findViewById(R.id.etRegisterPassword);
        etConfirmPassword = findViewById(R.id.etConfirmPassword);

        btnCreateAccount = findViewById(R.id.btnCreateAccount);

        inputFields = new EditText[] {
                etFullName,
                etUsername,
                etRegisterMobile,
                etEmail,
                etRegisterPassword,
                etConfirmPassword
        };
    }

    private void setupClickListeners() {
        btnCreateAccount.setOnClickListener(v -> validateAndRegister());

        View tvLoginFromRegister = findViewById(R.id.tvLoginFromRegister);
        tvLoginFromRegister.setOnClickListener(v -> {
            Intent intent = new Intent(RegisterActivity.this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
    }

    private void validateAndRegister() {
        tilFullName.setError(null);
        tilUsername.setError(null);
        tilRegisterMobile.setError(null);
        tilEmail.setError(null);
        tilRegisterPassword.setError(null);
        tilConfirmPassword.setError(null);

        String fullName = String.valueOf(etFullName.getText()).trim();
        String username = String.valueOf(etUsername.getText()).trim().toLowerCase(Locale.ROOT);
        String mobile = String.valueOf(etRegisterMobile.getText()).trim();
        String email = String.valueOf(etEmail.getText()).trim();
        String password = String.valueOf(etRegisterPassword.getText()).trim();
        String confirmPassword = String.valueOf(etConfirmPassword.getText()).trim();

        boolean isValid = true;

        if (fullName.isEmpty()) {
            tilFullName.setError("Please enter your full name");
            isValid = false;
        }

        if (username.isEmpty()) {
            tilUsername.setError("Please choose a unique username");
            isValid = false;
        } else if (!username.matches("^[a-z0-9_]{3,20}$")) {
            tilUsername.setError("Use 3–20 lowercase letters, numbers, or underscores");
            isValid = false;
        }

        if (mobile.isEmpty()) {
            tilRegisterMobile.setError("Please enter your mobile number");
            isValid = false;
        } else if (!mobile.matches("[0-9]{10}")) {
            tilRegisterMobile.setError("Enter a valid 10-digit mobile number");
            isValid = false;
        }

        if (email.isEmpty()) {
            tilEmail.setError("Please enter your email address");
            isValid = false;
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            tilEmail.setError("Enter a valid email address");
            isValid = false;
        }

        if (password.isEmpty()) {
            tilRegisterPassword.setError("Please enter a password");
            isValid = false;
        } else if (password.length() < 6) {
            tilRegisterPassword.setError("Password must be at least 6 characters");
            isValid = false;
        }

        if (confirmPassword.isEmpty()) {
            tilConfirmPassword.setError("Please confirm your password");
            isValid = false;
        } else if (!confirmPassword.equals(password)) {
            tilConfirmPassword.setError("Passwords do not match");
            isValid = false;
        }

        if (!isValid) {
            return;
        }

        hideKeyboard();
        setRegisterLoading(true);

        firebaseAuth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        FirebaseUser user = firebaseAuth.getCurrentUser();
                        if (user != null) {
                            reserveUniqueUsernameAndSaveProfile(user, username, fullName, mobile, email);
                        } else {
                            setRegisterLoading(false);
                            Toast.makeText(this, "Registration failed. Please try again.", Toast.LENGTH_LONG).show();
                        }
                    } else {
                        setRegisterLoading(false);
                        handleRegistrationError(task.getException());
                    }
                });
    }

    private void reserveUniqueUsernameAndSaveProfile(@NonNull FirebaseUser user,
                                                     @NonNull String username,
                                                     @NonNull String fullName,
                                                     @NonNull String mobile,
                                                     @NonNull String email) {
        final String uid = user.getUid();
        final DocumentReference usernameRef = firestore.collection("usernames").document(username);
        final DocumentReference userRef = firestore.collection("users").document(uid);

        firestore.runTransaction(transaction -> {
            DocumentSnapshot usernameSnapshot = transaction.get(usernameRef);
            if (usernameSnapshot.exists()) {
                throw new IllegalStateException(USERNAME_TAKEN_ERROR);
            }

            Map<String, Object> usernameData = new HashMap<>();
            usernameData.put("uid", uid);
            usernameData.put("createdAt", FieldValue.serverTimestamp());
            transaction.set(usernameRef, usernameData);

            Map<String, Object> userData = new HashMap<>();
            userData.put("uid", uid);
            userData.put("username", username);
            userData.put("fullName", fullName);
            userData.put("mobile", mobile);
            userData.put("email", email);
            userData.put("photoBase64", "");
            userData.put("updatedAt", FieldValue.serverTimestamp());
            transaction.set(userRef, userData);
            return null;
        }).addOnSuccessListener(unused -> {
            SharedPreferences prefs = getSharedPreferences("nagar_setu_profile_" + uid, Context.MODE_PRIVATE);
            prefs.edit()
                    .putString("username", username)
                    .putString("full_name", fullName)
                    .putString("mobile_number", mobile)
                    .apply();

            UserProfileChangeRequest profileUpdates = new UserProfileChangeRequest.Builder()
                    .setDisplayName(fullName)
                    .build();
            user.updateProfile(profileUpdates)
                    .addOnCompleteListener(profileTask -> navigateToDashboard());
        }).addOnFailureListener(e -> {
            user.delete().addOnCompleteListener(deleteTask -> firebaseAuth.signOut());
            setRegisterLoading(false);

            if (isUsernameTakenException(e)) {
                tilUsername.setError("This username is already taken. Please choose another.");
                tilUsername.requestFocus();
                Toast.makeText(
                        this,
                        "Username already taken. Please choose a different User ID.",
                        Toast.LENGTH_LONG
                ).show();
            } else {
                String message = e.getLocalizedMessage() != null
                        ? e.getLocalizedMessage()
                        : "Could not complete registration. Please try again.";
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private boolean isUsernameTakenException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (USERNAME_TAKEN_ERROR.equals(current.getMessage())) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private void handleRegistrationError(Exception exception) {
        if (exception instanceof FirebaseAuthUserCollisionException) {
            tilEmail.setError("Account already exists. Please login.");
            Toast.makeText(
                    this,
                    "An account with this email already exists. Please login.",
                    Toast.LENGTH_LONG
            ).show();
        } else if (exception instanceof FirebaseAuthWeakPasswordException) {
            tilRegisterPassword.setError("Password must be at least 6 characters");
        } else if (exception instanceof FirebaseAuthInvalidCredentialsException) {
            tilEmail.setError("Enter a valid email address");
        } else if (exception instanceof FirebaseNetworkException) {
            Toast.makeText(
                    this,
                    "Network error. Please check your internet connection.",
                    Toast.LENGTH_LONG
            ).show();
        } else {
            String message = exception != null && exception.getLocalizedMessage() != null
                    ? exception.getLocalizedMessage()
                    : "Registration failed. Please try again.";
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        }
    }

    private void setRegisterLoading(boolean isLoading) {
        btnCreateAccount.setEnabled(!isLoading);
        btnCreateAccount.setText(isLoading ? "Creating Account..." : "Create Account   →");
    }

    private void navigateToDashboard() {
        Toast.makeText(this, "Account created successfully", Toast.LENGTH_SHORT).show();
        Intent intent = new Intent(RegisterActivity.this, DashboardActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void setupKeyboardAndBackBehavior() {
        if (registerRoot == null || registerContent == null) {
            return;
        }

        keyboardLayoutListener = () -> {
            boolean keyboardVisible = isSoftKeyboardVisible();

            if (wasKeyboardVisible && !keyboardVisible) {
                resetInputToOriginalPosition();
            }

            wasKeyboardVisible = keyboardVisible;
            updateBackCallbackState(keyboardVisible);
        };

        ViewTreeObserver observer = registerRoot.getViewTreeObserver();
        observer.addOnGlobalLayoutListener(keyboardLayoutListener);

        globalFocusChangeListener = (oldFocus, newFocus) ->
                updateBackCallbackState(isSoftKeyboardVisible());
        observer.addOnGlobalFocusChangeListener(globalFocusChangeListener);

        inputBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                if (isSoftKeyboardVisible() || hasRegisterInputFocus()) {
                    hideKeyboard();
                    resetInputToOriginalPosition();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        };

        getOnBackPressedDispatcher().addCallback(this, inputBackCallback);
    }

    private void updateBackCallbackState(boolean isKeyboardVisible) {
        if (inputBackCallback != null) {
            inputBackCallback.setEnabled(isKeyboardVisible || hasRegisterInputFocus());
        }
    }

    private boolean isSoftKeyboardVisible() {
        if (registerRoot == null) {
            return false;
        }

        View rootView = registerRoot.getRootView();
        Rect visibleFrame = new Rect();
        rootView.getWindowVisibleDisplayFrame(visibleFrame);

        int screenHeight = rootView.getHeight();
        int keyboardHeight = screenHeight - visibleFrame.bottom;

        return screenHeight > 0 && keyboardHeight > screenHeight * 0.15f;
    }

    private boolean hasRegisterInputFocus() {
        if (inputFields == null) {
            return false;
        }
        for (EditText field : inputFields) {
            if (field != null && field.hasFocus()) {
                return true;
            }
        }
        return false;
    }

    private void hideKeyboard() {
        View target = getCurrentFocus();
        if (target == null) {
            target = registerRoot;
        }
        if (target != null) {
            InputMethodManager imm =
                    (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(target.getWindowToken(), 0);
            }
        }
    }

    private void resetInputToOriginalPosition() {
        if (inputFields != null) {
            for (EditText field : inputFields) {
                if (field != null) {
                    field.clearFocus();
                }
            }
        }
        if (registerContent != null) {
            registerContent.requestFocus();
        }
        if (registerRoot != null) {
            registerRoot.post(() -> registerRoot.smoothScrollTo(0, 0));
        }
        if (inputBackCallback != null) {
            inputBackCallback.setEnabled(false);
        }
    }

    @Override
    protected void onDestroy() {
        if (keyboardLayoutListener != null && registerRoot != null) {
            ViewTreeObserver observer = registerRoot.getViewTreeObserver();
            if (observer.isAlive()) {
                observer.removeOnGlobalLayoutListener(keyboardLayoutListener);
                if (globalFocusChangeListener != null) {
                    observer.removeOnGlobalFocusChangeListener(globalFocusChangeListener);
                }
            }
            keyboardLayoutListener = null;
            globalFocusChangeListener = null;
        }
        super.onDestroy();
    }
}
