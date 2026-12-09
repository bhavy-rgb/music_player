# Contributing

## Ground rules

- `core` stays free of Compose and of platform-specific code.
- The engine exposes C only; JNI adapters live in `engine/src/jni_bridge.cpp`.
- New behaviour in `core` comes with a test. The suite runs without a display
  and without an audio device.
- No network call without a timeout, a size cap and an https check.

## Local checks

```bash
./scripts/build-native.sh Release
./gradlew :core:test :app:compileKotlin
```

## Style

Kotlin follows `kotlin.code.style=official` with 4-space indent and trailing
commas in multi-line argument lists. C++ is C++17, no exceptions across the C
ABI, and every exported function documents its failure mode.
