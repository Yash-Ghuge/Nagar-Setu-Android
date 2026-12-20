package com.auth.nagarsetu.ui.fragments;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Base64;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.MimeTypeMap;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.location.LocationManagerCompat;
import androidx.fragment.app.Fragment;

import com.auth.nagarsetu.AuthSessionGuard;
import com.auth.nagarsetu.R;
import com.auth.nagarsetu.ai.CivicIssueAnalyzer;
import com.auth.nagarsetu.ai.OfflineGarbageDetector;
import com.auth.nagarsetu.ai.OfflineRoadClassifier;
import com.auth.nagarsetu.ai.OfflineTrafficSignConditionDetector;
import com.auth.nagarsetu.ui.CitizenBottomNavigationView.Destination;
import com.auth.nagarsetu.ui.CitizenHomeFragment;
import com.auth.nagarsetu.ui.SubmissionSuccessDialog;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Citizen complaint reporting screen supporting photo/video capture or upload,
 * GPS location capture, category selection, Firebase Storage upload, and Firestore persistence.
 */
public class ReportIssueFragment extends Fragment {

    private static final String STATUS_PENDING = "Pending";
    private static final int MAX_IMAGES = 3;

    private ImageView ivMediaPreview;
    private View layoutMediaEmpty;
    private View layoutMediaActions;
    private View layoutExtraImages;
    private TextView tvExtraImagesLabel;
    private MaterialButton btnAddExtraImage;
    private LinearLayout layoutExtraThumbs;
    private View layoutAiAnalyzing;
    private View layoutAiReviewCard;
    private TextView tvAiReviewTitle;
    private TextView tvAiIssueSummary;
    private TextView tvAiDescription;
    private TextView tvAiSuggestion;
    private MaterialButton btnRetryAnalysis;
    private MaterialButton btnApplyAiSuggestion;
    private MaterialButton btnVerifyGemini;
    private TextView tvVideoBadge;
    private MaterialButton btnRemoveMedia;
    private HorizontalScrollView hsvCategories;
    private ChipGroup cgCategories;
    private TextView tvGpsCoords;
    private TextView tvGpsAddress;
    private MaterialButton btnCaptureGps;
    private TextInputLayout tilDescription;
    private TextInputEditText etDescription;
    private ProgressBar progressSubmit;
    private MaterialButton btnSubmitComplaint;

    private FirebaseAuth firebaseAuth;
    private FirebaseFirestore firestore;
    private FirebaseStorage firebaseStorage;
    private FusedLocationProviderClient fusedLocationClient;
    private CivicIssueAnalyzer civicIssueAnalyzer;
    private OfflineRoadClassifier offlineRoadClassifier;
    private OfflineGarbageDetector offlineGarbageDetector;
    private OfflineTrafficSignConditionDetector offlineTrafficSignDetector;

    private final ExecutorService backgroundExecutor = Executors.newCachedThreadPool();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private Uri pendingCameraUri;
    private Uri selectedMediaUri;
    private String selectedMediaType = ""; // "image" or "video"
    private boolean pendingVideoCapture = false;
    private boolean pendingExtraPhotoCapture = false;
    private boolean hasPromptedExtraImages = false;
    private final List<Uri> extraImageUris = new ArrayList<>();
    private int activeAnalysisToken = 0;
    private boolean isAnalyzing = false;
    private CivicIssueAnalyzer.AnalysisResult latestAiResult;
    private OfflineRoadClassifier.ClassificationResult latestOfflineResult;
    private OfflineGarbageDetector.DetectionResult latestGarbageResult;
    private OfflineTrafficSignConditionDetector.DetectionResult latestTrafficSignResult;
    private String pendingPreselectedCategory;

    private boolean hasLocation = false;
    private double capturedLatitude = 0.0;
    private double capturedLongitude = 0.0;
    private String capturedAddress = "";

