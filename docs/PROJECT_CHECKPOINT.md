# Burik Lite Project Checkpoint

Last updated: 2026-12-14 (native audio pull allocation reduced; CI validation pending)

## Fixed project boundaries

- Independent repository: `jambakhhujjo-lab/nascar-rumble-burik-lite-compatibility`
- Working branch: `compat/smart8-x6525-4gb-baseline`
- Main NASCAR Rumble repository is read-only source material.
- No PR, merge, cherry-pick, or synchronization back to the main repository.
- Scope is limited to install/package compatibility, ABI/native support, startup, memory pressure, and runtime stability.

## Target handset

- Infinix Smart 8 Indonesia, reported model X6525.
- 4 GB RAM / 128 GB storage.
- Unisoc T606, Mali-G57.
- Android 13 Go / XOS 13.
- Exact Android user-space ABI on the tester's handset remains **unverified**.

## Completed checkpoints

1. **Repository isolation:** completed. Separate repository and compatibility branch exist.
2. **Target profile:** completed using the reported Indonesian 4/128 GB model. ABI remains an explicit open item.
3. **Source baseline import:** completed from `NASCAR-Rumble-Android` branch `feature/touch-controls-editor`, source commit `56c9e76c7d02f65c686df1a7de28b5fa80c6933d`.
4. **Initial native + APK build:** completed. GitHub Actions run #3, commit `5071a45e7168f0bd46b06d83d7dba00906e8d7a8`, conclusion `success`.
5. **APK package verification:** completed. GitHub Actions run #5, commit `3741213511b88ffe153a11b80453bbbd693e836c`, conclusion `success`. Run #5 includes the additional JNI host dynamic-dependency allowlist check.
   - Artifact: `nascar-rumble-burik-lite-arm64-debug`
   - Artifact ID: `16723554621`
   - Artifact ZIP SHA-256: `07a0b87c256edfd82d28d5f309e0369fd7371f39764e54c2c22680baf1f076f0`
   - APK size: 4,111,187 bytes
   - APK SHA-256: `eaf13805afa7647e1dcac8ae20042a892bf9b5f49275e93dc652b9e6de254390`
   - Package: `com.nascar.rumble.buriklite`
   - Version: `0.1.0 (1)`
   - minSdk 26; targetSdk 35
   - Native payload: `libnara_libretro_host.so` and `libpcsx_rearmed_libretro.so`, both under `arm64-v8a` only.
   - APK signature verified with Android debug key; this is not a production release signature.
   - ZIP alignment, package identity, native ELF architecture, JNI exports and required APK contents passed CI checks.

6. **RGB_565 launcher decode compile validation:** completed in run #7 after adding the missing Bitmap import. Runtime memory impact remains unmeasured on the target handset.

## Open checkpoints

7. **Real device ABI confirmation:** pending. Do not infer 32-bit-only or 64-bit support from the chipset, Go branding, or third-party model listings.
8. **Installation and first launch on X6525:** pending.
9. **Game load, video, audio, touch input and save-state runtime checks:** pending.
10. **RAM pressure, thermal behavior and longer session stability:** pending.
11. **Release candidate:** blocked until real-device validation is complete.

## Static review findings / next work

- The APK is ARM64-only. Do not hand it out as confirmed compatible until the handset ABI is known.
- The launcher background is decoded as RGB_565. The missing `android.graphics.Bitmap` import found in run #6 was added; run #7 passed Kotlin compilation, APK build, APK verification, and artifact upload. Real-device memory behavior still needs measurement.
- The launcher icon preparation script downloads the verified PSX Data Center NTSC-U front cover (SLUS-01068) during CI, validates the image, center-fits it to square, and generates Android mipmap icons. This build-time network dependency remains; pinning a local copy is a later reproducibility improvement.
- UI build label now matches package version 0.1.0 (commit `3741213511b88ffe153a11b80453bbbd693e836c`).
- CI run #5 passed the JNI host dynamic-dependency allowlist check.
- A successful build and APK verification do not prove installation or gameplay on the target handset.

## Latest CI status

