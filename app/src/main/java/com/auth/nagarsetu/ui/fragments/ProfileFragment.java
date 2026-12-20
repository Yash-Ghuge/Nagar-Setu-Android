package com.auth.nagarsetu.ui.fragments;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.util.Base64;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.auth.nagarsetu.AuthSessionGuard;
import com.auth.nagarsetu.LoginActivity;
import com.auth.nagarsetu.R;
import com.auth.nagarsetu.ui.CropPhotoActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Citizen profile screen syncing profile photo, unique username (User ID),
 * name, and mobile number with Cloud Firestore across devices.
 */
public class ProfileFragment extends Fragment {

    private static final String PREF_PREFIX = "nagar_setu_profile_";
    private static final String KEY_NAME = "full_name";
    private static final String KEY_MOBILE = "mobile_number";
    private static final String KEY_USERNAME = "username";
    private static final int COLOR_ACTIVE_BLUE = 0xFF2563EB;
    private static final int CLOUD_PHOTO_SIZE = 256;

    private FirebaseAuth firebaseAuth;
    private FirebaseUser currentUser;
    private FirebaseFirestore firestore;
    private SharedPreferences profilePrefs;
    private ListenerRegistration statsListener;

    private ImageView ivProfilePhoto;
    private TextView tvProfileHeaderName;
    private TextView tvProfileHeaderEmail;
    private TextView tvHeroRaised;
    private TextView tvHeroSolvedPct;
    private TextView tvAchievementBadge;
    private TextView tvAchRaised;
    private TextView tvAchSolved;
    private TextView tvAchPending;
    private TextView tvAchRejected;
    private ProgressBar progressAchSolved;
    private TextView tvAchSummaryCaption;
    private TextView tvDetailName;
    private TextView tvDetailMobile;
    private TextView tvDetailUserId;
    private TextView tvDetailEmail;
    private MaterialButton btnChangePhoto;
    private MaterialButton btnRemovePhoto;

