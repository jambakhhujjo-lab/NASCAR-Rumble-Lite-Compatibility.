#!/usr/bin/env python3
"""Static startup/install contract checks for NASCAR Rumble Burik Lite.

These checks inspect source/configuration only. They do not install the APK,
execute ARM32 code, or prove runtime compatibility on a physical device.
"""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
ANDROID = "{http://schemas.android.com/apk/res/android}"

def fail(message: str) -> None:
    print(f"STARTUP_CONTRACT_FAILED: {message}", file=sys.stderr)
    raise SystemExit(1)

manifest_path = ROOT / "app/src/main/AndroidManifest.xml"
gradle_path = ROOT / "app/build.gradle.kts"
activity_path = ROOT / "app/src/main/java/com/nascar/rumble/MainActivity.kt"
cmake_path = ROOT / "app/src/main/cpp/CMakeLists.txt"

for path in (manifest_path, gradle_path, activity_path, cmake_path):
    if not path.is_file():
        fail(f"required source file missing: {path.relative_to(ROOT)}")

try:
    manifest = ET.parse(manifest_path).getroot()
except ET.ParseError as error:
    fail(f"AndroidManifest.xml is not valid XML: {error}")

application = manifest.find("application")
if application is None:
    fail("manifest has no application element")

launcher = None
for activity in application.findall("activity"):
    filters = activity.findall("intent-filter")
    has_main = any(
        any(action.get(ANDROID + "name") == "android.intent.action.MAIN"
            for action in intent_filter.findall("action"))
        and any(category.get(ANDROID + "name") == "android.intent.category.LAUNCHER"
                for category in intent_filter.findall("category"))
        for intent_filter in filters
    )
    if has_main:
        launcher = activity
        break

if launcher is None:
    fail("no Activity has both MAIN action and LAUNCHER category")
if launcher.get(ANDROID + "name") != ".MainActivity":
    fail("launcher Activity is not .MainActivity")
if launcher.get(ANDROID + "exported") != "true":
    fail("launcher Activity must explicitly set android:exported=true")

for permission in manifest.findall("uses-permission"):
    name = permission.get(ANDROID + "name", "")
    if name in {
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.WRITE_EXTERNAL_STORAGE",
        "android.permission.MANAGE_EXTERNAL_STORAGE",
    }:
        fail(f"unexpected broad storage permission: {name}")

gradle = gradle_path.read_text(encoding="utf-8")
required_gradle = {
    "namespace": r'namespace\s*=\s*"com\.nascar\.rumble"',
    "applicationId": r'applicationId\s*=\s*"com\.nascar\.rumble\.buriklite"',
    "minSdk": r'minSdk\s*=\s*26',
    "targetSdk": r'targetSdk\s*=\s*35',
    "ARM32-only ABI": r'abiFilters\s*\+=\s*listOf\(\s*"armeabi-v7a"\s*\)',
}
for label, pattern in required_gradle.items():
    if not re.search(pattern, gradle):
        fail(f"Gradle config does not satisfy {label}")

activity = activity_path.read_text(encoding="utf-8")
host_load = 'System.loadLibrary("nara_libretro_host")'
core_load = 'System.loadLibrary("pcsx_rearmed_libretro")'
if host_load not in activity:
    fail("MainActivity does not load the JNI host library")
if core_load not in activity:
    fail("MainActivity does not load the PCSX-ReARMed core")
on_create_start = activity.index("override fun onCreate")
on_create = activity[on_create_start:]
if activity.index(host_load) < on_create_start:
    fail("JNI host load must be inside Activity onCreate, not a static initializer")
if activity.index(core_load) < activity.index(host_load):
    fail("core load must happen after the JNI host load")
if "runtimeMessage = try" not in on_create:
    fail("native load attempts must be protected by the onCreate error handler")
if "nativeHostLoaded = true" not in on_create:
    fail("successful JNI host load is not tracked")
if "nativeCoreReady = it.startsWith(\"RUNTIME_PROBE_OK\")" not in on_create:
    fail("core probe success is not tracked")
if "probeCore(applicationInfo.nativeLibraryDir, filesDir.absolutePath)" not in on_create:
    fail("onCreate does not probe the packaged core")
if "restoreSelectedGame()" not in on_create or "showHome()" not in on_create:
    fail("onCreate no longer restores selection and constructs the launcher")
if "if (!nativeHostLoaded || !nativeCoreReady)" not in activity:
    fail("game launch is not blocked when native runtime is unavailable")
if "if (nativeHostLoaded && nativeCoreReady" not in activity:
    fail("surface/resume callbacks are not gated on native readiness")
if activity.count("if (nativeHostLoaded && nativeCoreReady)") < 4:
    fail("native lifecycle calls are not consistently gated on successful core probe")
if "if (!nativeHostLoaded || !nativeCoreReady) return" not in activity:
    fail("save/audio native entry points are not gated on native readiness")

jni_methods = (
    "probeCore", "nativeLoadGame", "nativeUnloadGame", "nativeSetButton",
    "nativeSetSurface", "nativeStartLoop", "nativeStopLoop",
    "nativeGetAudioSampleRate", "nativePullAudio", "nativeSaveState",
    "nativeLoadState",
)
for method in jni_methods:
    if not re.search(r'private\s+external\s+fun\s+' + re.escape(method) + r'\s*\(', activity):
        fail(f"missing external JNI declaration: {method}")

cmake = cmake_path.read_text(encoding="utf-8")
if not re.search(r'add_library\(\s*nara_libretro_host\s+SHARED', cmake):
    fail("CMake does not define shared JNI library nara_libretro_host")

print("STATIC_STARTUP_CONTRACT_OK")
print("Verified: launcher Activity, package/SDK/ARM32 config, guarded host/core load,")
print("native readiness gates, JNI declarations, CMake host target, and storage permissions.")
print("LIMIT: source-only check; no APK install, ARM32 execution, or device startup was tested.")
