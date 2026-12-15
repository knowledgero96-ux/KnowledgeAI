# KnowledgeAI

Tamil + English personal assistant for Android.

## Version 2.0
- Text commands and Android speech input
- Tamil text-to-speech replies
- Offline built-in commands: time, date, arithmetic, notes, battery
- Local notifications and reminders
- App launcher and Android Storage Access Framework file picker
- Notes stored in app-private preferences

## Limitations
This is an offline rule-based assistant, not yet a local large language model. Unknown questions require a future on-device model or optional online AI. Speech recognition availability and offline Tamil language packs depend on the Android speech service installed. Android microphone and notification permissions are user-controlled. Battery/vendor policies can affect reminder delivery.

GitHub Actions builds the debug APK using Java 17 and Gradle 8.9.