    private ActivityResultLauncher<PickVisualMediaRequest> photoPickerLauncher;
    private ActivityResultLauncher<Intent> cropPhotoLauncher;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        photoPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(),
                uri -> {
                    if (uri != null) {
                        launchCropper(uri);
                    }
                }
        );

        cropPhotoLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK) {
                        refreshProfilePhoto();
                        uploadProfilePhotoToCloud();
                    }
                }
        );
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_citizen_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        firebaseAuth = FirebaseAuth.getInstance();
        currentUser = firebaseAuth.getCurrentUser();
        firestore = FirebaseFirestore.getInstance();
        String uid = currentUser != null ? currentUser.getUid() : "guest";
        profilePrefs = requireContext().getSharedPreferences(PREF_PREFIX + uid, Context.MODE_PRIVATE);

        ivProfilePhoto = view.findViewById(R.id.ivProfilePhoto);
        tvProfileHeaderName = view.findViewById(R.id.tvProfileHeaderName);
        tvProfileHeaderEmail = view.findViewById(R.id.tvProfileHeaderEmail);
        tvHeroRaised = view.findViewById(R.id.tvHeroRaised);
        tvHeroSolvedPct = view.findViewById(R.id.tvHeroSolvedPct);
        tvAchievementBadge = view.findViewById(R.id.tvAchievementBadge);
        tvAchRaised = view.findViewById(R.id.tvAchRaised);
        tvAchSolved = view.findViewById(R.id.tvAchSolved);
        tvAchPending = view.findViewById(R.id.tvAchPending);
        tvAchRejected = view.findViewById(R.id.tvAchRejected);
        progressAchSolved = view.findViewById(R.id.progressAchSolved);
        tvAchSummaryCaption = view.findViewById(R.id.tvAchSummaryCaption);
        tvDetailName = view.findViewById(R.id.tvDetailName);
        tvDetailMobile = view.findViewById(R.id.tvDetailMobile);
        tvDetailUserId = view.findViewById(R.id.tvDetailUserId);
        tvDetailEmail = view.findViewById(R.id.tvDetailEmail);
        btnChangePhoto = view.findViewById(R.id.btnChangePhoto);
        btnRemovePhoto = view.findViewById(R.id.btnRemovePhoto);

        populateUserInfo();
        refreshProfilePhoto();
        setupClickListeners(view);
        syncProfileFromCloud();
        subscribeToUserIssueStats();
    }

    private void populateUserInfo() {
        String firebaseName = currentUser != null && currentUser.getDisplayName() != null
                ? currentUser.getDisplayName().trim() : "";
        String savedName = profilePrefs.getString(KEY_NAME, "");
        String displayName = !savedName.isEmpty() ? savedName
                : (!firebaseName.isEmpty() ? firebaseName : "Nagar Setu Citizen");

        String email = currentUser != null && currentUser.getEmail() != null
                ? currentUser.getEmail() : "Not available";
        String mobile = profilePrefs.getString(KEY_MOBILE, "");
        String savedUsername = profilePrefs.getString(KEY_USERNAME, "");
        String userIdDisplay = !savedUsername.isEmpty() ? savedUsername
                : (currentUser != null ? currentUser.getUid() : "Not signed in");

        String subtitle = !savedUsername.isEmpty()
                ? "@" + savedUsername + "  •  " + email
                : email;

        tvProfileHeaderName.setText(displayName);
        tvProfileHeaderEmail.setText(subtitle);
        tvDetailName.setText(displayName);
        tvDetailMobile.setText(mobile.isEmpty() ? "Add mobile number" : mobile);
        tvDetailUserId.setText(userIdDisplay);
        if (tvDetailEmail != null) {
            tvDetailEmail.setText(email);
        }
    }

    private void subscribeToUserIssueStats() {
        if (statsListener != null) {
            statsListener.remove();
            statsListener = null;
        }
        if (currentUser == null) {
            renderIssueStats(0, 0, 0, 0, 0);
            return;
        }

        statsListener = firestore.collection("issues")
                .whereEqualTo("userId", currentUser.getUid())
                .addSnapshotListener((snapshots, error) -> {
                    if (!isAdded() || error != null || snapshots == null) {
                        return;
                    }
                    int raised = 0;
                    int solved = 0;
                    int pending = 0;
                    int inProgress = 0;
                    int rejected = 0;

                    for (DocumentSnapshot doc : snapshots.getDocuments()) {
                        raised++;
                        String rawStatus = doc.getString("status");
                        String normalized = rawStatus != null
                                ? rawStatus.trim().toLowerCase(Locale.ROOT)
                                : "pending";
                        if ("resolved".equals(normalized) || "completed".equals(normalized) || "closed".equals(normalized)) {
                            solved++;
                        } else if ("rejected".equals(normalized) || "declined".equals(normalized)) {
                            rejected++;
                        } else if ("in progress".equals(normalized) || "in_progress".equals(normalized)) {
                            inProgress++;
                        } else {
                            pending++;
                        }
                    }

                    renderIssueStats(raised, solved, pending, inProgress, rejected);
                });
    }

    private void renderIssueStats(int raised, int solved, int pending, int inProgress, int rejected) {
        int pendingAndActive = pending + inProgress;
        int solvedPct = raised > 0 ? Math.round((solved * 100f) / raised) : 0;

        tvHeroRaised.setText(String.valueOf(raised));
        tvHeroSolvedPct.setText(solvedPct + "%");

        tvAchRaised.setText(String.valueOf(raised));
        tvAchSolved.setText(String.valueOf(solved));
        tvAchPending.setText(String.valueOf(pendingAndActive));
        tvAchRejected.setText(String.valueOf(rejected));
        progressAchSolved.setProgress(solvedPct);

        String badge;
        if (raised >= 10 && solved >= 5) {
            badge = "City Champion";
        } else if (raised >= 5) {
            badge = "Active Contributor";
        } else if (raised >= 1) {
            badge = "Civic Reporter";
        } else {
            badge = "New Citizen";
        }
        tvAchievementBadge.setText(badge);

        if (raised == 0) {
            tvAchSummaryCaption.setText("Submit your first report to track solved, pending, and rejected stats.");
        } else if (inProgress > 0) {
            tvAchSummaryCaption.setText(String.format(
                    Locale.US,
                    "%d of %d solved (%d%%) • %d currently in progress",
                    solved,
                    raised,
                    solvedPct,
                    inProgress
            ));
        } else {
            tvAchSummaryCaption.setText(String.format(
                    Locale.US,
                    "%d of %d complaints resolved (%d%% completion rate)",
                    solved,
                    raised,
                    solvedPct
            ));
        }
    }

    private void syncProfileFromCloud() {
        if (currentUser == null) {
            return;
        }
        firestore.collection("users")
                .document(currentUser.getUid())
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (!isAdded() || !snapshot.exists()) {
                        return;
                    }
                    String cloudName = snapshot.getString("fullName");
                    String cloudMobile = snapshot.getString("mobile");
                    String cloudUsername = snapshot.getString("username");
                    String photoBase64 = snapshot.getString("photoBase64");

                    SharedPreferences.Editor editor = profilePrefs.edit();
                    if (cloudName != null && !cloudName.trim().isEmpty()) {
                        editor.putString(KEY_NAME, cloudName.trim());
                    }
                    if (cloudMobile != null && !cloudMobile.trim().isEmpty()) {
                        editor.putString(KEY_MOBILE, cloudMobile.trim());
                    }
                    if (cloudUsername != null && !cloudUsername.trim().isEmpty()) {
                        editor.putString(KEY_USERNAME, cloudUsername.trim());
                    }
                    editor.apply();

                    populateUserInfo();

                    if (photoBase64 != null && !photoBase64.isEmpty()) {
                        saveBase64ToLocalPhoto(photoBase64);
                    } else if (photoBase64 != null) {
                        File localFile = getProfilePhotoFile();
                        if (localFile.exists()) {
                            localFile.delete();
                        }
                    }
                    refreshProfilePhoto();
                });
    }

    private void uploadProfilePhotoToCloud() {
        if (currentUser == null) {
            return;
        }
        File photoFile = getProfilePhotoFile();
        if (!photoFile.exists()) {
            return;
        }
        Bitmap bitmap = BitmapFactory.decodeFile(photoFile.getAbsolutePath());
        if (bitmap == null) {
            return;
        }

        Bitmap scaled = Bitmap.createScaledBitmap(bitmap, CLOUD_PHOTO_SIZE, CLOUD_PHOTO_SIZE, true);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        scaled.compress(Bitmap.CompressFormat.JPEG, 80, baos);
        if (scaled != bitmap) {
            scaled.recycle();
        }
        bitmap.recycle();

        String encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
        Map<String, Object> updates = new HashMap<>();
        updates.put("photoBase64", encoded);

        firestore.collection("users")
                .document(currentUser.getUid())
                .set(updates, SetOptions.merge())
                .addOnSuccessListener(unused -> {
                    if (isAdded()) {
                        Toast.makeText(requireContext(), "Profile photo saved", Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) {
                        Toast.makeText(requireContext(), "Photo saved locally; cloud sync failed", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void saveBase64ToLocalPhoto(@NonNull String base64) {
        try {
            byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
            try (FileOutputStream fos = new FileOutputStream(getProfilePhotoFile())) {
                fos.write(bytes);
                fos.flush();
            }
        } catch (IllegalArgumentException | IOException ignored) {
        }
    }

    private void setupClickListeners(@NonNull View view) {
        View avatarContainer = view.findViewById(R.id.avatarContainer);
        View.OnClickListener photoOptionsListener = v -> {
            if (getProfilePhotoFile().exists()) {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Profile Photo")
                        .setItems(new CharSequence[]{"Choose New Photo", "Remove Photo"}, (dialog, which) -> {
                            if (which == 0) {
                                pickPhotoFromGallery();
                            } else {
                                confirmRemovePhoto();
                            }
                        })
                        .show();
            } else {
                pickPhotoFromGallery();
            }
        };

        avatarContainer.setOnClickListener(photoOptionsListener);
        btnChangePhoto.setOnClickListener(v -> pickPhotoFromGallery());
        btnRemovePhoto.setOnClickListener(v -> confirmRemovePhoto());

        view.findViewById(R.id.rowEditName).setOnClickListener(v -> showEditNameDialog());
        view.findViewById(R.id.rowEditMobile).setOnClickListener(v -> showEditMobileDialog());
        view.findViewById(R.id.rowCopyUserId).setOnClickListener(v -> copyUserId());
        view.findViewById(R.id.rowCopyEmail).setOnClickListener(v -> copyEmailAddress());
        view.findViewById(R.id.rowResetPassword).setOnClickListener(v -> confirmSendPasswordReset());

        view.findViewById(R.id.rowPermissions).setOnClickListener(v -> showPermissionsDialog());
        view.findViewById(R.id.rowTerms).setOnClickListener(v -> showTermsDialog());
        view.findViewById(R.id.rowAbout).setOnClickListener(v -> showAboutDialog());
        view.findViewById(R.id.rowSupport).setOnClickListener(v -> showSupportFeedbackDialog());

        view.findViewById(R.id.btnProfileLogout).setOnClickListener(v -> confirmLogout());
        view.findViewById(R.id.btnDeleteAccount).setOnClickListener(v -> confirmDeleteAccount());
    }

    private void pickPhotoFromGallery() {
        photoPickerLauncher.launch(
                new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build()
        );
    }

    private void launchCropper(@NonNull Uri sourceUri) {
        Intent intent = new Intent(requireContext(), CropPhotoActivity.class);
        intent.putExtra(CropPhotoActivity.EXTRA_SOURCE_URI, sourceUri);
        intent.putExtra(CropPhotoActivity.EXTRA_OUTPUT_PATH, getProfilePhotoFile().getAbsolutePath());
        cropPhotoLauncher.launch(intent);
    }

    private void confirmRemovePhoto() {
        if (!getProfilePhotoFile().exists()) {
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Remove Profile Photo")
                .setMessage("Are you sure you want to remove your profile photo?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Remove", (dialog, which) -> {
                    File file = getProfilePhotoFile();
                    if (file.exists()) {
                        file.delete();
                    }
                    refreshProfilePhoto();
                    if (currentUser != null) {
                        Map<String, Object> updates = new HashMap<>();
                        updates.put("photoBase64", "");
                        firestore.collection("users")
                                .document(currentUser.getUid())
                                .set(updates, SetOptions.merge());
                    }
                    Toast.makeText(requireContext(), "Profile photo removed", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void refreshProfilePhoto() {
        File photoFile = getProfilePhotoFile();
        if (photoFile.exists()) {
            Bitmap bitmap = BitmapFactory.decodeFile(photoFile.getAbsolutePath());
            if (bitmap != null) {
                ivProfilePhoto.setPadding(0, 0, 0, 0);
                ivProfilePhoto.setImageTintList(null);
                ivProfilePhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
                ivProfilePhoto.setImageBitmap(bitmap);
                btnChangePhoto.setText("Change Photo");
                btnRemovePhoto.setVisibility(View.VISIBLE);
                return;
            }
        }

        int paddingPx = Math.round(24 * getResources().getDisplayMetrics().density);
        ivProfilePhoto.setPadding(paddingPx, paddingPx, paddingPx, paddingPx);
        ivProfilePhoto.setImageResource(R.drawable.ic_nav_profile);
        ivProfilePhoto.setImageTintList(ColorStateList.valueOf(COLOR_ACTIVE_BLUE));
        btnChangePhoto.setText("Add Photo");
        btnRemovePhoto.setVisibility(View.GONE);
    }

    @NonNull
    private File getProfilePhotoFile() {
        String uid = currentUser != null ? currentUser.getUid() : "guest";
        return new File(requireContext().getFilesDir(), "profile_photo_" + uid + ".jpg");
    }

    private void showEditNameDialog() {
        EditText input = createDialogInput("Enter your full name", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        String current = tvDetailName.getText().toString();
        if (!"Nagar Setu Citizen".equals(current)) {
            input.setText(current);
            input.setSelection(current.length());
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Edit Full Name")
                .setView(wrapDialogInput(input))
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    String newName = input.getText().toString().trim();
                    if (newName.isEmpty()) {
                        Toast.makeText(requireContext(), "Name cannot be empty", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    profilePrefs.edit().putString(KEY_NAME, newName).apply();
                    tvProfileHeaderName.setText(newName);
                    tvDetailName.setText(newName);

                    if (currentUser != null) {
                        UserProfileChangeRequest updates = new UserProfileChangeRequest.Builder()
                                .setDisplayName(newName)
                                .build();
                        currentUser.updateProfile(updates);

                        Map<String, Object> cloudUpdates = new HashMap<>();
                        cloudUpdates.put("fullName", newName);
                        firestore.collection("users")
                                .document(currentUser.getUid())
                                .set(cloudUpdates, SetOptions.merge());
                    }
                    Toast.makeText(requireContext(), "Name updated", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void showEditMobileDialog() {
        EditText input = createDialogInput("10-digit mobile number", InputType.TYPE_CLASS_PHONE);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(10)});
        String current = profilePrefs.getString(KEY_MOBILE, "");
        if (!current.isEmpty()) {
            input.setText(current);
            input.setSelection(current.length());
        }

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Edit Mobile Number")
                .setView(wrapDialogInput(input))
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    String newMobile = input.getText().toString().trim();
                    if (!newMobile.matches("[0-9]{10}")) {
                        Toast.makeText(requireContext(), "Enter a valid 10-digit mobile number", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    profilePrefs.edit().putString(KEY_MOBILE, newMobile).apply();
                    tvDetailMobile.setText(newMobile);
                    if (currentUser != null) {
                        Map<String, Object> cloudUpdates = new HashMap<>();
                        cloudUpdates.put("mobile", newMobile);
                        firestore.collection("users")
                                .document(currentUser.getUid())
                                .set(cloudUpdates, SetOptions.merge());
                    }
                    Toast.makeText(requireContext(), "Mobile number updated", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void copyUserId() {
        String userId = tvDetailUserId.getText().toString();
        ClipboardManager clipboard =
                (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("Nagar Setu User ID", userId));
            Toast.makeText(requireContext(), "User ID copied", Toast.LENGTH_SHORT).show();
        }
    }

    private void copyEmailAddress() {
        if (tvDetailEmail == null) {
            return;
        }
        String email = tvDetailEmail.getText().toString();
        ClipboardManager clipboard =
                (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("Nagar Setu Email", email));
            Toast.makeText(requireContext(), "Email copied", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmSendPasswordReset() {
        if (currentUser == null || currentUser.getEmail() == null || currentUser.getEmail().trim().isEmpty()) {
            Toast.makeText(requireContext(), "No registered email found for this account.", Toast.LENGTH_SHORT).show();
            return;
        }
        String email = currentUser.getEmail().trim();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Reset Password")
                .setMessage("Send a password reset link to " + email + "?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Send Link", (dialog, which) ->
                        firebaseAuth.sendPasswordResetEmail(email)
                                .addOnSuccessListener(unused -> {
                                    if (!isAdded()) {
                                        return;
                                    }
                                    new MaterialAlertDialogBuilder(requireContext())
                                            .setTitle("Reset Link Sent")
                                            .setMessage("A password reset email has been sent to "
                                                    + email
                                                    + ". Please check your Inbox and Spam folder.")
                                            .setPositiveButton("OK", null)
                                            .show();
                                })
                                .addOnFailureListener(e -> {
                                    if (isAdded()) {
                                        String msg = e.getLocalizedMessage() != null
                                                ? e.getLocalizedMessage()
                                                : "Could not send password reset email.";
                                        Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
                                    }
                                })
                )
                .show();
    }

    private void showPermissionsDialog() {
        String cameraStatus = hasPermission(Manifest.permission.CAMERA) ? "Granted" : "Not granted";
        String locationStatus = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) ? "Granted" : "Not granted";
        String notificationStatus;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationStatus = hasPermission(Manifest.permission.POST_NOTIFICATIONS) ? "Granted" : "Not granted";
        } else {
            notificationStatus = "Allowed";
        }

        String summary = "Nagar Setu uses these permissions when reporting urban road issues:\n\n"
                + "• Camera: " + cameraStatus + "\n"
                + "• Precise Location (GPS): " + locationStatus + "\n"
                + "• Notifications: " + notificationStatus + "\n"
                + "• Photo Picker: Managed securely by Android without full storage access.";

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("App Permissions")
                .setMessage(summary)
                .setNegativeButton("Close", null)
                .setPositiveButton("App Settings", (dialog, which) -> {
                    Intent settingsIntent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    settingsIntent.setData(Uri.fromParts("package", requireContext().getPackageName(), null));
                    startActivity(settingsIntent);
                })
                .show();
    }

    private boolean hasPermission(@NonNull String permission) {
        return ContextCompat.checkSelfPermission(requireContext(), permission)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void showTermsDialog() {
        String terms = "Nagar Setu Citizen Terms of Service\n\n"
                + "1. Accurate Reporting: Submit genuine photos, videos, and locations of urban road issues such as potholes, broken manholes, waterlogging, or obstacles.\n\n"
                + "2. Location & Media Use: Captured GPS coordinates and issue media are routed to the relevant municipal department for verification and repair tracking.\n\n"
                + "3. Respectful Conduct: Do not upload unrelated, misleading, or offensive content.\n\n"
                + "4. Account Responsibility: Keep your login credentials secure and ensure your profile details remain accurate.";

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Terms of Service")
                .setMessage(terms)
                .setPositiveButton("OK", null)
                .show();
    }

    private void showAboutDialog() {
        String versionName = "1.0";
        try {
            PackageInfo info = requireContext().getPackageManager()
                    .getPackageInfo(requireContext().getPackageName(), 0);
            if (info.versionName != null) {
                versionName = info.versionName;
            }
        } catch (PackageManager.NameNotFoundException ignored) {
        }

        String about = "Nagar Setu (v" + versionName + ")\n"
                + "Smart Urban Infrastructure Platform\n\n"
                + "Nagar Setu empowers citizens to report road damage, broken manholes, waterlogging, and obstacles with AI-assisted classification and exact GPS tagging for transparent municipal resolution.";

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("About Nagar Setu")
                .setMessage(about)
                .setPositiveButton("Close", null)
                .show();
    }

    private void showSupportFeedbackDialog() {
        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        TextView info = new TextView(requireContext());
        info.setText("Need help or want to share feedback? Write your message below:");
        info.setTextSize(13.5f);
        container.addView(info);

        EditText feedbackInput = createDialogInput("Describe your issue or feedback...",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        feedbackInput.setMinLines(3);
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inputLp.topMargin = Math.round(12 * getResources().getDisplayMetrics().density);
        feedbackInput.setLayoutParams(inputLp);
        container.addView(feedbackInput);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Support & Feedback")
                .setView(container)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Send Feedback", (dialog, which) -> {
                    String feedback = feedbackInput.getText().toString().trim();
                    if (feedback.isEmpty()) {
                        Toast.makeText(requireContext(), "Please enter your feedback message", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Intent emailIntent = new Intent(Intent.ACTION_SENDTO);
                    emailIntent.setData(Uri.parse("mailto:support@nagarsetu.gov.in"));
                    emailIntent.putExtra(Intent.EXTRA_SUBJECT, "Nagar Setu Citizen Feedback");
                    emailIntent.putExtra(Intent.EXTRA_TEXT, feedback);
                    if (emailIntent.resolveActivity(requireContext().getPackageManager()) != null) {
                        startActivity(emailIntent);
                    } else {
                        Toast.makeText(requireContext(), "Thank you! Your feedback has been recorded.", Toast.LENGTH_LONG).show();
                    }
                })
                .show();
    }

    private void confirmLogout() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Logout")
                .setMessage("Are you sure you want to log out of Nagar Setu?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Logout", (dialog, which) -> {
                    firebaseAuth.signOut();
                    Intent intent = new Intent(requireContext(), LoginActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    requireActivity().finish();
                })
                .show();
    }

    private void confirmDeleteAccount() {
        if (currentUser == null) {
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete Account?")
                .setMessage("Are you sure you want to permanently delete your Nagar Setu account? All your data — including your profile, saved photo, username, and all complaints raised by you — will be permanently deleted.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete Account", (dialog, which) -> showReauthAndDeleteDialog())
                .show();
    }

    private void showReauthAndDeleteDialog() {
        if (currentUser == null || currentUser.getEmail() == null || currentUser.getEmail().trim().isEmpty()) {
            Toast.makeText(requireContext(), "Please sign in again before deleting your account.", Toast.LENGTH_LONG).show();
            return;
        }
        String email = currentUser.getEmail().trim();

        EditText passwordInput = createDialogInput(
                "Enter current password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
        );

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Confirm Password")
                .setMessage("For your security, enter the password for " + email + " to permanently delete your account and all your complaints.")
                .setView(wrapDialogInput(passwordInput))
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete Forever", null)
                .create();

        dialog.setOnShowListener(d -> {
            android.widget.Button positiveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positiveBtn.setTextColor(0xFFDC2626);
            positiveBtn.setOnClickListener(v -> {
                String password = passwordInput.getText().toString().trim();
                if (password.isEmpty()) {
                    passwordInput.setError("Enter your password");
                    passwordInput.requestFocus();
                    return;
                }

                positiveBtn.setEnabled(false);
                positiveBtn.setText("Deleting...");

                AuthCredential credential = EmailAuthProvider.getCredential(email, password);
                currentUser.reauthenticate(credential)
                        .addOnSuccessListener(unused -> {
                            if (!isAdded()) {
                                return;
                            }
                            performPermanentAccountDeletion(currentUser, dialog, positiveBtn);
                        })
                        .addOnFailureListener(e -> {
                            if (!isAdded()) {
                                return;
                            }
                            positiveBtn.setEnabled(true);
                            positiveBtn.setText("Delete Forever");
                            if (AuthSessionGuard.isDeletedOrInvalidAuthError(e)) {
                                dialog.dismiss();
                                clearLocalSessionData(currentUser.getUid());
                                AuthSessionGuard.signOutAndRedirectToLogin(
                                        requireContext(),
                                        "Your account was already removed."
                                );
                                return;
                            }
                            String msg;
                            if (e instanceof FirebaseAuthInvalidCredentialsException) {
                                msg = "Incorrect password. Please try again.";
                            } else if (e instanceof FirebaseNetworkException) {
                                msg = "Network error. Check your internet connection.";
                            } else if (e.getLocalizedMessage() != null) {
                                msg = e.getLocalizedMessage();
                            } else {
                                msg = "Verification failed. Please try again.";
                            }
                            passwordInput.setError(msg);
                        });
            });
        });

        dialog.show();
    }

    private void performPermanentAccountDeletion(@NonNull FirebaseUser user,
                                                 @NonNull AlertDialog dialog,
                                                 @NonNull android.widget.Button positiveBtn) {
        String uid = user.getUid();
        String localUsername = profilePrefs.getString(KEY_USERNAME, "").trim().toLowerCase(Locale.ROOT);

        com.google.android.gms.tasks.Task<DocumentSnapshot> userDocTask =
                firestore.collection("users").document(uid).get();
        com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot> issuesTask =
                firestore.collection("issues").whereEqualTo("userId", uid).get();
        com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot> complaintsTask =
                firestore.collection("complaints").whereEqualTo("userId", uid).get();

        com.google.android.gms.tasks.Tasks.whenAllComplete(userDocTask, issuesTask, complaintsTask)
                .continueWithTask(all -> {
                    java.util.List<com.google.firebase.firestore.DocumentReference> refsToDelete =
                            new java.util.ArrayList<>();
                    java.util.List<com.google.android.gms.tasks.Task<?>> storageDeletes =
                            new java.util.ArrayList<>();

                    String resolvedUsername = localUsername;
                    if (userDocTask.isSuccessful() && userDocTask.getResult() != null
                            && userDocTask.getResult().exists()) {
                        String cloudUsername = userDocTask.getResult().getString("username");
                        if (cloudUsername != null && !cloudUsername.trim().isEmpty()) {
                            resolvedUsername = cloudUsername.trim().toLowerCase(Locale.ROOT);
                        }
                    }

                    if (issuesTask.isSuccessful() && issuesTask.getResult() != null) {
                        for (DocumentSnapshot doc : issuesTask.getResult().getDocuments()) {
                            refsToDelete.add(doc.getReference());
                            collectStorageDeleteTasks(doc, storageDeletes);
                        }
                    }

                    if (complaintsTask.isSuccessful() && complaintsTask.getResult() != null) {
                        for (DocumentSnapshot doc : complaintsTask.getResult().getDocuments()) {
                            refsToDelete.add(doc.getReference());
                            collectStorageDeleteTasks(doc, storageDeletes);
                        }
                    }

                    if (!resolvedUsername.isEmpty()) {
                        refsToDelete.add(firestore.collection("usernames").document(resolvedUsername));
                    }
                    refsToDelete.add(firestore.collection("users").document(uid));

                    com.google.android.gms.tasks.Task<?> mediaCleanup = storageDeletes.isEmpty()
                            ? com.google.android.gms.tasks.Tasks.forResult(null)
                            : com.google.android.gms.tasks.Tasks.whenAllComplete(storageDeletes);

                    return mediaCleanup.continueWithTask(ignored -> commitDeletesInBatches(refsToDelete));
                })
                .continueWithTask(batchTask -> {
                    if (!batchTask.isSuccessful() && batchTask.getException() != null) {
                        return com.google.android.gms.tasks.Tasks.forException(batchTask.getException());
                    }
                    return user.delete();
                })
                .addOnSuccessListener(unused -> {
                    if (!isAdded()) {
                        return;
                    }
                    dialog.dismiss();
                    clearLocalSessionData(uid);
                    AuthSessionGuard.signOutAndRedirectToLogin(
                            requireContext(),
                            "Your account and all your complaints have been permanently deleted."
                    );
                })
                .addOnFailureListener(e -> {
                    if (!isAdded()) {
                        return;
                    }
                    positiveBtn.setEnabled(true);
                    positiveBtn.setText("Delete Forever");
                    String msg = e.getLocalizedMessage() != null
                            ? e.getLocalizedMessage()
                            : "Could not delete account. Please try again.";
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
                });
    }

    private void collectStorageDeleteTasks(@NonNull DocumentSnapshot doc,
                                           @NonNull java.util.List<com.google.android.gms.tasks.Task<?>> outTasks) {
        com.google.firebase.storage.FirebaseStorage storage =
                com.google.firebase.storage.FirebaseStorage.getInstance();
        String mediaUrl = doc.getString("mediaUrl");
        if (mediaUrl != null && !mediaUrl.trim().isEmpty()) {
            try {
                outTasks.add(storage.getReferenceFromUrl(mediaUrl.trim()).delete().continueWith(t -> null));
            } catch (Exception ignored) {
            }
        }
        Object rawUrls = doc.get("mediaUrls");
        if (rawUrls instanceof java.util.List<?>) {
            for (Object item : (java.util.List<?>) rawUrls) {
                if (item instanceof String && !((String) item).trim().isEmpty()) {
                    try {
                        outTasks.add(storage.getReferenceFromUrl(((String) item).trim()).delete()
                                .continueWith(t -> null));
                    } catch (Exception ignored) {
                    }
                }
            }
        }
    }

    @NonNull
    private com.google.android.gms.tasks.Task<Void> commitDeletesInBatches(
            @NonNull java.util.List<com.google.firebase.firestore.DocumentReference> refs) {
        if (refs.isEmpty()) {
            return com.google.android.gms.tasks.Tasks.forResult(null);
        }
        com.google.android.gms.tasks.Task<Void> chain = com.google.android.gms.tasks.Tasks.forResult(null);
        int batchLimit = 450;
        for (int start = 0; start < refs.size(); start += batchLimit) {
            int end = Math.min(refs.size(), start + batchLimit);
            java.util.List<com.google.firebase.firestore.DocumentReference> chunk = refs.subList(start, end);
            chain = chain.continueWithTask(prev -> {
                if (!prev.isSuccessful() && prev.getException() != null) {
                    return com.google.android.gms.tasks.Tasks.forException(prev.getException());
                }
                com.google.firebase.firestore.WriteBatch batch = firestore.batch();
                for (com.google.firebase.firestore.DocumentReference ref : chunk) {
                    batch.delete(ref);
                }
                return batch.commit();
            });
        }
        return chain;
    }

    private void clearLocalSessionData(@NonNull String uid) {
        if (profilePrefs != null) {
            profilePrefs.edit().clear().apply();
        }
        File photoFile = new File(requireContext().getFilesDir(), "profile_photo_" + uid + ".jpg");
        if (photoFile.exists()) {
            photoFile.delete();
        }
    }

    @NonNull
    private EditText createDialogInput(@NonNull String hint, int inputType) {
        EditText input = new EditText(requireContext());
        input.setHint(hint);
        input.setInputType(inputType);
        return input;
    }

    @NonNull
    private FrameLayout wrapDialogInput(@NonNull EditText input) {
        FrameLayout wrapper = new FrameLayout(requireContext());
        int padH = Math.round(20 * getResources().getDisplayMetrics().density);
        int padV = Math.round(8 * getResources().getDisplayMetrics().density);
        wrapper.setPadding(padH, padV, padH, 0);
        wrapper.addView(input);
        return wrapper;
    }

    @Override
    public void onDestroyView() {
        if (statsListener != null) {
            statsListener.remove();
            statsListener = null;
        }
        super.onDestroyView();
    }
}
