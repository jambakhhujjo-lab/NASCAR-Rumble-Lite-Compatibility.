# NASCAR Rumble Burik Lite Compatibility

> **LOW-END DEVICE COMPATIBILITY EXPERIMENT**
>
> **NOT THE MAIN PROJECT. NOT A FEATURE-DEVELOPMENT BRANCH. DO NOT MERGE BACK.**

This repository is an isolated compatibility workstream derived from the NASCAR Rumble Android project. Its sole purpose is to investigate and improve installation and runtime compatibility on low-end Android devices, initially targeting the Infinix Smart 8 class of hardware (Unisoc T606, Android 13 Go, 3–4 GB RAM).

## Strict scope

- Verify Android package/install compatibility.
- Audit device ABI support and build every required native dependency for each supported ABI.
- Reduce memory pressure and improve startup/runtime stability on constrained devices.
- Validate APK packaging and installation with evidence from real devices.

## Out of scope

- No unrelated gameplay or UI feature development.
- No feature parity roadmap with the main project.
- No changes to the main repository.
- No pull requests, merges, cherry-picks, or synchronization back into `jambakhhujjo-lab/NASCAR-Rumble-Android`.

## Working rules

1. Keep this repository independent.
2. Treat the main repository as read-only source material.
3. Do not claim device compatibility based only on successful compilation.
4. Record device model, Android version, ABI list, install result, and runtime result for every test.
5. Do not publish a beta APK until its artifact, package metadata, and checksums are verified.

## Initial target profile

- Device class: Infinix Smart 8
- SoC: Unisoc T606 / Mali-G57 MP1
- Android: Android 13 Go / XOS 13 (reported target profile; exact variant must be confirmed)
- Memory: 3 GB or 4 GB RAM
- Display: 720 × 1612, 90 Hz

**Status:** Isolated repository initialized. Compatibility audit and source selection pending.
