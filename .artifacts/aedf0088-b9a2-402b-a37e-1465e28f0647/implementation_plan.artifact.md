# Implementation Plan - Fix Bar Chart Colors and Axis Labels

This plan fixes the issue where bar charts were showing all bars in a single color (purple) and improves the legibility of X-axis labels by preventing truncation and adding rotation.

## User Review Required

> [!NOTE]
> I will be using a custom `ColumnProvider` to ensure that even with a single data series, each bar gets its own color from the palette.

## Proposed Changes

### 1. Multi-color Bars for Single Series

#### [MODIFY] [ChatAssistantScreen.kt](file:///home/sujal/AndroidStudioProjects/ApexInvest/app/src/main/java/com/apexinvest/app/ui/screens/ChatAssistantScreen.kt)
- **Custom ColumnProvider**: Implement a custom `ColumnCartesianLayer.ColumnProvider` that maps the `entry.x` index to the `ChartColors` palette. This ensures that in a single-series bar chart (which we use for stock breakdowns), every bar has a unique color.
- **X-Axis Rotation**: Add `labelRotationDegrees = 45f` to `HorizontalAxis.rememberBottom`. This prevents labels like stock symbols from overlapping or being hidden when space is limited.
- **Axis Styling**: Maintain the `onSurface` color for labels to ensure visibility in all themes.

## Verification Plan

### Automated Tests
- Run `./gradlew :app:assembleDebug` to verify compilation.

### Manual Verification
- Deploy the app and ask the AI assistant: "Show my portfolio breakdown as a bar chart".
- **Color Check**: Verify each bar (Stock A, Stock B, etc.) has a distinct color matching its legend entry.
- **Label Check**: Verify X-axis labels are rotated 45 degrees and are fully legible without "..." truncation.
