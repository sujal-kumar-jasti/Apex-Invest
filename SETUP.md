# Project Setup Guide

Follow these steps to set up the development environment and build the Apex Invest application.

## 1. Prerequisites

- **Android Studio**: Ladybug (2024.2.1) or newer is recommended.
- **Java JDK**: Version 21 (configured in `build.gradle.kts`).
- **Android SDK**: Target SDK 37, Minimum SDK 29.

## 2. API Key Configuration

The application requires specific API keys to be configured in your `local.properties` file. These keys are injected into the app at build time and are not tracked by Git for security.

Open the `local.properties` file in your project root and add the following lines:

```properties
# Path to your Android SDK
sdk.dir=/path/to/your/sdk

# API Key for Apex AI (Gemini)
CHAT_API_KEY=YOUR_CHAT_API_KEY_HERE

# Google Web Client ID for Google Sign-In
GOOGLE_WEB_CLIENT_ID=YOUR_GOOGLE_CLIENT_ID_HERE
```

Replace `YOUR_CHAT_API_KEY_HERE` and `YOUR_GOOGLE_CLIENT_ID_HERE` with your actual credentials.

## 3. Distributed Backend Architecture

Apex Invest relies on a complex network of backend services. All endpoints are centralized in `com.apexinvest.app.data.AppContainer`.

### Core Services
- **User & Auth (Render)**: `https://apexinvest-api-5ql5.onrender.com/`
  - Manages JWT authentication, Google Sign-In, and cloud synchronization for trades and watchlists.
- **Market Data Engine (Hugging Face)**: `https://sujal7899-prognos-data-engine.hf.space/`
  - Provides trending stocks, global indices, commodities data, and news feeds.

### AI & Analytics Cluster
- **Prediction Engine (Hugging Face)**: `https://swapna7899-prognosai-fastapi-backend-1.hf.space/`
  - Handles asynchronous Monte Carlo simulations and portfolio health analysis.
- **Ideas Generator (Hugging Face)**: `https://sujal8310-apex-invest-ideas-generator.hf.space/`
  - Generates thematic and personalized investment suggestions.
- **Deep Stock Details (Hugging Face)**: 
  - Global: `https://sujal7899-stocks-api.hf.space/`
  - Indian: `https://sujal7337-stock-details.hf.space/`
  - Provides full technical/fundamental data and AI qualitative analysis.

### External Data Providers
- **Yahoo Finance**: Primary source for historical charts and company financials.
- **TradingView**: Powers real-time price streaming via WebSockets and ticker search.
- **Support APIs**: Includes email verification (Eva) and live currency rates (ExchangeRate-API).

## 4. Build and Run

1. **Open Project**: Open the project in Android Studio.
2. **Sync Gradle**: Click "Sync Project with Gradle Files" in the top-right toolbar.
3. **Run App**: Select a connected device or emulator and click the "Run" button.

### Command Line Build
To build the APK from the terminal, use:
```bash
./gradlew assembleDebug
```

The generated APK will be located in `app/build/outputs/apk/debug/`.

## 5. Security and Storage

- **Data Encryption**: The app uses Google Tink (AEAD) to encrypt sensitive user data (tokens, emails) stored in SharedPreferences.
- **Local Caching**: Stock data and portfolio details are cached in a local Room database to support offline viewing.
- **Keystore**: Master encryption keys are managed by the Android Keystore system.
