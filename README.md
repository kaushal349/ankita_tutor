# PrepBoard — Interactive Whiteboard Java & DSA Interview Tutor (Android)

PrepBoard is an adaptive Android interview preparation app for Java Backend, DSA, Big-O Complexity, Spring Boot, MySQL, Payments Reliability, LLD, and System Design.

## Key Features
- **Today's Goals & 4 Focus Tracks (`Learn`):** Clear daily starting point (`Today's Goals`) with selectable focus tracks (`Today's Plan`, `DSA Goals`, `Java Live Code`, `Java & Backend`).
- **YouTube-Style Animated Classroom Whiteboards (42 animations across 21 topics):** Dry-erase stroke animations, moving marker pen, Chalkboard mode, scrubbable chapter bar, and explicit Time & Space Complexity strips on every DSA topic.
- **Interactive Java Live-Coding Whiteboard (3 flagship DSA labs):** Line-by-line Java walkthroughs (`Two Sum`, `Longest Substring Without Repeating Characters`, `Valid Parentheses`) with live dry-run variable cards and pause-and-check teacher checkpoints.
- **Red-Pen Handwritten Paper Code Grader:** Snap a photo of handwritten Java on notebook paper via Android Camera/Gallery -> Gemini Vision marks line-level corrections directly on your photo, speaks balanced feedback, and auto-updates your SRS + Competency Graph.
- **6-Axis Competency Intelligence Graph:** Live SVG radar tracking mastery & active struggles across DSA, Big-O, Code & Edges, Java & Spring, SQL & Payments, and Design & LLD.
- **Balanced Hinglish & Strict English-Only Toggle:** Respectful semi-formal classroom mentor Hinglish when ON; 100% pure English everywhere when OFF.
- **Hybrid Human Voice + Smart Multi-Layer Cache + Prepare Lesson:** Gemini 3.8 Flash-Lite/Flash TTS with 429 rotation + IndexedDB cache + Android Google Neural `hi-IN`/`en-IN` TTS fallback + native Android SpeechRecognizer mic.
- **In-App External Article Reader:** Uses Gemini URL Context (with Groq fallback & caching) so learners never leave the app.
- **100% Free & BYOK Privacy:** Zero paid backends; optional free-tier Gemini/Groq API keys stay local on-device and are never exported in progress backups.

## Download the Android APK (Built Automatically via GitHub Actions)
1. Open the **Actions** tab in this GitHub repository.
2. Select the latest green **Build PrepBoard Android APK & Run Tests** workflow run.
3. Under **Artifacts**, download **`PrepBoard-Android-APK`** and unzip **`PrepBoard-debug.apk`**.
4. Transfer to your Android phone (Android 8.0 / API 26+) and tap to install (enable *Install unknown apps* if prompted).

## Automated Tests
- **Prototype & Chaos Suites (32 tests):** `node --test prototype/prototype.test.mjs prototype/chaos_scenarios.test.mjs`
- **Kotlin Unit Tests:** `gradle test --no-daemon`
- **Debug APK Build:** `gradle assembleDebug --no-daemon`
