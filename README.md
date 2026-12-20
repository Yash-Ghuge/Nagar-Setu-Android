# NagarSetu — AI-Assisted Civic Issue Reporting & Municipal Resolution Platform

> **Built for [VIBEATHON](https://youtu.be/HMi42NW1Iqw) by Team Human.exe**

**NagarSetu** ("City Bridge") is a full-stack civic infrastructure platform connecting citizens and municipal authorities in real time. Citizens capture and report urban problems directly from the [NagarSetu Android App](https://github.com/Yash-Ghuge/Nagar-Setu-Android) using on-device AI detection and GPS tagging, while city administrators and department officers triage, assign, and resolve those issues from the [NagarSetu Web Authority Portal](https://hacknagarsetu.vercel.app/login).

### Quick Links

| Resource | Link |
| :--- | :--- |
| **Live Web Authority Portal** | [https://hacknagarsetu.vercel.app/login](https://hacknagarsetu.vercel.app/login) |
| **Download Android APK (`v1.1.0`, ~28.3 MB)** | [Download `nagar-setu.apk`](https://github.com/Yash-Ghuge/Nagar-Setu-Android/releases/download/v1.1.0/nagar-setu.apk) ([Release Notes](https://github.com/Yash-Ghuge/Nagar-Setu-Android/releases/tag/v1.1.0)) |
| **Demo Video (VIBEATHON)** | [Watch on YouTube](https://youtu.be/HMi42NW1Iqw) |
| **Android Citizen App Repository** | [Yash-Ghuge/Nagar-Setu-Android](https://github.com/Yash-Ghuge/Nagar-Setu-Android) |
| **Web Authority Portal Repository** | [Yash-Ghuge/nagarsetu](https://github.com/Yash-Ghuge/nagarsetu) |

---

## Project Overview

Urban civic issues—such as potholes, broken streetlights, waterlogging, roadside dumping, and damaged traffic signboards—often go unreported or unverified due to slow reporting forms, poor cellular connectivity on roads, and disconnected municipal tracking. **NagarSetu** bridges this gap with a two-part synchronized ecosystem backed by **Firebase Authentication**, **Cloud Firestore**, **Firebase Storage**, and **Firebase AI Logic**:

1. **On the Citizen Side ([Android App](https://github.com/Yash-Ghuge/Nagar-Setu-Android)):** Residents snap photos or videos of civic hazards, get instant offline AI category suggestions right on their phone, attach exact GPS coordinates and street addresses, and follow transparent resolution progress.
2. **On the Authority Side ([Web Portal](https://hacknagarsetu.vercel.app/login)):** Super Admins and Department Officers inspect incoming reports with photo evidence and location metadata, transition statuses (`Pending` → `In Progress` → `Resolved` / `Rejected` with mandatory rejection reason), and broadcast official photo-backed **City Updates** straight back to citizens' Home screens.

---

## Target Users

NagarSetu is designed around two primary user groups working across one shared civic loop:

- **Citizens & Daily Commuters:** Everyday residents who encounter road hazards, sanitation gaps, waterlogging, or damaged public utilities and want a fast, reliable way to report problems—even in low-connectivity zones—and track whether authorities have acted.
- **Municipal Administrators & Department Officers:** City **Super Admins** and specialized **Department Officers** (*Road*, *Water*, *Electricity*, and *Sanitation* departments) who need a structured web command center with role-based access control (RBAC) to inspect photo/GPS evidence, update repair progress, reassign departments, and publish public ward announcements.

---

## Signature Feature: Hybrid Edge-First AI Civic Triage

NagarSetu's signature capability is **Hybrid Edge-First AI Civic Triage**, combining zero-network on-device machine learning with optional cloud generative AI verification and real-time municipal routing:

1. **Zero-Connectivity Offline AI (TensorFlow Lite):** The moment a citizen selects or captures a road image in the Android app, three bundled `.tflite` models execute locally on-device—requiring **zero internet** and **zero external backend servers**:
   - **Road Pothole Classification:** `road_classifier.tflite` (`OfflineRoadClassifier`)
   - **Roadside Garbage Detection:** `mira_exp019_int8_640.tflite` (`OfflineGarbageDetector`)
   - **Traffic Signboard Condition Detection:** `traffic_sign_condition.tflite` (`OfflineTrafficSignConditionDetector`)
2. **Optional Cloud Verification (Firebase AI Logic):** When online, citizens can optionally tap AI verification (`CivicIssueAnalyzer`, `gemini-3.5-flash-lite`) secured via **Firebase App Check (`reCAPTCHA`)** for structured issue classification and department recommendation.
3. **Human-in-the-Loop Confirmation & Live Sync:** Citizens review AI suggestions (or pick manually from civic categories), optionally attach up to 3 photos, and submit directly to Cloud Firestore (`issues`), instantly surfacing on the [Authority Portal](https://hacknagarsetu.vercel.app/login) and community Explore feed.

---

## Platform Features

### 1. Citizen Android App ([`Nagar-Setu-Android`](https://github.com/Yash-Ghuge/Nagar-Setu-Android))

- **Authentication & Demo Access:** Email/password login and registration with unique username reservation, password visibility toggle even on validation errors, password reset emails, one-tap **Demo Login**, and live session validation (`AuthSessionGuard`).
- **Multi-Media & GPS Reporting:** Capture or pick up to 3 photos or video, auto-tag Fused Location GPS coordinates + reverse-geocoded address, and celebrate confirmed submissions with a blurred confetti modal from **Nagar Sathi**.
- **Explore & My Issues Tracking:** Compact community reports feed (`ExploreFragment`), personal report management (`MyIssuesFragment`) with owner delete support, full-screen detail view (`IssueDetailActivity`), and live status stepper (`Submitted` → `In Progress` → `Resolved`).
- **City Updates & Contact Authority:** Live municipal bulletins with full-resolution authority photos (`CityUpdatesActivity` & `CityUpdateDetailActivity`) and direct department directory (`ContactAuthorityActivity`).
- **Profile & Data Controls:** Cross-device profile photo and info sync, live complaint metrics & completion rate, copyable email/User ID, and permanent self-service account + complaint deletion.

### 2. Web Authority Portal ([`nagarsetu`](https://github.com/Yash-Ghuge/nagarsetu) · [Live Portal](https://hacknagarsetu.vercel.app/login))

- **Role-Based Access Control (RBAC):** Supports **Super Admin** overview and dedicated **Department Officer** views (`ProtectedRoute` & `RequirePermission`).
- **Issue Review & Lifecycle Management:** Inspect full complaint details, citizen photo evidence, and location metadata; reassign departments; and update report statuses (`Pending`, `In Progress`, `Resolved`, `Rejected` with required rejection reasoning).
- **Department Routing:** Structured handling across **Road**, **Water**, **Electricity**, and **Sanitation** departments.
- **City Updates Publishing:** Authorities can publish and manage official municipal notices with optional photos directly to the Android citizen home feed.

| Department | Example Civic Issues |
| :--- | :--- |
| **Road** | Potholes, damaged carriageways, footpaths, road signage |
| **Water** | Waterlogging, burst pipelines, drainage blockages, leaks |
| **Electricity** | Streetlights, exposed wiring, transformer faults, outages |
| **Sanitation** | Overflowing bins, illegal dumping, waste collection |

---

## Tech Stack

| Layer | Technologies Used |
| :--- | :--- |
| **Citizen Mobile App** | Android (Java 11), Material Design 3, ViewPager2, ConstraintLayout, AGP `9.4.1`, `minSdk 24`, `targetSdk 37` |
| **On-Device Edge AI** | TensorFlow Lite `2.16.1` (`road_classifier.tflite`, `mira_exp019_int8_640.tflite`, `traffic_sign_condition.tflite`) |
| **Cloud Generative AI** | Firebase AI Logic (`gemini-3.5-flash-lite`) + Firebase App Check (`reCAPTCHA`) |
| **Authority Web Portal** | React 19, TypeScript, Vite 6, Tailwind CSS 4, React Router 7, Lucide Icons (deployed on Vercel) |
| **Backend & Security** | Firebase Authentication, Cloud Firestore (`firestore.rules`), Firebase Storage, Google Play Services Location |

---

## Vibe Log

A concise log of key engineering pivots and build milestones while shipping NagarSetu:

1. **Architecture Pivot to True Edge AI:** Started with server-hosted YOLO/ONNX pipelines, then migrated civic damage detection directly into the Android APK using three lightweight TensorFlow Lite models so road triage works offline anywhere.
2. **Cloud AI Latency & APK Distribution Fix:** Tuned Firebase AI Logic (`gemini-3.5-flash-lite` + compact 512px input + 15s timeout) and switched release App Check to `reCAPTCHA` so signed APKs shared directly work on any phone without debug token registration.
3. **Material Design 3 UI & Live Civic Loop:** Iteratively redesigned Home, Report Issue, Explore, My Issues, Profile, and full-screen detail views, and connected photo-backed **City Updates** end-to-end between the React Authority Portal and Android app.
4. **Web Authority Portal & RBAC:** Built the TypeScript/React municipal dashboard on [Vercel](https://hacknagarsetu.vercel.app/login) with role-scoped permissions, mandatory rejection reasoning, and department filtering synced via Firestore rules.
5. **Security & Lifecycle Polish:** Added server-backed deleted-account enforcement (`AuthSessionGuard`), full user complaint cleanup on account deletion, multi-photo Base64/Storage fallback, and a blurred confetti confirmation dialog.
6. **40% APK Size Reduction & Demo Readiness:** Enabled R8 shrinking, resource shrinking, and ARM-only ABI filtering (`arm64-v8a`, `armeabi-v7a`) to shrink `nagar-setu.apk` from **49.37 MB to 28.34 MiB (`v1.1.0`)**, plus added one-tap Demo Login on both platforms.

---

## Try NagarSetu

- **Web Authority Portal:** Open [https://hacknagarsetu.vercel.app/login](https://hacknagarsetu.vercel.app/login) and use **1-Click Demo Login** to sign in as *Super Admin*, *Road Dept.*, *Water Dept.*, *Electricity Dept.*, or *Sanitation Dept.*
- **Android Citizen App:** Download [nagar-setu.apk (`v1.1.0`)](https://github.com/Yash-Ghuge/Nagar-Setu-Android/releases/download/v1.1.0/nagar-setu.apk), install on Android 7.0+, and tap **Demo Login** (`abc@gmail.com` / `123456`) or register a new citizen account.

---

<p align="center">
  Built with purpose by <strong>Team Human.exe</strong> for <strong>VIBEATHON</strong> · <a href="https://youtu.be/HMi42NW1Iqw">Watch Demo Video</a> · <a href="https://hacknagarsetu.vercel.app/login">Authority Portal</a> · <a href="https://github.com/Yash-Ghuge/Nagar-Setu-Android/releases/tag/v1.1.0">Android Release v1.1.0</a>
</p>
