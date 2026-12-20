package com.auth.nagarsetu;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Source;

/**
 * Verifies with Firebase Authentication and Firestore server state that the signed-in user
 * still exists and has not been deleted or disabled directly from Firebase Console.
 */
public final class AuthSessionGuard {

    public interface SessionCallback {
        void onValid(@NonNull FirebaseUser user);
        void onInvalid(@Nullable String reason);
    }

    private AuthSessionGuard() {
    }

    public static void verifyActiveSession(@NonNull Context context,
                                           boolean allowOfflineFallback,
                                           @NonNull SessionCallback callback) {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            callback.onInvalid("Please sign in to continue.");
            return;
        }

        user.reload().addOnCompleteListener(reloadTask -> {
            if (!reloadTask.isSuccessful()) {
                Exception error = reloadTask.getException();
                if (isDeletedOrInvalidAuthError(error)) {
                    signOutAndNotify(context, "Your account is no longer active. Please sign in again.");
                    callback.onInvalid("Your account has been removed or disabled.");
                    return;
                }
                if (error instanceof FirebaseNetworkException && allowOfflineFallback) {
                    callback.onValid(user);
                    return;
                }
                String msg = error != null && error.getLocalizedMessage() != null
                        ? error.getLocalizedMessage()
                        : "Unable to verify account status. Check your connection.";
                callback.onInvalid(msg);
                return;
            }

            FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(user.getUid())
                    .get(Source.SERVER)
                    .addOnCompleteListener(docTask -> {
                        if (docTask.isSuccessful()) {
                            DocumentSnapshot doc = docTask.getResult();
                            if (doc != null && !doc.exists()) {
                                signOutAndNotify(context, "Your account record was removed. Please sign in or register again.");
                                callback.onInvalid("Account record no longer exists.");
                                return;
                            }
                            callback.onValid(user);
                            return;
                        }

                        Exception docError = docTask.getException();
                        if (docError instanceof FirebaseFirestoreException) {
                            FirebaseFirestoreException.Code code =
                                    ((FirebaseFirestoreException) docError).getCode();
                            if (code == FirebaseFirestoreException.Code.UNAVAILABLE && allowOfflineFallback) {
                                callback.onValid(user);
                                return;
                            }
                        }
                        if (allowOfflineFallback) {
                            callback.onValid(user);
                        } else {
                            String msg = docError != null && docError.getLocalizedMessage() != null
                                    ? docError.getLocalizedMessage()
                                    : "Could not verify your account. Check your connection.";
                            callback.onInvalid(msg);
                        }
                    });
        });
    }

    public static boolean isDeletedOrInvalidAuthError(@Nullable Exception error) {
        if (error instanceof FirebaseAuthInvalidUserException) {
            return true;
        }
        if (error instanceof FirebaseAuthInvalidCredentialsException) {
            String code = ((FirebaseAuthInvalidCredentialsException) error).getErrorCode();
            return "ERROR_USER_TOKEN_EXPIRED".equals(code)
                    || "ERROR_INVALID_USER_TOKEN".equals(code)
                    || "ERROR_USER_MISMATCH".equals(code);
        }
        if (error instanceof FirebaseAuthException) {
            String code = ((FirebaseAuthException) error).getErrorCode();
            if ("ERROR_USER_NOT_FOUND".equals(code)
                    || "ERROR_USER_DISABLED".equals(code)
                    || "ERROR_USER_TOKEN_EXPIRED".equals(code)
                    || "ERROR_INVALID_USER_TOKEN".equals(code)) {
                return true;
            }
        }
        String msg = error != null && error.getMessage() != null
                ? error.getMessage().toLowerCase(java.util.Locale.ROOT)
                : "";
        return msg.contains("user_not_found")
                || msg.contains("no user record")
                || msg.contains("user-not-found")
                || msg.contains("user has been disabled")
                || msg.contains("token is no longer valid");
    }

    public static void signOutAndRedirectToLogin(@NonNull Context context, @Nullable String toastMessage) {
        signOutAndNotify(context, toastMessage);
        Intent intent = new Intent(context, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        context.startActivity(intent);
        if (context instanceof Activity) {
            ((Activity) context).finish();
        }
    }

    private static void signOutAndNotify(@NonNull Context context, @Nullable String toastMessage) {
        FirebaseAuth.getInstance().signOut();
        if (toastMessage != null && !toastMessage.trim().isEmpty()) {
            Toast.makeText(context.getApplicationContext(), toastMessage, Toast.LENGTH_LONG).show();
        }
    }
}