- Run #8: success, run ID `49230444432`, commit `aff1fa490f204e7a2716af879a27a831f5cef949` (launcher cover icon).
- All 14 build and verification steps passed. The dedicated `Prepare original NASCAR Rumble cover launcher icon` step passed, followed by APK build, APK verification, and artifact upload.
- Artifact: `nascar-rumble-burik-lite-arm64-debug`, artifact ID `16724699723`, ZIP size `5,210,658` bytes, ZIP SHA-256 `de3edf786217caecc4f37413fe5a76ccffcc8019f274071e029f49743daf8063`.
- APK: `NASCAR-Rumble-Burik-Lite-0.1.0-arm64-debug.apk`, size `4,110,215` bytes, SHA-256 `ae7184dff732aaf82e600acd95ac23773e97ebfe6301a168cbc2d3f87944575e`.
- Verified package `com.nascar.rumble.buriklite`, version `0.1.0 (1)`, minSdk 26, targetSdk 35, ARM64-only native payload, and v2 debug signature. APK contains all five generated `mipmap-*-v4/ic_launcher.png` assets. The extracted xxxhdpi icon was visually inspected and is the NASCAR Rumble PS1 front cover.
- This verifies the icon is packaged in the APK; it does not prove installation, runtime compatibility, or gameplay on the Infinix Smart 8.

## Latest CI failure review

- Run #6 failed at `:app:compileDebugKotlin` with `Unresolved reference: Bitmap` in `MainActivity.kt:149`.
- Native core build and core verification passed; APK build, APK verification, and artifact upload were skipped because Kotlin compilation failed.
- Root cause: missing `android.graphics.Bitmap` import after introducing `Bitmap.Config.RGB_565`.
- Follow-up code commit `eaa82265c3c67dd2aa14db13b449044272b17b1b` adds the missing import. Run #7 passed and confirms the compile fix.

## Runtime audit and bounded fix (2026-12-14)

- Static review found that `nativePullAudio()` allocated and zero-initialized a temporary `std::vector<jshort>` on every JNI audio pull, then copied it into the reusable Kotlin PCM buffer. This created avoidable native heap churn on the audio thread.
- Commit `28588fc2f087fef14621582a35449271ed882e68` changes the pull path to write directly into the caller-provided `ShortArray` through JNI, zero-fill only the requested stereo sample range, and preserve complete left/right frame alignment. The temporary vector and extra array copy are removed.
- The direct JNI array access is released on the normal return path. Runtime audio quality, underruns, and lifecycle behavior still require device testing.
- No change was made to the video conversion loop, audio thread shutdown, save-state limit, or ABI while evidence is still insufficient to justify broader changes.
- CI build and native static verification for this fix are pending.

## Operating rule

For each code checkpoint: inspect likely failure modes first, make a bounded change, run CI, inspect failure logs or the produced APK, then update this checkpoint. Never claim runtime compatibility without real-device evidence.


## Launcher icon source audit

- The icon preparation script uses the PSX Data Center NTSC-U front cover for NASCAR Rumble (SLUS-01068), source image 800 × 786 JPG. CI successfully downloaded and validated it, center-fitted it to a square, and generated all five Android mipmap density assets.
- Run #8 confirms the icon assets are packaged in the APK. The xxxhdpi icon extracted from the built APK was visually inspected: it shows the NASCAR Rumble front cover.
- The image remains a build-time download rather than a committed local asset, so network availability remains a build dependency. Pinning a local copy is a later reproducibility improvement.
- This is the Android app launcher icon only. The existing in-app launcher/library background remains unchanged.


## Run #9 artifact inspection (2026-12-14)

- GitHub Actions run #9 completed with `success` for commit `28588fc2f087fef14621582a35449271ed882e68`.
- Downloaded artifact ID `16744377065`; ZIP size 5,210,658 bytes; GitHub artifact SHA-256 `7a98ac9fa8a66ffebaebe2c05b69be492f5ba03faac7ee79599ec8ebe7f60852`.
- ZIP integrity test passed. It contains the APK, the APK checksum file, the build verification report, and the pinned ARM64 PCSX core source/build payload.
- APK SHA-256 independently recomputed from both APK filenames: `c26e43c444b28a356cc3c25aa508c337456999ffec4cf73eb227f1b3f045ed3a`; matches the packaged `.sha256` file.
- APK identity report: package `com.nascar.rumble.buriklite`, version `0.1.0 (1)`, minSdk 26, targetSdk 35, ARM64-only native payload, debug-key V2 signature (not a production signature).
- Extracted native libraries both identify as ELF64 AArch64. Host JNI library depends only on Android system libraries `liblog.so`, `libandroid.so`, `libdl.so`, `libm.so`, and `libc.so`; PCSX core depends on `libm.so`, `libdl.so`, and `libc.so`.
- Required JNI exports for game load, surface, loop stop, and audio pull are present in the packaged host library.
- These are artifact/package/static ELF checks only. No Android emulator or physical X6525 device is attached to this execution environment; install, first launch, gameplay, audio, memory, and thermal behavior remain untested.
