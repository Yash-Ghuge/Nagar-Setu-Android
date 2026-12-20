# NagarSetu — Smart Urban Infrastructure Platform (Android)

NagarSetu Android App – Official APK Downloads (see [Releases](https://github.com/Yash-Ghuge/Nagar-Setu-Android/releases)).

A native Android (Java) citizen civic-reporting application connected to Firebase, enabling citizens to report urban infrastructure issues with on-device TensorFlow Lite detection, optional Firebase AI Logic verification, GPS tagging, and real-time complaint tracking.

---

## Key Features

- **Citizen Authentication & Session Protection:** Firebase Email/Password sign-in and registration with unique username reservation (`usernames`), forgot/reset password flow, and active session verification (`AuthSessionGuard`).
- **On-Device Offline AI Detection (TensorFlow Lite):**
  - Pothole vs. normal road classification (`OfflineRoadClassifier` / `road_classifier.tflite`)
  - Roadside garbage detection (`OfflineGarbageDetector` / `mira_exp019_int8_640.tflite`)
  - Traffic signboard condition detection (`OfflineTrafficSignConditionDetector` / `traffic_sign_condition.tflite`)
- **Optional Online AI Verification:** Firebase AI Logic (Gemini Developer API via `CivicIssueAnalyzer`, `gemini-3.5-flash-lite`) with App Check (`reCAPTCHA` for release builds, `Debug` provider for debug builds).
- **Multi-Media Complaint Reporting & GPS Tagging:** Photo (up to 3 images) or video capture/gallery selection, Fused Location GPS coordinates & reverse-geocoded street address, manual category override, Firebase Storage + Firestore (`issues`) persistence, and celebratory submission popup (`SubmissionSuccessDialog` + `ConfettiView`).
- **Live Explore & My Issues Tracking:** Community feed (`ExploreFragment`), personal issue history & deletion (`MyIssuesFragment`), full-screen issue detail view (`IssueDetailActivity`), and real-time status progression (`Pending` → `In Progress` → `Resolved` / `Rejected`).
- **City Updates & Authority Directory:** Live municipal notices with photo support (`CityUpdatesActivity` & `CityUpdateDetailActivity`) and department contacts (`ContactAuthorityActivity`).
- **Citizen Profile & Self-Service Account Management:** Cross-device profile photo & details sync, complaint statistics, email/user ID display, password reset, and confirmed account + complaint deletion (`ProfileFragment`).

---

## Tech Stack

- **Language & UI:** Java 11, Material Design 3 (`com.google.android.material:material`), ViewPager2, ConstraintLayout
- **Build System:** Android Gradle Plugin `9.4.1`, `minSdk 24`, `targetSdk 37`, `compileSdk 37`
- **Backend & Cloud:** Firebase BoM `35.2.0` (Authentication, Cloud Firestore, Firebase Storage, Firebase AI Logic, Firebase App Check, Analytics) + `firestore.rules`
- **Edge AI & Location:** TensorFlow Lite `2.16.1`, Google Play Services Location `21.3.0`

---

## Local Setup

1. Clone the repository and open `NagarSetu` in Android Studio.
2. Add your local `local.properties` (`sdk.dir=...`).
3. Ensure `app/google-services.json` matches your Firebase project (`nagar-setu-abeae` by default).
4. For release builds, configure a local `keystore.properties` (excluded from Git via `.gitignore`).
5. Build debug or release APKs:
   ```powershell
   .\gradlew.bat assembleDebug
   .\gradlew.bat assembleRelease
   ```