    private ActivityResultLauncher<String> cameraPermissionLauncher;
    private ActivityResultLauncher<String[]> locationPermissionLauncher;
    private ActivityResultLauncher<Uri> takePictureLauncher;
    private ActivityResultLauncher<Uri> takeExtraPictureLauncher;
    private ActivityResultLauncher<Uri> captureVideoLauncher;
    private ActivityResultLauncher<PickVisualMediaRequest> pickMediaLauncher;
    private ActivityResultLauncher<PickVisualMediaRequest> pickExtraImagesLauncher;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        cameraPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (granted) {
                        if (pendingExtraPhotoCapture) {
                            pendingExtraPhotoCapture = false;
                            launchExtraPhotoCapture();
                        } else if (pendingVideoCapture) {
                            launchVideoCapture();
                        } else {
                            launchPhotoCapture();
                        }
                    } else {
                        pendingExtraPhotoCapture = false;
                        showPermissionSettingsDialog(
                                "Camera Permission Required",
                                "Please allow Camera permission in App Settings to capture photos or videos of road issues."
                        );
                    }
                }
        );

        locationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                permissions -> {
                    boolean fineGranted = Boolean.TRUE.equals(permissions.get(Manifest.permission.ACCESS_FINE_LOCATION));
                    boolean coarseGranted = Boolean.TRUE.equals(permissions.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                    if (fineGranted || coarseGranted) {
                        fetchCurrentLocation();
                    } else {
                        showPermissionSettingsDialog(
                                "Location Permission Required",
                                "Please allow Location permission so Nagar Setu can attach exact GPS coordinates to your complaint."
                        );
                    }
                }
        );

        takePictureLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicture(),
                success -> {
                    if (success && pendingCameraUri != null) {
                        onMediaSelected(pendingCameraUri, "image");
                    }
                }
        );

        takeExtraPictureLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicture(),
                success -> {
                    if (success && pendingCameraUri != null) {
                        addExtraImages(Collections.singletonList(pendingCameraUri));
                    }
                }
        );

        captureVideoLauncher = registerForActivityResult(
                new ActivityResultContracts.CaptureVideo(),
                success -> {
                    if (success && pendingCameraUri != null) {
                        onMediaSelected(pendingCameraUri, "video");
                    }
                }
        );

        pickMediaLauncher = registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(),
                uri -> {
                    if (uri != null) {
                        String mimeType = requireContext().getContentResolver().getType(uri);
                        String type = (mimeType != null && mimeType.startsWith("video/")) ? "video" : "image";
                        onMediaSelected(uri, type);
                    }
                }
        );

        pickExtraImagesLauncher = registerForActivityResult(
                new ActivityResultContracts.PickMultipleVisualMedia(2),
                uris -> {
                    if (uris != null && !uris.isEmpty()) {
                        addExtraImages(uris);
                    }
                }
        );
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_report_issue, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        firebaseAuth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();
        firebaseStorage = FirebaseStorage.getInstance();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireActivity());
        civicIssueAnalyzer = new CivicIssueAnalyzer();
        offlineRoadClassifier = new OfflineRoadClassifier(requireContext().getApplicationContext());
        offlineGarbageDetector = new OfflineGarbageDetector(requireContext().getApplicationContext());
        offlineTrafficSignDetector = new OfflineTrafficSignConditionDetector(requireContext().getApplicationContext());

        ivMediaPreview = view.findViewById(R.id.ivMediaPreview);
        layoutMediaEmpty = view.findViewById(R.id.layoutMediaEmpty);
        layoutMediaActions = view.findViewById(R.id.layoutMediaActions);
        layoutExtraImages = view.findViewById(R.id.layoutExtraImages);
        tvExtraImagesLabel = view.findViewById(R.id.tvExtraImagesLabel);
        btnAddExtraImage = view.findViewById(R.id.btnAddExtraImage);
        layoutExtraThumbs = view.findViewById(R.id.layoutExtraThumbs);
        layoutAiAnalyzing = view.findViewById(R.id.layoutAiAnalyzing);
        layoutAiReviewCard = view.findViewById(R.id.layoutAiReviewCard);
        tvAiReviewTitle = view.findViewById(R.id.tvAiReviewTitle);
        tvAiIssueSummary = view.findViewById(R.id.tvAiIssueSummary);
        tvAiDescription = view.findViewById(R.id.tvAiDescription);
        tvAiSuggestion = view.findViewById(R.id.tvAiSuggestion);
        btnRetryAnalysis = view.findViewById(R.id.btnRetryAnalysis);
        btnApplyAiSuggestion = view.findViewById(R.id.btnApplyAiSuggestion);
        btnVerifyGemini = view.findViewById(R.id.btnVerifyGemini);
        tvVideoBadge = view.findViewById(R.id.tvVideoBadge);
        btnRemoveMedia = view.findViewById(R.id.btnRemoveMedia);
        hsvCategories = view.findViewById(R.id.hsvCategories);
        cgCategories = view.findViewById(R.id.cgCategories);
        tvGpsCoords = view.findViewById(R.id.tvGpsCoords);
        tvGpsAddress = view.findViewById(R.id.tvGpsAddress);
        btnCaptureGps = view.findViewById(R.id.btnCaptureGps);
        tilDescription = view.findViewById(R.id.tilDescription);
        etDescription = view.findViewById(R.id.etDescription);
        progressSubmit = view.findViewById(R.id.progressSubmit);
        btnSubmitComplaint = view.findViewById(R.id.btnSubmitComplaint);

        view.findViewById(R.id.btnTakePhoto).setOnClickListener(v -> startCameraFlow(false));
        view.findViewById(R.id.btnRecordVideo).setOnClickListener(v -> startCameraFlow(true));
        view.findViewById(R.id.btnPickGallery).setOnClickListener(v ->
                pickMediaLauncher.launch(
                        new PickVisualMediaRequest.Builder()
                                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageAndVideo.INSTANCE)
                                .build()
                )
        );
        btnRemoveMedia.setOnClickListener(v -> clearSelectedMedia());
        btnAddExtraImage.setOnClickListener(v -> showExtraImageSourceDialog());
        btnCaptureGps.setOnClickListener(v -> requestLocationPermissionAndFetch());
        btnSubmitComplaint.setOnClickListener(v -> validateAndSubmitComplaint());
        btnRetryAnalysis.setOnClickListener(v -> {
            if (selectedMediaUri != null && "image".equals(selectedMediaType)) {
                startImageAnalysis(selectedMediaUri, true);
            }
        });
        btnApplyAiSuggestion.setOnClickListener(v -> applyAiSuggestionToForm());
        btnVerifyGemini.setOnClickListener(v -> {
            if (selectedMediaUri != null && "image".equals(selectedMediaType)) {
                startGeminiVerification(selectedMediaUri, true);
            }
        });

        if (pendingPreselectedCategory != null && !pendingPreselectedCategory.trim().isEmpty()) {
            applyPreselectedCategory(pendingPreselectedCategory);
            pendingPreselectedCategory = null;
        }
    }

    public void preselectCategory(@NonNull String categoryName) {
        if (cgCategories != null) {
            applyPreselectedCategory(categoryName);
            pendingPreselectedCategory = null;
        } else {
            pendingPreselectedCategory = categoryName;
        }
    }

    private void applyPreselectedCategory(@NonNull String categoryName) {
        String lower = categoryName.trim().toLowerCase(Locale.ROOT);
        int chipId;
        if (lower.contains("water") || lower.contains("flood")) {
            chipId = R.id.chipWaterlogging;
        } else if (lower.contains("drain")) {
            chipId = R.id.chipDrainage;
        } else if (lower.contains("streetlight") || lower.contains("light")) {
            chipId = R.id.chipStreetlights;
        } else if (lower.contains("garbage") || lower.contains("waste") || lower.contains("trash")) {
            chipId = R.id.chipGarbage;
        } else if (lower.contains("pothole")) {
            chipId = R.id.chipPotholes;
        } else {
            chipId = R.id.chipDamagedRoads;
        }
        selectCategoryChip(chipId);
    }

    private void selectCategoryChip(@IdRes int chipId) {
        if (cgCategories == null) {
            return;
        }
        cgCategories.check(chipId);
        if (hsvCategories != null) {
            hsvCategories.post(() -> {
                if (cgCategories == null || hsvCategories == null) {
                    return;
                }
                View chip = cgCategories.findViewById(chipId);
                if (chip != null) {
                    int targetX = Math.max(0, chip.getLeft() - (hsvCategories.getWidth() - chip.getWidth()) / 2);
                    hsvCategories.smoothScrollTo(targetX, 0);
                }
            });
        }
    }

    private void startCameraFlow(boolean isVideo) {
        pendingVideoCapture = isVideo;
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            if (isVideo) {
                launchVideoCapture();
            } else {
                launchPhotoCapture();
            }
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void launchPhotoCapture() {
        try {
            File photoFile = File.createTempFile("issue_photo_", ".jpg", requireContext().getCacheDir());
            pendingCameraUri = FileProvider.getUriForFile(
                    requireContext(),
                    requireContext().getPackageName() + ".fileprovider",
                    photoFile
            );
            takePictureLauncher.launch(pendingCameraUri);
        } catch (IOException e) {
            Toast.makeText(requireContext(), "Could not start camera", Toast.LENGTH_SHORT).show();
        }
    }

    private void launchVideoCapture() {
        try {
            File videoFile = File.createTempFile("issue_video_", ".mp4", requireContext().getCacheDir());
            pendingCameraUri = FileProvider.getUriForFile(
                    requireContext(),
                    requireContext().getPackageName() + ".fileprovider",
                    videoFile
            );
            captureVideoLauncher.launch(pendingCameraUri);
        } catch (IOException e) {
            Toast.makeText(requireContext(), "Could not start video recorder", Toast.LENGTH_SHORT).show();
        }
    }

    private void onMediaSelected(@NonNull Uri uri, @NonNull String mediaType) {
        selectedMediaUri = uri;
        selectedMediaType = mediaType;
        extraImageUris.clear();
        hasPromptedExtraImages = false;
        renderExtraImagesStrip();

        layoutMediaEmpty.setVisibility(View.GONE);
        if (layoutMediaActions != null) {
            layoutMediaActions.setVisibility(View.GONE);
        }
        ivMediaPreview.setVisibility(View.VISIBLE);
        btnRemoveMedia.setVisibility(View.VISIBLE);

        if ("video".equals(mediaType)) {
            activeAnalysisToken++;
            isAnalyzing = false;
            latestAiResult = null;
            latestOfflineResult = null;
            latestGarbageResult = null;
            latestTrafficSignResult = null;
            layoutAiAnalyzing.setVisibility(View.GONE);
            layoutAiReviewCard.setVisibility(View.GONE);
            tvVideoBadge.setVisibility(View.VISIBLE);
            loadVideoThumbnailAsync(uri);
        } else {
            tvVideoBadge.setVisibility(View.GONE);
            ivMediaPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            ivMediaPreview.setImageURI(uri);
            startImageAnalysis(uri, false);
        }
    }

    private void startImageAnalysis(@NonNull Uri imageUri, boolean allowRestart) {
        if (isAnalyzing && !allowRestart) {
            return;
        }
        if (offlineRoadClassifier == null) {
            return;
        }

        final int token = ++activeAnalysisToken;
        isAnalyzing = true;
        latestAiResult = null;
        latestOfflineResult = null;
        latestGarbageResult = null;
        latestTrafficSignResult = null;
        layoutAiAnalyzing.setVisibility(View.VISIBLE);
        layoutAiReviewCard.setVisibility(View.GONE);
        btnRetryAnalysis.setEnabled(false);
        btnVerifyGemini.setEnabled(false);

        offlineRoadClassifier.classifyImageAsync(
                imageUri,
                backgroundExecutor,
                new OfflineRoadClassifier.ClassificationCallback() {
                    @Override
                    public void onSuccess(@NonNull OfflineRoadClassifier.ClassificationResult result) {
                        if (!isAdded() || token != activeAnalysisToken || selectedMediaUri == null) {
                            return;
                        }
                        latestOfflineResult = result;
                        runSecondaryOfflineDetectors(imageUri, token);
                    }

                    @Override
                    public void onError(@NonNull String errorMessage) {
                        if (!isAdded() || token != activeAnalysisToken) {
                            return;
                        }
                        runSecondaryOfflineDetectors(imageUri, token);
                    }
                }
        );
    }

    private void runSecondaryOfflineDetectors(@NonNull Uri imageUri, int token) {
        backgroundExecutor.execute(() -> {
            OfflineGarbageDetector.DetectionResult garbageRes = null;
            OfflineTrafficSignConditionDetector.DetectionResult signRes = null;
            try {
                if (offlineGarbageDetector != null) {
                    garbageRes = offlineGarbageDetector.detectSync(imageUri);
                }
            } catch (Exception ignored) {
            }
            try {
                if (offlineTrafficSignDetector != null) {
                    signRes = offlineTrafficSignDetector.detectSync(imageUri);
                }
            } catch (Exception ignored) {
            }

            final OfflineGarbageDetector.DetectionResult finalGarbage = garbageRes;
            final OfflineTrafficSignConditionDetector.DetectionResult finalSign = signRes;
            mainHandler.post(() -> {
                if (!isAdded() || token != activeAnalysisToken || selectedMediaUri == null) {
                    return;
                }
                isAnalyzing = false;
                btnRetryAnalysis.setEnabled(true);
                btnVerifyGemini.setEnabled(true);
                layoutAiAnalyzing.setVisibility(View.GONE);
                latestGarbageResult = finalGarbage;
                latestTrafficSignResult = finalSign;
                displayCombinedOfflineResults();
            });
        });
    }

    private void startGeminiVerification(@NonNull Uri imageUri, boolean allowRestart) {
        if (isAnalyzing && !allowRestart) {
            return;
        }
        if (civicIssueAnalyzer == null) {
            return;
        }

        final int token = ++activeAnalysisToken;
        isAnalyzing = true;
        latestAiResult = null;
        layoutAiAnalyzing.setVisibility(View.VISIBLE);
        layoutAiReviewCard.setVisibility(View.GONE);
        btnRetryAnalysis.setEnabled(false);
        btnVerifyGemini.setEnabled(false);

        civicIssueAnalyzer.analyzeImageAsync(
                requireContext(),
                imageUri,
                backgroundExecutor,
                new CivicIssueAnalyzer.AnalysisCallback() {
                    @Override
                    public void onSuccess(@NonNull CivicIssueAnalyzer.AnalysisResult result) {
                        if (!isAdded() || token != activeAnalysisToken || selectedMediaUri == null) {
                            return;
                        }
                        isAnalyzing = false;
                        btnRetryAnalysis.setEnabled(true);
                        btnVerifyGemini.setEnabled(true);
                        layoutAiAnalyzing.setVisibility(View.GONE);
                        latestAiResult = result;
                        displayAiAnalysisResult(result);
                    }

                    @Override
                    public void onError(@NonNull String errorMessage) {
                        if (!isAdded() || token != activeAnalysisToken) {
                            return;
                        }
                        isAnalyzing = false;
                        btnRetryAnalysis.setEnabled(true);
                        btnVerifyGemini.setEnabled(true);
                        layoutAiAnalyzing.setVisibility(View.GONE);
                        displayAiAnalysisError(errorMessage);
                    }
                }
        );
    }

    private void displayCombinedOfflineResults() {
        layoutAiReviewCard.setVisibility(View.VISIBLE);
        tvAiSuggestion.setVisibility(View.GONE);
        tvAiDescription.setVisibility(View.GONE);

        boolean hasPothole = latestOfflineResult != null && latestOfflineResult.isPothole();
        boolean hasGarbage = latestGarbageResult != null && latestGarbageResult.isGarbageDetected();
        boolean hasDamagedSign = latestTrafficSignResult != null && latestTrafficSignResult.isDamagedSignDetected();
        boolean hasGoodSignOnly = latestTrafficSignResult != null && latestTrafficSignResult.isGoodSignOnly();

        if (hasPothole) {
            int pct = (int) Math.round(latestOfflineResult.getConfidence() * 100.0);
            tvAiIssueSummary.setText("Pothole detected");
            tvAiReviewTitle.setText(String.format(
                    Locale.US,
                    "%d%% confidence • Category: Potholes",
                    pct
            ));
            btnApplyAiSuggestion.setVisibility(View.VISIBLE);
            btnApplyAiSuggestion.setText("Apply");
        } else if (hasGarbage) {
            int pct = (int) Math.round(latestGarbageResult.getTopConfidence() * 100.0);
            tvAiIssueSummary.setText(String.format(
                    Locale.US,
                    "Garbage detected (%s)",
                    latestGarbageResult.getTopLabel()
            ));
            tvAiReviewTitle.setText(String.format(
                    Locale.US,
                    "%d%% confidence • Category: Garbage",
                    pct
            ));
            btnApplyAiSuggestion.setVisibility(View.VISIBLE);
            btnApplyAiSuggestion.setText("Apply");
        } else if (hasDamagedSign) {
            int pct = (int) Math.round(latestTrafficSignResult.getTopConfidence() * 100.0);
            tvAiIssueSummary.setText(String.format(
                    Locale.US,
                    "Damaged signboard (%s)",
                    latestTrafficSignResult.getTopCondition()
            ));
            tvAiReviewTitle.setText(String.format(
                    Locale.US,
                    "%d%% confidence • Category: Damaged Roads",
                    pct
            ));
            btnApplyAiSuggestion.setVisibility(View.VISIBLE);
            btnApplyAiSuggestion.setText("Apply");
        } else if (hasGoodSignOnly) {
            int pct = (int) Math.round(latestTrafficSignResult.getTopConfidence() * 100.0);
            tvAiIssueSummary.setText(String.format(
                    Locale.US,
                    "Traffic sign looks good (%d%%)",
                    pct
            ));
            tvAiReviewTitle.setText("Choose a category manually or detect with AI");
            btnApplyAiSuggestion.setVisibility(View.GONE);
        } else {
            tvAiIssueSummary.setText("No obvious road damage found");
            tvAiReviewTitle.setText("Choose a category below or tap Detect using AI");
            btnApplyAiSuggestion.setVisibility(View.GONE);
        }
        btnVerifyGemini.setVisibility(View.VISIBLE);
    }

    private void displayAiAnalysisResult(@NonNull CivicIssueAnalyzer.AnalysisResult result) {
        layoutAiReviewCard.setVisibility(View.VISIBLE);
        tvAiSuggestion.setVisibility(View.GONE);
        if (result.isIssueDetected()) {
            tvAiIssueSummary.setText(result.getIssueType());
            tvAiReviewTitle.setText(String.format(
                    Locale.US,
                    "AI result • %s • %s",
                    result.getSuggestedCategory(),
                    result.getRecommendedDepartment()
            ));
            tvAiDescription.setVisibility(result.getDescription().isEmpty() ? View.GONE : View.VISIBLE);
            tvAiDescription.setText(result.getDescription());
            btnApplyAiSuggestion.setVisibility(View.VISIBLE);
            btnApplyAiSuggestion.setText("Apply");
        } else {
            tvAiIssueSummary.setText("No civic issue detected");
            tvAiReviewTitle.setText("Select a category manually or retry");
            if (result.getDescription().isEmpty()) {
                tvAiDescription.setVisibility(View.GONE);
            } else {
                tvAiDescription.setVisibility(View.VISIBLE);
                tvAiDescription.setText(result.getDescription());
            }
            btnApplyAiSuggestion.setVisibility(View.GONE);
        }
        btnVerifyGemini.setVisibility(View.VISIBLE);
    }

    private void displayAiAnalysisError(@NonNull String errorMessage) {
        layoutAiReviewCard.setVisibility(View.VISIBLE);
        tvAiSuggestion.setVisibility(View.GONE);
        tvAiIssueSummary.setText("AI detection unavailable");
        tvAiReviewTitle.setText("Continue with manual reporting");
        tvAiDescription.setVisibility(View.VISIBLE);
        tvAiDescription.setText(errorMessage);
        btnApplyAiSuggestion.setVisibility(View.GONE);
        btnVerifyGemini.setVisibility(View.VISIBLE);
    }

    private void applyAiSuggestionToForm() {
        if (latestAiResult != null && latestAiResult.isIssueDetected()) {
            int chipId = mapSuggestedCategoryToChipId(latestAiResult.getSuggestedCategory());
            selectCategoryChip(chipId);
            if (!latestAiResult.getDescription().isEmpty()) {
                etDescription.setText(latestAiResult.getDescription());
                etDescription.setSelection(latestAiResult.getDescription().length());
                tilDescription.setError(null);
            }
            Toast.makeText(requireContext(), "Suggested category & description applied. Review before submitting.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (latestOfflineResult != null && latestOfflineResult.isPothole()) {
            selectCategoryChip(R.id.chipPotholes);
            Toast.makeText(requireContext(), "Potholes category selected from offline AI.", Toast.LENGTH_SHORT).show();
        } else if (latestGarbageResult != null && latestGarbageResult.isGarbageDetected()) {
            selectCategoryChip(R.id.chipGarbage);
            Toast.makeText(requireContext(), "Garbage category selected from offline AI.", Toast.LENGTH_SHORT).show();
        } else if (latestTrafficSignResult != null && latestTrafficSignResult.isDamagedSignDetected()) {
            selectCategoryChip(R.id.chipDamagedRoads);
            Toast.makeText(requireContext(), "Damaged Roads category selected for damaged traffic sign.", Toast.LENGTH_SHORT).show();
        }
    }

    private int mapSuggestedCategoryToChipId(@NonNull String category) {
        String lower = category.trim().toLowerCase(Locale.ROOT);
        if (lower.contains("pothole")) {
            return R.id.chipPotholes;
        }
        if (lower.contains("water") || lower.contains("flood")) {
            return R.id.chipWaterlogging;
        }
        if (lower.contains("streetlight") || lower.contains("light")) {
            return R.id.chipStreetlights;
        }
        if (lower.contains("drain")) {
            return R.id.chipDrainage;
        }
        if (lower.contains("garbage") || lower.contains("waste") || lower.contains("trash")) {
            return R.id.chipGarbage;
        }
        return R.id.chipDamagedRoads;
    }

    private void loadVideoThumbnailAsync(@NonNull Uri videoUri) {
        final Context appContext = requireContext().getApplicationContext();
        backgroundExecutor.execute(() -> {
            Bitmap frame = null;
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(appContext, videoUri);
                frame = retriever.getFrameAtTime(0);
            } catch (Exception ignored) {
            } finally {
                try {
                    retriever.release();
                } catch (Exception ignored) {
                }
            }
            final Bitmap finalFrame = frame;
            mainHandler.post(() -> {
                if (!isAdded() || selectedMediaUri == null) {
                    return;
                }
                if (finalFrame != null) {
                    ivMediaPreview.setImageBitmap(finalFrame);
                } else {
                    ivMediaPreview.setImageResource(R.drawable.ic_video_outline);
                }
            });
        });
    }

    private void clearSelectedMedia() {
        activeAnalysisToken++;
        isAnalyzing = false;
        latestAiResult = null;
        selectedMediaUri = null;
        selectedMediaType = "";
        ivMediaPreview.setImageDrawable(null);
        ivMediaPreview.setVisibility(View.GONE);
        tvVideoBadge.setVisibility(View.GONE);
        btnRemoveMedia.setVisibility(View.GONE);
        layoutAiAnalyzing.setVisibility(View.GONE);
        layoutAiReviewCard.setVisibility(View.GONE);
        layoutMediaEmpty.setVisibility(View.VISIBLE);
        if (layoutMediaActions != null) {
            layoutMediaActions.setVisibility(View.VISIBLE);
        }
        extraImageUris.clear();
        hasPromptedExtraImages = false;
        renderExtraImagesStrip();
    }

    private void showExtraImageSourceDialog() {
        if (extraImageUris.size() >= MAX_IMAGES - 1) {
            Toast.makeText(requireContext(), "Maximum 3 images reached", Toast.LENGTH_SHORT).show();
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Add Extra Image")
                .setMessage("Choose how to attach an additional image (maximum 3 total). AI detection will not run on additional images.")
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Take Photo", (d, w) -> startExtraPhotoCaptureFlow())
                .setPositiveButton("Gallery", (d, w) -> launchExtraGalleryPicker())
                .show();
    }

    private void startExtraPhotoCaptureFlow() {
        pendingExtraPhotoCapture = true;
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            pendingExtraPhotoCapture = false;
            launchExtraPhotoCapture();
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void launchExtraPhotoCapture() {
        try {
            File photoFile = File.createTempFile("issue_extra_", ".jpg", requireContext().getCacheDir());
            pendingCameraUri = FileProvider.getUriForFile(
                    requireContext(),
                    requireContext().getPackageName() + ".fileprovider",
                    photoFile
            );
            takeExtraPictureLauncher.launch(pendingCameraUri);
        } catch (IOException e) {
            Toast.makeText(requireContext(), "Could not start camera", Toast.LENGTH_SHORT).show();
        }
    }

    private void launchExtraGalleryPicker() {
        pickExtraImagesLauncher.launch(
                new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build()
        );
    }

    private void addExtraImages(@NonNull List<Uri> uris) {
        int remaining = (MAX_IMAGES - 1) - extraImageUris.size();
        if (remaining <= 0) {
            Toast.makeText(requireContext(), "Maximum 3 images total.", Toast.LENGTH_SHORT).show();
            return;
        }
        int added = 0;
        for (Uri uri : uris) {
            if (uri == null || extraImageUris.size() >= MAX_IMAGES - 1) {
                break;
            }
            if (!uri.equals(selectedMediaUri) && !extraImageUris.contains(uri)) {
                Uri localUri = copyUriToCacheIfNeeded(uri);
                extraImageUris.add(localUri);
                added++;
            }
        }
        if (uris.size() > remaining) {
            Toast.makeText(requireContext(), "Maximum 3 images total allowed.", Toast.LENGTH_SHORT).show();
        } else if (added > 0) {
            Toast.makeText(requireContext(), "Added without AI detection. Tap Submit when ready.", Toast.LENGTH_SHORT).show();
        }
        renderExtraImagesStrip();
    }

    private void renderExtraImagesStrip() {
        if (layoutExtraImages == null || layoutExtraThumbs == null) {
            return;
        }
        if (!"image".equals(selectedMediaType) || extraImageUris.isEmpty()) {
            layoutExtraImages.setVisibility(View.GONE);
            layoutExtraThumbs.removeAllViews();
            return;
        }

        layoutExtraImages.setVisibility(View.VISIBLE);
        tvExtraImagesLabel.setText(String.format(
                Locale.US,
                "Additional photos (%d/2) • AI detection disabled",
                extraImageUris.size()
        ));
        btnAddExtraImage.setVisibility(extraImageUris.size() < MAX_IMAGES - 1 ? View.VISIBLE : View.GONE);

        layoutExtraThumbs.removeAllViews();
        float density = requireContext().getResources().getDisplayMetrics().density;
        int sizePx = Math.round(64 * density);
        int gapPx = Math.round(8 * density);
        int cornerPx = Math.round(12 * density);
        int removeSizePx = Math.round(20 * density);

        for (int i = 0; i < extraImageUris.size(); i++) {
            final int index = i;
            final Uri uri = extraImageUris.get(i);

            MaterialCardView card = new MaterialCardView(requireContext());
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(sizePx, sizePx);
            cardLp.setMarginEnd(gapPx);
            card.setLayoutParams(cardLp);
            card.setRadius(cornerPx);
            card.setCardElevation(0f);
            card.setStrokeWidth(Math.round(density));
            card.setStrokeColor(0xFFE2E8F0);

            FrameLayout container = new FrameLayout(requireContext());
            container.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));

            ImageView thumb = new ImageView(requireContext());
            thumb.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setImageURI(uri);
            container.addView(thumb);

            TextView removeBtn = new TextView(requireContext());
            FrameLayout.LayoutParams removeLp = new FrameLayout.LayoutParams(removeSizePx, removeSizePx);
            removeLp.gravity = Gravity.TOP | Gravity.END;
            int margin = Math.round(4 * density);
            removeLp.setMargins(margin, margin, margin, margin);
            removeBtn.setLayoutParams(removeLp);
            removeBtn.setBackgroundResource(R.drawable.bg_dark_pill);
            removeBtn.setGravity(Gravity.CENTER);
            removeBtn.setText("×");
            removeBtn.setTextColor(0xFFFFFFFF);
            removeBtn.setTextSize(12f);
            removeBtn.setOnClickListener(v -> {
                if (index >= 0 && index < extraImageUris.size()) {
                    extraImageUris.remove(index);
                    renderExtraImagesStrip();
                }
            });
            container.addView(removeBtn);

            card.addView(container);
            layoutExtraThumbs.addView(card);
        }
    }

    private void requestLocationPermissionAndFetch() {
        boolean fineGranted = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean coarseGranted = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;

        if (fineGranted || coarseGranted) {
            fetchCurrentLocation();
        } else {
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
        }
    }

    @SuppressLint("MissingPermission")
    private void fetchCurrentLocation() {
        LocationManager lm = (LocationManager) requireContext().getSystemService(Context.LOCATION_SERVICE);
        if (lm != null && !LocationManagerCompat.isLocationEnabled(lm)) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Enable GPS Location")
                    .setMessage("Location services are turned off. Please turn on GPS to capture the issue coordinates.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Location Settings", (dialog, which) ->
                            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                    .show();
            return;
        }

        btnCaptureGps.setEnabled(false);
        btnCaptureGps.setText("Locating...");

        CancellationTokenSource cts = new CancellationTokenSource();
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.getToken())
                .addOnSuccessListener(location -> {
                    if (!isAdded()) {
                        return;
                    }
                    if (location != null) {
                        applyCapturedLocation(location);
                    } else {
                        fusedLocationClient.getLastLocation().addOnSuccessListener(lastLocation -> {
                            if (!isAdded()) {
                                return;
                            }
                            btnCaptureGps.setEnabled(true);
                            btnCaptureGps.setText("Refresh GPS");
                            if (lastLocation != null) {
                                applyCapturedLocation(lastLocation);
                            } else {
                                Toast.makeText(requireContext(), "Unable to get GPS fix. Try again outdoors.", Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                })
                .addOnFailureListener(e -> {
                    if (!isAdded()) {
                        return;
                    }
                    btnCaptureGps.setEnabled(true);
                    btnCaptureGps.setText("Capture GPS");
                    Toast.makeText(requireContext(), "Failed to get GPS location", Toast.LENGTH_SHORT).show();
                });
    }

    private void applyCapturedLocation(@NonNull Location location) {
        hasLocation = true;
        capturedLatitude = location.getLatitude();
        capturedLongitude = location.getLongitude();

        btnCaptureGps.setEnabled(true);
        btnCaptureGps.setText("Refresh GPS");
        tvGpsCoords.setText(String.format(Locale.US, "%.5f, %.5f", capturedLatitude, capturedLongitude));
        tvGpsAddress.setText("Resolving street address...");

        final Context appContext = requireContext().getApplicationContext();
        final double lat = capturedLatitude;
        final double lng = capturedLongitude;

        backgroundExecutor.execute(() -> {
            String resolvedAddress = "";
            if (Geocoder.isPresent()) {
                try {
                    Geocoder geocoder = new Geocoder(appContext, Locale.getDefault());
                    List<Address> results = geocoder.getFromLocation(lat, lng, 1);
                    if (results != null && !results.isEmpty()) {
                        Address addr = results.get(0);
                        String line = addr.getAddressLine(0);
                        if (line != null) {
                            resolvedAddress = line;
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            final String finalAddress = resolvedAddress;
            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                capturedAddress = finalAddress;
                tvGpsAddress.setText(finalAddress.isEmpty() ? "GPS coordinates captured" : finalAddress);
            });
        });
    }

    private void validateAndSubmitComplaint() {
        tilDescription.setError(null);

        FirebaseUser currentUser = firebaseAuth.getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(requireContext(), "Please sign in to submit a complaint", Toast.LENGTH_SHORT).show();
            return;
        }

        if (selectedMediaUri == null) {
            Toast.makeText(requireContext(), "Please capture or upload a photo or video", Toast.LENGTH_SHORT).show();
            return;
        }

        String category = getSelectedCategory();
        if (category.isEmpty()) {
            Toast.makeText(requireContext(), "Please select a complaint category", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!hasLocation) {
            Toast.makeText(requireContext(), "Please capture your current GPS location", Toast.LENGTH_SHORT).show();
            return;
        }

        String description = String.valueOf(etDescription.getText()).trim();
        if (description.isEmpty()) {
            tilDescription.setError("Please describe the issue");
            etDescription.requestFocus();
            return;
        }

        if ("image".equals(selectedMediaType)
                && !hasPromptedExtraImages
                && extraImageUris.size() < MAX_IMAGES - 1) {
            showAddMoreImagesPromptDialog(currentUser, category, description);
            return;
        }

        uploadMediaAndSaveComplaint(currentUser, category, description);
    }

    private void showAddMoreImagesPromptDialog(@NonNull FirebaseUser user,
                                               @NonNull String category,
                                               @NonNull String description) {
        int remaining = (MAX_IMAGES - 1) - extraImageUris.size();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Add More Images?")
                .setMessage("Do you want to add more images? (Maximum 3 images total; "
                        + remaining
                        + " more allowed. AI detection will not work for additional images.)")
                .setNegativeButton("Submit Now", (dialog, which) -> {
                    hasPromptedExtraImages = true;
                    uploadMediaAndSaveComplaint(user, category, description);
                })
                .setNeutralButton("Take Photo", (dialog, which) -> {
                    hasPromptedExtraImages = true;
                    startExtraPhotoCaptureFlow();
                })
                .setPositiveButton("Add from Gallery", (dialog, which) -> {
                    hasPromptedExtraImages = true;
                    launchExtraGalleryPicker();
                })
                .show();
    }

    @NonNull
    private String getSelectedCategory() {
        int checkedId = cgCategories.getCheckedChipId();
        if (checkedId == View.NO_ID) {
            return "";
        }
        Chip chip = cgCategories.findViewById(checkedId);
        return chip != null ? chip.getText().toString().trim() : "";
    }

    private void uploadMediaAndSaveComplaint(@NonNull FirebaseUser user,
                                             @NonNull String category,
                                             @NonNull String description) {
        setSubmitting(true, "Verifying account...");
        AuthSessionGuard.verifyActiveSession(requireContext(), false, new AuthSessionGuard.SessionCallback() {
            @Override
            public void onValid(@NonNull FirebaseUser verifiedUser) {
                if (!isAdded()) {
                    return;
                }
                startComplaintMediaUpload(verifiedUser, category, description);
            }

            @Override
            public void onInvalid(@Nullable String reason) {
                if (!isAdded()) {
                    return;
                }
                setSubmitting(false, null);
                if (firebaseAuth.getCurrentUser() == null) {
                    AuthSessionGuard.signOutAndRedirectToLogin(requireContext(), null);
                    return;
                }
                Toast.makeText(
                        requireContext(),
                        reason != null ? reason : "Unable to verify account. Please try again.",
                        Toast.LENGTH_LONG
                ).show();
            }
        });
    }

    private void startComplaintMediaUpload(@NonNull FirebaseUser user,
                                           @NonNull String category,
                                           @NonNull String description) {
        setSubmitting(true, "Uploading media...");

        final String uid = user.getUid();
        final DocumentReference issueRef = firestore.collection("issues").document();
        final String docId = issueRef.getId();
        final String complaintId = "NS-" + docId.substring(0, Math.min(8, docId.length())).toUpperCase(Locale.ROOT);

        List<Uri> allMediaUris = new ArrayList<>();
        allMediaUris.add(selectedMediaUri);
        if ("image".equals(selectedMediaType) && !extraImageUris.isEmpty()) {
            allMediaUris.addAll(extraImageUris);
        }

        uploadMediaAtIndex(
                allMediaUris,
                0,
                issueRef,
                complaintId,
                user,
                category,
                description,
                new ArrayList<>()
        );
    }

    private void uploadMediaAtIndex(@NonNull List<Uri> allMediaUris,
                                    int index,
                                    @NonNull DocumentReference issueRef,
                                    @NonNull String complaintId,
                                    @NonNull FirebaseUser user,
                                    @NonNull String category,
                                    @NonNull String description,
                                    @NonNull List<String> uploadedUrls) {
        if (index >= allMediaUris.size()) {
            setSubmitting(true, "Saving complaint...");
            String primaryUrl = uploadedUrls.isEmpty() ? "" : uploadedUrls.get(0);
            saveComplaintToFirestore(
                    issueRef,
                    complaintId,
                    user,
                    category,
                    description,
                    primaryUrl,
                    "",
                    uploadedUrls,
                    Collections.emptyList()
            );
            return;
        }

        if (allMediaUris.size() > 1) {
            setSubmitting(true, String.format(Locale.US, "Uploading %d/%d...", index + 1, allMediaUris.size()));
        }

        Uri mediaUri = allMediaUris.get(index);
        String uid = user.getUid();
        String extension = resolveFileExtension(mediaUri, selectedMediaType);
        String mimeType = requireContext().getContentResolver().getType(mediaUri);
        if (mimeType == null || mimeType.isEmpty()) {
            mimeType = "video".equals(selectedMediaType) ? "video/mp4" : "image/jpeg";
        }

        String fileName = index == 0
                ? complaintId + "." + extension
                : complaintId + "_" + (index + 1) + "." + extension;

        StorageReference storageRef = firebaseStorage.getReference()
                .child("complaints")
                .child(uid)
                .child(fileName);

        StorageMetadata metadata = new StorageMetadata.Builder()
                .setContentType(mimeType)
                .build();

        InputStream mediaStream;
        try {
            mediaStream = requireContext().getContentResolver().openInputStream(mediaUri);
        } catch (Exception e) {
            if ("image".equals(selectedMediaType)) {
                fallbackToBase64Complaint(allMediaUris, issueRef, complaintId, user, category, description, e);
                return;
            }
            setSubmitting(false, null);
            Toast.makeText(requireContext(), "Selected media file is no longer accessible", Toast.LENGTH_LONG).show();
            return;
        }

        if (mediaStream == null) {
            if ("image".equals(selectedMediaType)) {
                fallbackToBase64Complaint(allMediaUris, issueRef, complaintId, user, category, description, null);
                return;
            }
            setSubmitting(false, null);
            Toast.makeText(requireContext(), "Could not read selected media", Toast.LENGTH_LONG).show();
            return;
        }

        storageRef.putStream(mediaStream, metadata)
                .addOnSuccessListener(taskSnapshot -> {
                    try {
                        mediaStream.close();
                    } catch (IOException ignored) {
                    }
                    storageRef.getDownloadUrl()
                            .addOnSuccessListener(downloadUri -> {
                                if (!isAdded()) {
                                    return;
                                }
                                uploadedUrls.add(downloadUri.toString());
                                uploadMediaAtIndex(
                                        allMediaUris,
                                        index + 1,
                                        issueRef,
                                        complaintId,
                                        user,
                                        category,
                                        description,
                                        uploadedUrls
                                );
                            })
                            .addOnFailureListener(e -> {
                                if (!isAdded()) {
                                    return;
                                }
                                if ("image".equals(selectedMediaType)) {
                                    fallbackToBase64Complaint(allMediaUris, issueRef, complaintId, user, category, description, e);
                                    return;
                                }
                                setSubmitting(false, null);
                                String msg = e.getLocalizedMessage() != null
                                        ? e.getLocalizedMessage()
                                        : "Could not get media download URL.";
                                Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
                            });
                })
                .addOnFailureListener(e -> {
                    try {
                        mediaStream.close();
                    } catch (IOException ignored) {
                    }
                    if (!isAdded()) {
                        return;
                    }
                    if ("image".equals(selectedMediaType)) {
                        fallbackToBase64Complaint(allMediaUris, issueRef, complaintId, user, category, description, e);
                        return;
                    }
                    setSubmitting(false, null);
                    String msg = "Firebase Storage bucket is not enabled in Firebase Console. Please enable Storage or attach a photo.";
                    if (e.getLocalizedMessage() != null && !e.getLocalizedMessage().contains("Object does not exist")) {
                        msg = e.getLocalizedMessage();
                    }
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
                });
    }

    private void fallbackToBase64Complaint(@NonNull List<Uri> allMediaUris,
                                           @NonNull DocumentReference issueRef,
                                           @NonNull String complaintId,
                                           @NonNull FirebaseUser user,
                                           @NonNull String category,
                                           @NonNull String description,
                                           @Nullable Exception storageError) {
        setSubmitting(true, "Preparing photos...");
        backgroundExecutor.execute(() -> {
            List<String> fallbackBase64List = encodeImagesToBase64List(allMediaUris);
            mainHandler.post(() -> {
                if (!isAdded()) {
                    return;
                }
                if (!fallbackBase64List.isEmpty()) {
                    setSubmitting(true, "Saving complaint...");
                    saveComplaintToFirestore(
                            issueRef,
                            complaintId,
                            user,
                            category,
                            description,
                            "",
                            fallbackBase64List.get(0),
                            Collections.emptyList(),
                            fallbackBase64List
                    );
                } else {
                    setSubmitting(false, null);
                    String msg = storageError != null && storageError.getLocalizedMessage() != null
                            ? storageError.getLocalizedMessage()
                            : "Could not process selected photos. Please try re-selecting them.";
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void saveComplaintToFirestore(@NonNull DocumentReference issueRef,
                                          @NonNull String complaintId,
                                          @NonNull FirebaseUser user,
                                          @NonNull String category,
                                          @NonNull String description,
                                          @NonNull String mediaUrl,
                                          @NonNull String mediaBase64,
                                          @NonNull List<String> mediaUrls,
                                          @NonNull List<String> mediaBase64List) {
        Map<String, Object> complaint = new HashMap<>();
        complaint.put("complaintId", complaintId);
        complaint.put("userId", user.getUid());
        complaint.put("userEmail", user.getEmail() != null ? user.getEmail() : "");
        String uploaderName = resolveUploaderName(user);
        if (!uploaderName.isEmpty()) {
            complaint.put("userName", uploaderName);
        }
        complaint.put("category", category);
        complaint.put("description", description);
        complaint.put("mediaUrl", mediaUrl);
        complaint.put("mediaBase64", mediaBase64);
        if (mediaUrls.size() > 1) {
            complaint.put("mediaUrls", mediaUrls);
        }
        if (mediaBase64List.size() > 1) {
            complaint.put("mediaBase64List", mediaBase64List);
        }
        complaint.put("mediaType", selectedMediaType);
        complaint.put("latitude", capturedLatitude);
        complaint.put("longitude", capturedLongitude);
        complaint.put("address", capturedAddress);
        complaint.put("status", STATUS_PENDING);
        complaint.put("createdAt", FieldValue.serverTimestamp());
        if (latestAiResult != null) {
            Map<String, Object> aiMeta = new HashMap<>();
            aiMeta.put("issueDetected", latestAiResult.isIssueDetected());
            aiMeta.put("issueType", latestAiResult.getIssueType());
            aiMeta.put("suggestedCategory", latestAiResult.getSuggestedCategory());
            aiMeta.put("recommendedDepartment", latestAiResult.getRecommendedDepartment());
            aiMeta.put("model", CivicIssueAnalyzer.MODEL_NAME);
            complaint.put("aiAnalysis", aiMeta);
        } else if (latestOfflineResult != null) {
            Map<String, Object> aiMeta = new HashMap<>();
            aiMeta.put("issueDetected", latestOfflineResult.isPothole());
            aiMeta.put("issueType", latestOfflineResult.isPothole() ? "Pothole" : "Normal Road");
            aiMeta.put("suggestedCategory", latestOfflineResult.isPothole() ? "Potholes" : "Normal");
            aiMeta.put("confidence", latestOfflineResult.getConfidence());
            aiMeta.put("inferenceTimeMs", latestOfflineResult.getInferenceTimeMs());
            aiMeta.put("model", OfflineRoadClassifier.MODEL_NAME);
            complaint.put("aiAnalysis", aiMeta);
        }

        issueRef.set(complaint)
                .addOnSuccessListener(unused -> {
                    if (!isAdded()) {
                        return;
                    }
                    setSubmitting(false, null);
                    resetForm();
                    showSubmissionSuccessDialog(complaintId);
                })
                .addOnFailureListener(e -> {
                    if (!isAdded()) {
                        return;
                    }
                    android.util.Log.e(
                            "ReportIssueFragment",
                            "Firestore issue save failed (complaintId=" + complaintId
                                    + ", keys=" + complaint.keySet()
                                    + ", mediaUrlsCount=" + mediaUrls.size()
                                    + ", mediaBase64ListCount=" + mediaBase64List.size() + ")",
                            e
                    );
                    setSubmitting(false, null);
                    String msg = e.getLocalizedMessage() != null
                            ? e.getLocalizedMessage()
                            : "Failed to save complaint. Please try again.";
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
                });
    }

    @NonNull
    private String resolveUploaderName(@NonNull FirebaseUser user) {
        String saved = requireContext()
                .getSharedPreferences("nagar_setu_profile_" + user.getUid(), Context.MODE_PRIVATE)
                .getString("full_name", "");
        if (saved != null && !saved.trim().isEmpty()) {
            String trimmed = saved.trim();
            return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
        }
        String display = user.getDisplayName();
        if (display != null && !display.trim().isEmpty()) {
            String trimmed = display.trim();
            return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
        }
        return "";
    }

    private void showSubmissionSuccessDialog(@NonNull String complaintId) {
        if (!isAdded()) {
            return;
        }
        SubmissionSuccessDialog.show(requireContext(), complaintId, () -> {
            Fragment parent = getParentFragment();
            if (parent instanceof CitizenHomeFragment) {
                ((CitizenHomeFragment) parent).openDestination(Destination.MY_ISSUES);
            }
        });
    }

    private void resetForm() {
        clearSelectedMedia();
        etDescription.setText("");
        tilDescription.setError(null);
        cgCategories.check(R.id.chipPotholes);
        hasLocation = false;
        capturedLatitude = 0.0;
        capturedLongitude = 0.0;
        capturedAddress = "";
        tvGpsCoords.setText("Location not captured");
        tvGpsAddress.setText("Tap Capture GPS to tag exact coordinates");
        btnCaptureGps.setText("Capture GPS");
    }

    private void setSubmitting(boolean submitting, @Nullable String label) {
        progressSubmit.setVisibility(submitting ? View.VISIBLE : View.GONE);
        btnSubmitComplaint.setEnabled(!submitting);
        btnSubmitComplaint.setText(submitting && label != null ? label : "Submit Complaint");
    }

    @NonNull
    private Uri copyUriToCacheIfNeeded(@NonNull Uri uri) {
        if ("file".equalsIgnoreCase(uri.getScheme())) {
            return uri;
        }
        try (InputStream is = requireContext().getContentResolver().openInputStream(uri)) {
            if (is == null) {
                return uri;
            }
            File cached = File.createTempFile("extra_issue_", ".jpg", requireContext().getCacheDir());
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(cached)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = is.read(buf)) != -1) {
                    out.write(buf, 0, n);
                }
            }
            return Uri.fromFile(cached);
        } catch (Exception e) {
            return uri;
        }
    }

    @NonNull
    private List<String> encodeImagesToBase64List(@NonNull List<Uri> uris) {
        List<String> encoded = new ArrayList<>();
        boolean multi = uris.size() > 1;
        int[] dims = multi ? new int[]{460, 340, 240} : new int[]{800, 600, 480};
        int[] qualities = multi ? new int[]{52, 38, 28} : new int[]{75, 58, 42};
        int maxLen = multi ? 130000 : 220000;

        for (int i = 0; i < uris.size() && i < MAX_IMAGES; i++) {
            Uri uri = uris.get(i);
            String chosen = null;
            for (int step = 0; step < dims.length; step++) {
                String b64 = encodeImageToBase64(uri, dims[step], qualities[step]);
                if (b64 != null && !b64.isEmpty() && b64.length() <= maxLen) {
                    chosen = b64;
                    break;
                }
            }
            if (chosen != null) {
                encoded.add(chosen);
            }
        }
        return encoded;
    }

    @Nullable
    private String encodeImageToBase64(@NonNull Uri uri, int maxDim, int quality) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream boundsStream = requireContext().getContentResolver().openInputStream(uri)) {
                if (boundsStream == null) {
                    return null;
                }
                BitmapFactory.decodeStream(boundsStream, null, bounds);
            }
            int sample = 1;
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
                    sample *= 2;
                }
            }
            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = sample;
            Bitmap decoded;
            try (InputStream decodeStream = requireContext().getContentResolver().openInputStream(uri)) {
                if (decodeStream == null) {
                    return null;
                }
                decoded = BitmapFactory.decodeStream(decodeStream, null, decodeOpts);
            }
            if (decoded == null) {
                return null;
            }
            int width = decoded.getWidth();
            int height = decoded.getHeight();
            Bitmap scaled = decoded;
            if (width > maxDim || height > maxDim) {
                float ratio = Math.min((float) maxDim / width, (float) maxDim / height);
                scaled = Bitmap.createScaledBitmap(
                        decoded,
                        Math.max(1, Math.round(width * ratio)),
                        Math.max(1, Math.round(height * ratio)),
                        true
                );
                decoded.recycle();
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos);
            scaled.recycle();
            return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) {
            return null;
        }
    }

    @NonNull
    private String resolveFileExtension(@NonNull Uri uri, @NonNull String mediaType) {
        ContentResolver resolver = requireContext().getContentResolver();
        String mimeType = resolver.getType(uri);
        if (mimeType != null) {
            String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType);
            if (ext != null && !ext.isEmpty()) {
                return ext;
            }
        }
        return "video".equals(mediaType) ? "mp4" : "jpg";
    }

    private void showPermissionSettingsDialog(@NonNull String title, @NonNull String message) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("App Settings", (dialog, which) -> {
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    intent.setData(Uri.fromParts("package", requireContext().getPackageName(), null));
                    startActivity(intent);
                })
                .show();
    }

    @Override
    public void onDestroy() {
        activeAnalysisToken++;
        backgroundExecutor.shutdownNow();
        if (offlineRoadClassifier != null) {
            offlineRoadClassifier.close();
        }
        if (offlineGarbageDetector != null) {
            offlineGarbageDetector.close();
        }
        if (offlineTrafficSignDetector != null) {
            offlineTrafficSignDetector.close();
        }
        super.onDestroy();
    }
}
