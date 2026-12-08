# Contributing to Voce

Thank you for your interest in contributing to **Voce**! Every bug report, feature idea, translation, and pull request helps make the app better.

## How to Contribute

1. **Report a Bug**: Open an issue using the [Bug Report template](.github/ISSUE_TEMPLATE/bug_report.md). Include your Android version, device model, and steps to reproduce.
2. **Suggest a Feature**: Open an issue using the [Feature Request template](.github/ISSUE_TEMPLATE/feature_request.md).
3. **Submit a Pull Request**:
   - Fork the repository and create a new branch from `main` (e.g. `feat/sleep-timer` or `fix/swipe-gesture`).
   - Keep changes focused and clean.
   - Make sure `./gradlew assembleDebug` and `./gradlew testDebugUnitTest` pass.
   - Open a Pull Request describing what you changed and why.

## Code Style

- Kotlin + Jetpack Compose (Material 3).
- Keep the UI dark, minimal, and distraction-free.
- Prefer on-device, privacy-respecting, zero-cost open-source solutions over proprietary cloud dependencies.
