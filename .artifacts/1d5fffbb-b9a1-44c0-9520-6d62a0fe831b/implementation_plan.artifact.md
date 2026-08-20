# Implementation Plan - Navigation Flow & Widget Integrity Fix

This plan addresses the navigation issues in the Predictions screen, fixes the deep link handling from widgets when the app is closed, and ensures the AI Analysis widget always displays the correct content.

## User Review Required

> [!IMPORTANT]
> **Deep Link Recovery**: I am updating the `Splash` screen logic to handle *all* pending deep links. This ensures that if you tap a widget while the app is closed, it will correctly take you to the DNA or Predictions screen after the splash animation finishes.
>
> **Widget Content Lock**: I will re-verify and strictly enforce the `provideGlance` content for the AI Analysis widget to prevent it from accidentally showing portfolio totals/pie charts.

## Proposed Changes

### Navigation & Deep Linking (Reliability)

#### [MODIFY] [AppNavigation.kt](file:///home/sujal/AndroidStudioProjects/ApexInvest/app/src/main/java/com/apexinvest/app/ui/navigation/AppNavigation.kt)
- **Splash Deep Link Fix**: Update the `onTasksFinished` callback in the Splash composable to handle any `pendingDeepLink` (including "predictions"), not just "watchlist".
- **Stock Detail Navigation**: Ensure `onNavigate` in `StockDetailScreen` is correctly routing to the `Predictions` screen when requested.

#### [MODIFY] [MainActivity.kt](file:///home/sujal/AndroidStudioProjects/ApexInvest/app/src/main/java/com/apexinvest/app/MainActivity.kt)
- **Intent Capture**: Ensure `apexinvest://predictions` is captured correctly in `handleIntent` and stored in `pendingDeepLink`.

### Widget Accuracy & Sync

#### [MODIFY] [AiAnalysisWidget.kt](file:///home/sujal/AndroidStudioProjects/ApexInvest/app/src/main/java/com/apexinvest/app/ui/widgets/AiAnalysisWidget.kt)
- **Content Enforcement**: Re-write the `provideGlance` block to ensure it strictly uses `AiWidgetContent`. I will also add a unique identifier or check to ensure it doesn't collide with other widget updates.
- **Click Action**: Ensure the click intent points to `apexinvest://predictions` which we now handle globally.

### UI State (Transitions)

#### [MODIFY] [PredictionScreen.kt](file:///home/sujal/AndroidStudioProjects/ApexInvest/app/src/main/java/com/apexinvest/app/ui/screens/PredictionScreen.kt)
- **Symbol Latching**: Improve the `initialSymbol` logic to ensure that if a symbol is passed, it *always* activates the deep analysis result view, even if the analysis is still in a "Loading" or "Idle" state.

## Verification Plan

### Automated Tests
- Build verification: `./gradlew :app:assembleDebug`.

### Manual Verification
1. **Cold Start Sync**: Close the app. Tap the **AI DNA Widget**. Verify the app opens, goes through Splash, and lands on the **Predictions (Portfolio DNA)** screen.
2. **Deep Analysis Shortcut**: Open Apple details -> Click "View AI Deep Analysis". Verify it jumps to Predictions and shows Apple's data.
3. **Back Navigation**: From the Apple Deep Analysis view, press back. Verify it shows the Portfolio DNA tab. Press back again. Verify it returns to the Apple Stock Detail screen.
4. **Widget Content**: Exit the app. Verify the AI DNA widget still shows the DNA gauge and mood, NOT the total value and pie chart.
