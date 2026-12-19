# JARVIS AI — पूरा Android प्रोजेक्ट (शुरू से)

यह ZIP एक पूरा Android Studio/Kotlin प्रोजेक्ट स्रोत है, कोई केवल patch/update नहीं। इसमें ऐप का source code, Gradle project files, manifest, permissions, GitHub Actions build workflow, Firebase/Gemini integration point और Hindi setup guide शामिल हैं।

> **ईमानदार स्थिति:** यह एक runnable starter/baseline है, अभी तुम्हारे बताए हर फीचर वाला अंतिम JARVIS नहीं। इस environment में Android SDK/Gradle उपलब्ध न होने से APK build test नहीं किया गया। असली on-device LLM, हमेशा सुनने वाला Hey JARVIS, मालिक की आवाज़ की biometric-जैसी पहचान और advanced accessibility/device-control अभी शामिल नहीं हैं। ZIP को पूरा source project समझो; इसे 100% complete assistant या tested APK न समझो।

## 1. अभी कोड में वास्तव में क्या है

- Native Android app, Kotlin; package `com.jarvis.offline`.
- Offline Personal Mode / Gemini Online Mode switch; चयन फोन में सेव रहता है।
- Offline में सीमित स्थानीय कमांड: Settings, Wi-Fi Settings, Internet Connectivity panel, Bluetooth Settings, Alarm list, Torch (Camera permission के बाद), volume up/down, media pause और installed launcher apps खोलना। YouTube command जानबूझकर block है।
- Offline voice input: Android का on-device SpeechRecognizer उपलब्ध होने पर ही। उपलब्ध न हो तो कोई network recognizer fallback नहीं; ऐप साफ मना करता है।
- Text-to-Speech से जवाब; सामान्य उत्तर स्क्रीन पर छिपाने का प्रयास, स्पष्ट screen request पर दिखाता है।
- SQLite local memory: Personal, Permanent Instruction, Knowledge, Preference; save/list/edit/delete.
- Memory category और content AES-GCM से encrypt; key Android Keystore में। Auto Backup बंद।
- Online Mode में Firebase AI Logic के जरिए Gemini request. Phone-command handler केवल Offline mode में चलता है। Memory share checkbox default OFF; केवल उस request में checkbox चुनने पर memory context भेजा जाता है।
- GitHub Actions workflow debug APK build करके artifact upload करता है।

## 2. अभी क्या नहीं है

1. **Offline AI Brain:** GGUF/llama.cpp या अन्य on-device LLM runtime/model इस ZIP में नहीं है। Offline mode अभी सीमित commands और saved-memory matching करता है; सामान्य प्रश्नों का generative AI जवाब नहीं देता।
2. **Hey JARVIS always-on:** अभी mic button दबाना पड़ता है। Background wake-word service नहीं है।
3. **Owner-only voice lock:** speaker enrollment/verification/anti-spoofing नहीं है। इसलिए अभी यह दावा नहीं कि सिर्फ मालिक की आवाज़ पर ही चलेगा।
4. **पूर्ण फोन नियंत्रण:** Android सामान्य ऐप को हर setting बदलने नहीं देता। Wi-Fi/Mobile Data के लिए Internet panel/Settings खुलेगा और अंतिम toggle तुम्हें करना होगा। Calls/SMS/notifications/Accessibility automation अभी शामिल नहीं।
5. **Online Search grounding:** Gemini को web search grounding नहीं जोड़ा गया।
6. **Production security:** R8 release shrinking का आधार जोड़ा है; biometric app lock, tamper detection, encrypted backup/export, release keystore signing और penetration/security testing बाकी हैं। कोई APK चोरी/reverse engineering से 100% सुरक्षित नहीं हो सकता।

## 3. प्रोजेक्ट की संरचना

```text
JARVIS-AI/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── README_HINDI.md
├── SECURITY_AND_PRIVACY.md
├── .gitignore
├── .github/workflows/build.yml
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        └── java/com/jarvis/offline/
            ├── MainActivity.kt
            ├── MemoryStore.kt
            └── MemoryCrypto.kt
```

## 4. केवल Android फोन से GitHub पर डालना

1. ZIP डाउनलोड करके Android के Files app में Extract करो।
2. GitHub में नया repository बनाओ, नाम `JARVIS-AI` रख सकते हो। Private repository चुनना बेहतर है।
3. Extract किए `JARVIS-AI` folder के **अंदर की सभी फाइलें और folders** repository के root में upload करो। ध्यान: `settings.gradle.kts` सीधे repository के root में दिखना चाहिए; ZIP के अंदर अतिरिक्त nested `jarvis_work` folder नहीं होना चाहिए।
4. `app/google-services.json` अभी ZIP में नहीं है। Gemini सेटअप करना हो तभी Firebase से अपनी config डाउनलोड करके `app/` folder में जोड़ना। इसे public repository में upload मत करना; `.gitignore` इसे ignore करता है।
5. GitHub repository के Actions tab में `Build JARVIS APK` workflow खोलो। `Run workflow` दबाओ या `main` branch पर push करो।
6. Workflow सफल हो तो run खोलो → Artifacts → `JARVIS-Offline-debug` डाउनलोड करो। ZIP extract करके APK install करो। Android में install unknown apps permission माँगी जा सकती है।

## 5. Firebase + Gemini सेटअप

1. Firebase Console में project बनाओ।
2. Android app register करो: package `com.jarvis.offline`.
3. Firebase AI Logic / AI Services में Gemini Developer API enable करो।
4. `google-services.json` डाउनलोड करके project के `app/` folder में रखो।
5. Firebase App Check के लिए debug provider configure करो; debug token Firebase Console में register करो। Debug token को सार्वजनिक मत करो।
6. GitHub Actions build को config file नहीं मिलेगी यदि तुम उसे सुरक्षित तरीके से उपलब्ध नहीं कराते। बिना config ऐप local features के लिए build हो सकता है; Gemini Online उपलब्ध नहीं होगा। शुरुआती प्रयोग के लिए local Android Studio build में config रख सकते हो।

## 6. Privacy design

- Offline mode में user prompt Gemini को नहीं भेजा जाता; offline speech recognizer उपलब्ध न होने पर speech recognition रोक दी जाती है।
- Online mode में सवाल Gemini/Firebase तक जाता है। Local memory default से शामिल नहीं होती; checkbox स्पष्ट रूप से चुनने पर ही चुने हुए request में memory context जुड़ता है।
- App backup बंद है। Keystore key खोने/ऐप uninstall/फोन reset पर encrypted memory वापस न मिल सकेगी। अभी encrypted export/restore सुविधा नहीं है।
- Microphone और Camera permissions केवल जरूरत पड़ने पर माँगी जाती हैं।
- निजी जानकारी को Online prompt में लिखना फिर भी cloud को भेजना है; संवेदनशील जानकारी मत लिखो।

## 7. Build तकनीकी विवरण

- Android Gradle Plugin 8.7.3
- Kotlin 2.0.21
- Gradle 8.9 (GitHub Actions workflow इसी version से build करता है)
- JDK 17, compileSdk 35, minSdk 26, targetSdk 35
- Firebase BoM 35.2.0; Firebase AI Logic SDK

**Build verification:** इस ZIP को बनाने वाले environment में Gradle/Android SDK उपलब्ध नहीं था, इसलिए compile/test की पुष्टि नहीं है। पहला वास्तविक compile GitHub Actions में होगा। यदि build fail हो, Actions का पूरा error log भेजना; उसके अनुसार source ठीक किया जा सकेगा।
