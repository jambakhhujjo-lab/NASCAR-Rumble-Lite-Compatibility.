# Burik Lite Project Checkpoint

Last updated: 2026-12-14 (launcher icon source updated)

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

6. **Real device ABI confirmation:** pending. Do not infer 32-bit-only or 64-bit support from the chipset, Go branding, or third-party model listings.
7. **Installation and first launch on X6525:** pending.
8. **Game load, video, audio, touch input and save-state runtime checks:** pending.
9. **RAM pressure, thermal behavior and longer session stability:** pending.
10. **Release candidate:** blocked until real-device validation is complete.

## Static review findings / next work

- The APK is ARM64-only. Do not hand it out as confirmed compatible until the handset ABI is known.
- The launcher background is decoded as RGB_565. The missing `android.graphics.Bitmap` import found in run #6 was added; run #7 passed Kotlin compilation, APK build, APK verification, and artifact upload. Real-device memory behavior still needs measurement.
- The launcher icon preparation script still downloads its source image during CI. Make this input deterministic in a later build-hygiene checkpoint.
- UI build label now matches package version 0.1.0 (commit `3741213511b88ffe153a11b80453bbbd693e836c`).
- CI run #5 passed the JNI host dynamic-dependency allowlist check.
- JNI host dynamic dependencies are checked against Android system libraries; run #5 passed.
- A successful build and APK verification do not prove installation or gameplay on the target handset.

## Latest CI status

- Run #7: success, commit `eaa82265c3c67dd2aa14db13b449044272b17b1b`.
- All 14 build and verification steps passed, including APK identity/signature/alignment/native payload checks.
- Artifact: `nascar-rumble-burik-lite-arm64-debug`, artifact ID `16723593515`, ZIP size 5,212,641 bytes, SHA-256 `fca280480e7f21c21aac33239d6227ea46f17ecb3068bef97aa0b7a04a65986d`.
- This confirms the RGB_565 code compiles and is packaged; it does not measure runtime memory or prove device compatibility.

## Latest CI failure review

- Run #6 failed at `:app:compileDebugKotlin` with `Unresolved reference: Bitmap` in `MainActivity.kt:149`.
- Native core build and core verification passed; APK build, APK verification, and artifact upload were skipped because Kotlin compilation failed.
- Root cause: missing `android.graphics.Bitmap` import after introducing `Bitmap.Config.RGB_565`.
- Follow-up code commit `eaa82265c3c67dd2aa14db13b449044272b17b1b` adds the missing import. Run #7 passed and confirms the compile fix.

## Operating rule

For each code checkpoint: inspect likely failure modes first, make a bounded change, run CI, inspect failure logs or the produced APK, then update this checkpoint. Never claim runtime compatibility without real-device evidence.


## Launcher icon source audit

- The icon preparation script now uses the verified PSX Data Center NTSC-U front cover for NASCAR Rumble (SLUS-01068), 800 × 786 JPG, and generates square mipmap launcher icons from it.
- The source image is still downloaded during CI, so network availability remains a build dependency. The visual source is now explicit and verified; storing a pinned local copy remains a later reproducibility improvement.
- The isolated Burik Lite repository does not contain that cover image. The read-only source repository also contains no separate cover/icon image; its only raster asset is `NASCAR_Rumble_Launcher_Background_Clean.jpg`.
- That existing background is a distinct composition (project branding, race car and stadium), not the original game box cover. It must not be silently substituted for the existing launcher artwork.
- Firecrawl could confirm the remote URL responds, but did not provide image bytes suitable for committing as a local asset. No visual asset or icon generation behavior has been changed.
- Launcher icon visual update is committed in `aff1fa490f204e7a2716af879a27a831f5cef949`; the next CI run must confirm source download, image validation, mipmap generation, and APK packaging.
