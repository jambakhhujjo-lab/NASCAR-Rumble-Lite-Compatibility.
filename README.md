# NASCAR Rumble Burik Lite Compatibility

> **ISOLATED LOW-END DEVICE COMPATIBILITY WORKSTREAM**
>
> **NOT THE MAIN PROJECT. DO NOT MERGE BACK.**

This repository is an independent compatibility build derived from the NASCAR Rumble Android source. Its initial target is the Indonesian Infinix Smart 8, reported as model **X6525, 4 GB RAM / 128 GB storage**.

## Strict scope

- Android package and installer compatibility.
- ABI and native-library compatibility.
- Startup, memory pressure, and runtime stability on low-memory devices.
- APK structure, artifact integrity, and real-device validation.

No unrelated gameplay or UI feature development. The main repository is read-only source material. No PR, merge, cherry-pick, or synchronization back to the main repository.

## Target device profile

- Model: Infinix Smart 8 Indonesia, X6525 (reported)
- RAM/storage: 4 GB / 128 GB (reported)
- SoC: Unisoc T606; GPU Mali-G57
- OS: Android 13 Go / XOS 13 (reported)
- Display: 6.6-inch, 720 × 1612, up to 90 Hz
- Battery: 5,000 mAh, 10 W

The CPU supports ARMv8-A, but that does not by itself establish the Android user-space ABI. Public third-party records for X6525 are mixed. The exact ABI list on the tester's handset remains **unverified**. Do not infer it from the model name or chipset.

## Source baseline

- Read-only source: `jambakhhujjo-lab/NASCAR-Rumble-Android`
- Branch: `feature/touch-controls-editor`
- Source head at import: `56c9e76c7d02f65c686df1a7de28b5fa80c6933d`
- Imported Android namespace remains `com.nascar.rumble` for existing JNI symbol compatibility.
- Application ID is changed to `com.nascar.rumble.buriklite` so this build can coexist with the main app.
- PCSX-ReARMed is built from pinned upstream commit `739260736b4d6ab22921ffd2391762476199c434` by CI; upstream source is not vendored here.

## Initial implementation status

- Independent compatibility branch created.
- Minimal launcher, touch overlay, controller mapping, JNI host, and native session source imported.
- ARM64-only native packaging is retained as a **baseline**, not a confirmed match for the target handset.
- PCSX-ReARMed core is generated during CI and packaged alongside the JNI host.
- First verified debug APK built by GitHub Actions run #4; see `docs/PROJECT_CHECKPOINT.md` for artifact hashes and verification details.
- No real-device compatibility claim has been made yet.

## Validation rules

A successful Gradle build proves compilation and packaging only. Before sharing an APK, verify:
1. APK exists and can be opened as a ZIP.
2. Package ID, version, min SDK, and target SDK.
3. Every packaged native library's ABI and ELF machine.
4. Core/JNI required symbols and native dependencies.
5. File size and SHA-256 checksum.
6. Installation and startup on a real target device.

Do not publish a beta until the artifact checks pass. A build passing on GitHub Actions is not proof that it installs or runs on the Infinix Smart 8.
