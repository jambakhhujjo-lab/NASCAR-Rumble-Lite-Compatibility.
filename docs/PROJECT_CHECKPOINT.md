# Burik Lite Project Checkpoint

Last updated: 2026-12-14 (JNI host load moved into guarded Activity startup; CI static contract updated; runs #21-#24 in progress)

## 1. Project boundary and rules

- Repository: jambakhhujjo-lab/nascar-rumble-burik-lite-compatibility
- Branch: compat/smart8-x6525-4gb-baseline
- Target: Infinix Smart 8 Indonesia, model X6525; reported 4 GB RAM / 128 GB; Unisoc T606, Mali-G57 MP1; Android 13 Go / XOS 13.
- ABI fixed: 32-bit ARM armeabi-v7a only.
- Scope is narrowly focused on APK installability, launcher Activity registration, ARM32 native packaging/loading, and first startup.
- Do not investigate mapping/gameplay/audio unless evidence shows a direct install/startup blocker.
- 100% free. No paid cloud/device service, no billing, and no emulator reruns without hardware acceleration.
- Do not use the friend's phone as an uncontrolled beta-test device.
- Main NASCAR Rumble repository remains untouched. No PR, merge, cherry-pick, or sync back.

## 2. Source/build baseline

- Imported source baseline: main repo branch feature/touch-controls-editor at commit 56c9e76c7d02f65c686df1a7de28b5fa80c6933d (read-only provenance).
- Namespace com.nascar.rumble; application ID com.nascar.rumble.buriklite.
- AGP 8.7.3; Kotlin 2.0.21; Gradle 8.9; JDK 17.
- compileSdk 35; minSdk 26; targetSdk 35.
- Native ABI filter: armeabi-v7a only.
- JNI host: libnara_libretro_host.so.
- Core: libpcsx_rearmed_libretro.so, PCSX-ReARMed pinned at 739260736b4d6ab22921ffd2391762476199c434, ARMv7 NEON.
- Both native libraries must be ELF32/ARM and packaged under lib/armeabi-v7a/.

## 3. Previously completed work and artifact evidence

- Independent compatibility repository/branch and minimal app subset established.
- Launcher background decode uses RGB_565.
- App icon uses NASCAR Rumble PS1 cover.
- Native audio pull allocation/copy optimization exists, but audio is outside the current milestone.
- ARM32 migration is complete in Gradle, NDK core build, packaging, and ELF verification.
- Run #20 (ID 49294770658) built and uploaded artifact ID 16755490954.
- Run #20 archive SHA-256: d970a63953ee7cd56d4891b6e5e560ae4cf3d2b5b1a3689f0453129c556a7c65.
- Run #20 APK SHA-256: 4301d0c4014706221d896d1e33c17fba9b6d6582e01e4d91d1f0394391efda27.
- Independent audit passed ZIP integrity, APK package/version/SDK metadata, debug v2 signature, ABI path, ELF32/ARM host and core, native dependency allowlists, and JNI/core exports.
- Run #20 emulator job failed before boot due missing hardware acceleration. No install/startup test ran. Do not rerun that emulator job.

## 4. Source audit: startup blocker and fix

Finding:
- MainActivity previously loaded nara_libretro_host in the companion object initializer.
- If Android's dynamic linker failed to load the JNI host, class initialization could fail before onCreate. The existing try/catch in onCreate could not catch this failure, and the app could exit before showing its launcher/error state.

Fix committed:
- Moved System.loadLibrary("nara_libretro_host") into onCreate, inside the existing try/catch path.
- Host load success is tracked with nativeHostLoaded.
- PCSX core probe success is tracked with nativeCoreReady, requiring the RUNTIME_PROBE_OK result.
- Host failure now produces NATIVE_HOST_LOAD_FAILED in the launcher status.
- Core load/probe failure produces CORE_LOAD_FAILED in the launcher status.
- Game launch is blocked unless both host and core are ready.
- Surface, audio, input, pause/resume, save, and unload native calls are gated so the launcher can remain open if native loading fails.
- This is a defensive startup behavior fix. It does not prove that the native libraries will load successfully on X6525.

Source commit:
- 0286ab434a81ed18c4d60d5ee8f7cacd32b4a215 - move JNI host load into guarded Activity startup and gate native callbacks.

## 5. Free static install/startup contract

Added scripts/verify_startup_contract.py:
- Parses AndroidManifest.xml and verifies .MainActivity has MAIN/LAUNCHER and exported=true.
- Verifies namespace, applicationId, minSdk 26, targetSdk 35, and armeabi-v7a-only ABI.
- Rejects broad storage permissions.
- Verifies host/core System.loadLibrary calls are inside Activity startup in the expected order.
- Verifies core probe, launcher initialization, native readiness flags, game-launch gate, JNI declarations, and CMake host target.
- Clearly reports this as a source-only static check, not an APK install or runtime test.

The checker was updated after the guarded native-load fix:
- Commit 8916bab039fc985e582fc6c364154a9a34051111 - initial checker.
- Commit f399b40902a8a70f1b07928addb22276ab114415 - checker now validates guarded startup and native readiness gating.

Workflow:
- Commit e01bf83714169b511eb1c62c675bb54b4895116c removes the unsupported Android x86_64 emulator job and adds the static startup contract step.
- Workflow now performs ARM32 core build, APK build, static startup contract, APK metadata/signature/alignment/ELF/JNI checks, and artifact upload only.
- No emulator job is present in the corrected workflow. No paid services used.

## 6. Current CI runs

- Run #21, ID 49309715793: automatically triggered by the first script commit before the workflow was corrected. It uses the old workflow definition, so it may still reach the unsupported emulator job after build. It was not manually rerun.
- Run #22, ID 49309753479: automatically triggered by corrected workflow commit e01bf83. Job list contains only build-core; no emulator job. At last inspection, ARMv7 core checks passed and Gradle APK build was still running.
- Run #23, ID 49310639422: automatically triggered by the MainActivity native-load fix commit. It uses the then-current checker revision and may fail the stale checker assertion because the checker update was committed immediately afterward. Treat as superseded by run #24.
- Run #24, ID 49310765796: automatically triggered by updated static checker commit f399b40. This is the authoritative CI run for the native-load fix plus updated startup contract. At last inspection, ARMv7 core checks passed and Gradle APK build was still running.
- No new artifact from runs #21-#24 has been independently audited yet.

## 7. Evidence separation

**Passed:**
- Run #20 build and independent static APK audit.
- Static source inspection of manifest, launcher Activity, JNI host/core load sequence, and native packaging.
- Corrected workflow structure confirmed to have no emulator job in run #22.

**Pending:**
- Run #24 Gradle build.
- Run #24 startup contract script.
- Run #24 APK static verification and artifact upload.
- Independent audit of the new artifact if upload succeeds.
- Physical X6525 install, Activity launch, and actual dynamic linker/native load.

A successful build or static contract does not prove physical install/startup. Do not call the APK device-tested or final runtime-ready.

## 8. Next actions

1. Monitor run #24, the authoritative run for the current native-load fix and checker.
2. If build/static checks pass, download and independently inspect the artifact and checksum.
3. If any check fails, inspect the exact failing step and make only a bounded install/startup/native-load correction.
4. Defer physical-device testing until it can be done at no cost and without making the friend an uncontrolled beta tester.

## Operating rule

Work only in this compatibility repository and branch. Keep ABI armeabi-v7a only. 100% free. No unsupported emulator reruns. No unrelated gameplay/mapping/audio investigations. Update this checkpoint and Issue #1 after each meaningful result. Build/static success is not physical runtime proof.
