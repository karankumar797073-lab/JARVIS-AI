# JARVIS AI — Security & Privacy Notes

## Threat model
The app is designed to keep offline memory on the device and avoid cloud requests while Offline Personal Mode is selected. This does not protect against a rooted/compromised phone, malicious OS, physical access while the phone is unlocked, Android accessibility abuse by other apps, screenshots, or a user intentionally sharing data online.

## Implemented
- AES/GCM/NoPadding encryption for local memory fields.
- AES key generated/stored by Android Keystore.
- Android Auto Backup disabled.
- Offline speech path refuses to use a potentially cloud-backed recognizer when on-device recognition is unavailable.
- Online memory sharing is opt-in per request.
- Online mode does not invoke local phone-command dispatcher.
- R8 minification configured for release builds.

## Not implemented / not guaranteed
- No app-level biometric lock yet.
- No owner speaker verification or anti-replay/liveness model.
- No encrypted export/restore.
- No tamper/root detection.
- No guarantee against APK copying or reverse engineering. APK signing proves publisher identity/integrity; it does not make code impossible to copy.
- No silent full-device control. Android permission boundaries remain in force.

## Release checklist before sharing APK
1. Create and protect a private release signing key; never commit it.
2. Configure release signing from local/CI secrets.
3. Keep Firebase config and App Check tokens out of public repositories.
4. Test Offline mode with mobile data and Wi-Fi both disabled; inspect network behavior.
5. Test permissions and commands on the exact target phone/Android version.
6. Add biometric lock and explicit confirmation for destructive/sensitive actions before daily use.
