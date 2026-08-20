# Installation & Configuration Guide

Follow these steps to configure the development environment and build the **Apex Invest** application.

## 1. Configure Firebase

The application uses Firebase for Authentication and Cloud Sync.

**Important Security Warning:**
- You **must** replace `app/google-services.json` with your own configuration file downloaded from the [Firebase Console](https://console.firebase.google.com/).
- It is **highly recommended** to add `app/google-services.json` to your `.gitignore` file to prevent leaking credentials.
- Ensure **Google Sign-In** is enabled in your Firebase project settings if you wish to use that feature.

## 2. Distributed Backend Configuration

Apex Invest relies on a set of micro-backends hosted on **Hugging Face Spaces** and **Render**.

1. **Verify Backend Status:** Ensure the relevant Hugging Face Spaces are active. If a Space is "Paused" or "Building," the corresponding feature (e.g., AI Insights or Predictions) will be unavailable.
2. **Updating API Endpoints:**
   - All backend URLs are centralized in the `AppContainer.kt` file located in `com.apexinvest.app.data`.
   - If you deploy your own versions of the sentiment models or prediction engines, update the URLs in `AppContainer.kt`:
     ```kotlin
     // Example from AppContainer.kt
     private val pythonRetrofit by lazy {
         Retrofit.Builder()
             .baseUrl("https://your-custom-space.hf.space/")
             // ...
     }
     ```

## 3. Security & Local Storage

The app uses **Google Tink (AEAD)** for encrypted local storage of session tokens and user data. This is initialized automatically in `SessionManager.kt`. No manual configuration is required for the encryption keys as they use the Android Keystore system.

## 4. Build and Run

### Prerequisites
- **Android Studio:** Hedgehog or newer recommended.
- **Java JDK:** 11 or 17.
- **Android SDK:** API Level 26+.

### Build Steps
1. Open the project in **Android Studio**.
2. Perform a **Gradle Sync** to download dependencies.
3. Build the application using the IDE or the command line:

```bash
# Assemble the debug APK
./gradlew assembleDebug
```

4. Install on a connected device or emulator:
```bash
./gradlew installDebug
```

### Known Setup Issues
- **Yahoo Finance Crumb:** The app automatically attempts to fetch a session crumb from Yahoo Finance. If price updates fail, ensure your network allows connections to `query1.finance.yahoo.com`.
- **Render Cold Start:** The Auth backend (hosted on Render) may experience "cold starts." If login is slow initially, wait 30-60 seconds for the server to wake up.
