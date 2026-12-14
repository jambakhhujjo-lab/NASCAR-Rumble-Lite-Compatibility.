# Burik Lite Project Checkpoint

Last updated: 2026-12-14 (ARM32 build #12 passed static artifact verification; CI label correction queued)

## 1. Project boundary

- Independent repository: `jambakhhujjo-lab/nascar-rumble-burik-lite-compatibility`
- Working branch: `compat/smart8-x6525-4gb-baseline`
- This checkpoint applies only to NASCAR Rumble Burik Lite.
- Main NASCAR Rumble repository is read-only source material.
- Do not create a PR, merge, cherry-pick, or synchronize changes back to the main repository.
- Scope: package/install compatibility, ABI/native support, startup, memory pressure, and runtime stability. No unrelated gameplay or UI feature work.

## 2. Target profile and compatibility decision

- Target: Infinix Smart 8 Indonesia, reported model X6525.
- Retail configuration reported: 4 GB RAM / 128 GB storage.
- SoC: Unisoc T606; GPU: Mali-G57.
- OS profile: Android 13 Go / XOS 13.
- Project decision: target **32-bit ARM `armeabi-v7a` only** for the Indonesia retail firmware family, based on the user's confirmation that the locally sold variants share the same hardware/firmware basis.
- This is the selected compatibility target, not proof of successful installation or runtime operation on a physical handset.

## 3. Source provenance and isolation

- Read-only source repository: `jambakhhujjo-lab/NASCAR-Rumble-Android`
- Imported branch: `feature/touch-controls-editor`
- Source commit at import: `56c9e76c7d02f65c686df1a7de28b5fa80c6933d`
- Imported namespace remains `com.nascar.rumble` to preserve JNI symbol names.
- Burik Lite application ID: `com.nascar.rumble.buriklite`, allowing coexistence with the main app.
- PCSX-ReARMed source is fetched in CI at pinned commit `739260736b4d6ab22921ffd2391762476199c434`.

## 4. Current build configuration

- Android Gradle Plugin 8.7.3; Kotlin 2.0.21.
- CI Gradle 8.9; JDK 17; compileSdk 35; minSdk 26; targetSdk 35.
- Native ABI filter: `armeabi-v7a` only.
- JNI host and PCSX-ReARMed core must both be ARM32 and packaged under `lib/armeabi-v7a/`.
- PCSX core build target: `armv7neon`.
- Debug APK only; not a production-signed release.

## 5. Completed work

1. Independent repository and branch established; main repo left untouched.
2. Minimal Android launcher, touch overlay, controller mapping, JNI host, and native session source imported.
3. Launcher background decode changed to RGB_565; compile fix for missing Bitmap import included.
4. Android app icon changed to the NASCAR Rumble PS1 front cover. In-app launcher/library background remains unchanged.
5. JNI audio pull changed to fill the reusable Kotlin ShortArray directly, removing a temporary native vector allocation and extra copy. Runtime audio behavior remains untested.
6. Earlier ARM64 debug APK run #9 was downloaded and statically inspected. Its checksums, ZIP integrity, package identity, signature, JNI exports, and ELF64/AArch64 libraries passed. **That ARM64 APK is superseded for the selected ARM32 target and must not be distributed as the Smart 8 compatibility build.**

## 6. ARM32 migration and latest CI

The ARM32 migration was committed to this compatibility branch only:

- Gradle ABI filter changed to `armeabi-v7a`.
- CI core target changed to ARMv7 NEON.
- NDK compiler target changed to `armv7a-linux-androideabi`.
- Core and JNI host packaging/verification paths changed to `lib/armeabi-v7a/`.
- CI ELF checks changed to ELF32 / ARM.
- Compatibility audit documentation updated for the ARM32 target.

Relevant commits:
- `54e51a3728bfee87cb378a7ad181073ca33028ed` - Gradle ARM32 ABI filter.
- `e67ff9ac03078d9e95c68651e1042cf432aa6788` - ARM32 CI toolchain and APK verification paths.
- `37f86155f75e2a288d877f469dfe229d5d50fe16` - audit documentation correction.

Latest CI:
- Workflow: Burik Lite ARM32 compatibility build.
- Run #12, ID `49278577712`.
- Head commit: `e67ff9ac03078d9e95c68651e1042cf432aa6788`.
- Status: `success`.
- Artifact ID `16746282844`; archive SHA-256 `089711b1a5a9f5000bd9d5f53d16f12cfcd3721e94f62b313b7d06fd98a254ed`.
- APK SHA-256 `68d9a4d5847854794cf9d6bcf40e89798c22d7b8c1198f5cae387835a85ff3bf`; size 3,341,683 bytes.
- Static inspection passed: package `com.nascar.rumble.buriklite`, version 0.1.0 (1), minSdk 26, targetSdk 35, debug signature v2, valid ZIP, both native libraries ELF32/ARM under `lib/armeabi-v7a/`, and no other ABI payload.
- Artifact metadata and workflow upload label incorrectly said ARM64 even though the APK payload was ARM32. A workflow-only naming correction has been committed after this run; a fresh CI run is needed to produce a correctly named artifact.

## 7. Known risks / pending verification

- Repeat CI after correcting the artifact name/path so the downloadable artifact is explicitly labeled ARM32.
- The downloaded run #12 APK passed static package, signature, ZIP, checksum, ELF32/ARM, ABI-path, and native-payload checks.
- The CI script still downloads the launcher cover image during build; network availability remains a reproducibility dependency.
- Launcher bitmap memory, video conversion CPU cost, audio underruns/lifecycle, save-state allocation, and startup probe cost require target-device measurement.
- No install, first launch, gameplay, audio, memory, thermal, or long-session test has been performed on the physical X6525.

## 8. Next actions

1. Confirm the follow-up CI run produces the correctly named ARM32 artifact.
2. Test installation and launch on the Infinix Smart 8 X6525.
3. Test game load, video, audio, touch input, save/load state, RAM pressure, heat, and longer-session stability.
4. Do not claim full compatibility or publish a release until physical-device tests pass.

## Operating rule

For this Burik Lite repository only: inspect the likely failure path, make a bounded change, run CI, inspect logs and the actual artifact, then update this checkpoint. A successful build is not proof of runtime compatibility.
