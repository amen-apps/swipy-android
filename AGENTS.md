# Android & Gradle Quota Efficiency Rules

1. **Ignore Build Artifacts:** Never read, search, or inspect `build/`, `.gradle/`, `.idea/`, `captures/`, or generated resource/binding files.
2. **Protect Gradle & Versions:** Do not edit `build.gradle`, `build.gradle.kts`, `gradle.properties`, or `gradle/libs.versions.toml` unless explicitly asked or proven required by a dependency/AGP error.
3. **Targeted File & Symbol Scope:** Inspect only the specific Kotlin/Java/XML/Compose files and functions involved. Do not scan the whole project or `app/src` tree blindly.
4. **Single-Pass Build Error Triage:** When a Gradle or Kotlin/Compose error occurs, paste or inspect only the failing file and exact stack trace lines; propose one focused fix per turn instead of speculative dependency changes.
5. **UI & APK Safety:** Keep changes scoped to the requested screen, ViewModel, or utility. Do not alter manifest permissions, ProGuard/R8 rules, or signing/release configs unless requested.
6. **Concise Responses:** Return only the changed code/diff and brief notes. Omit long explanations and unchanged boilerplate.
