#include <jni.h>
#include <android/log.h>
#include <dlfcn.h>

#include <cstddef>
#include <cstdint>
#include <cstdarg>
#include <cstdio>
#include <string>

namespace {

constexpr const char* kTag = "NASCAR-RUMBLE";

using RetroEnvironment = bool (*)(unsigned, void*);
using RetroVideoRefresh = void (*)(const void*, unsigned, unsigned, std::size_t);
using RetroAudioSample = void (*)(std::int16_t, std::int16_t);
using RetroAudioSampleBatch = std::size_t (*)(const std::int16_t*, std::size_t);
using RetroInputPoll = void (*)();
using RetroInputState = std::int16_t (*)(unsigned, unsigned, unsigned, unsigned);

struct RetroSystemInfo {
    const char* library_name;
    const char* library_version;
    const char* valid_extensions;
    bool need_fullpath;
    bool block_extract;
};

struct RetroLogCallback {
    void (*log)(int, const char*, ...);
};

struct ProbeContext {
    std::string system_directory;
    std::string save_directory;
    unsigned environment_calls = 0;
    unsigned accepted_commands = 0;
};

ProbeContext* g_probe = nullptr;

void coreLog(int priority, const char* format, ...) {
    if (!format) return;
    char message[1024];
    va_list args;
    va_start(args, format);
    vsnprintf(message, sizeof(message), format, args);
    va_end(args);
    __android_log_print(ANDROID_LOG_INFO, kTag, "PCSX: %s", message);
}

bool environmentCallback(unsigned command, void* data) {
    if (!g_probe) return false;
    ++g_probe->environment_calls;

    switch (command) {
        case 3: { // RETRO_ENVIRONMENT_GET_CAN_DUPE
            if (data) *static_cast<bool*>(data) = true;
            ++g_probe->accepted_commands;
            return data != nullptr;
        }
        case 9: { // RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY
            if (data) *static_cast<const char**>(data) = g_probe->system_directory.c_str();
            ++g_probe->accepted_commands;
            return data != nullptr;
        }
        case 10: { // RETRO_ENVIRONMENT_SET_PIXEL_FORMAT
            if (!data) return false;
            const unsigned pixelFormat = *static_cast<const unsigned*>(data);
            // Libretro pixel formats: 0=0RGB1555, 1=XRGB8888, 2=RGB565.
            if (pixelFormat > 2) return false;
            ++g_probe->accepted_commands;
            return true;
        }
        case 27: { // RETRO_ENVIRONMENT_GET_LOG_INTERFACE
            if (!data) return false;
            auto* callback = static_cast<RetroLogCallback*>(data);
            callback->log = coreLog;
            ++g_probe->accepted_commands;
            return true;
        }
        case 31: { // RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY
            if (data) *static_cast<const char**>(data) = g_probe->save_directory.c_str();
            ++g_probe->accepted_commands;
            return data != nullptr;
        }
        case 51: { // RETRO_ENVIRONMENT_GET_INPUT_BITMASKS
            if (!data) return false;
            *static_cast<bool*>(data) = true;
            ++g_probe->accepted_commands;
            return true;
        }
        default:
            return false;
    }
}

void videoRefresh(const void*, unsigned, unsigned, std::size_t) {}
void audioSample(std::int16_t, std::int16_t) {}
std::size_t audioSampleBatch(const std::int16_t*, std::size_t frames) { return frames; }
void inputPoll() {}
std::int16_t inputState(unsigned, unsigned, unsigned, unsigned) { return 0; }

template <typename T>
T loadSymbol(void* handle, const char* name) {
    return reinterpret_cast<T>(dlsym(handle, name));
}

} // namespace

extern "C"
JNIEXPORT jstring JNICALL
Java_com_nascar_rumble_MainActivity_probeCore(
        JNIEnv* env, jobject, jstring nativeLibDir, jstring filesDir) {
    const char* nativeDirChars = env->GetStringUTFChars(nativeLibDir, nullptr);
    const char* filesDirChars = env->GetStringUTFChars(filesDir, nullptr);
    if (!nativeDirChars || !filesDirChars) {
        if (nativeDirChars) env->ReleaseStringUTFChars(nativeLibDir, nativeDirChars);
        if (filesDirChars) env->ReleaseStringUTFChars(filesDir, filesDirChars);
        return env->NewStringUTF("RUNTIME_PROBE_FAILED: unable to read app paths");
    }

    const std::string nativeDirPath(nativeDirChars);
    std::string corePath(nativeDirPath);
    ProbeContext context;
    context.system_directory = std::string(filesDirChars) + "/system";
    context.save_directory = std::string(filesDirChars) + "/saves";
    env->ReleaseStringUTFChars(nativeLibDir, nativeDirChars);
    env->ReleaseStringUTFChars(filesDir, filesDirChars);
    corePath += "/libpcsx_rearmed_libretro.so";

    // MainActivity first calls System.loadLibrary(), which asks Android's linker
    // to resolve the packaged ABI library. Load by SONAME here so this also works
    // when extractNativeLibs=false and the .so lives inside the APK rather than
    // as a standalone file under nativeLibraryDir.
    void* core = dlopen("libpcsx_rearmed_libretro.so", RTLD_NOW | RTLD_LOCAL);
    if (!core) {
        dlerror(); // clear any stale linker error
        core = dlopen(corePath.c_str(), RTLD_NOW | RTLD_LOCAL);
    }
    if (!core) {
        const char* error = dlerror();
        std::string message = "DLOPEN_FAILED: ";
        message += error ? error : "unknown loader error";
        message += "; nativeLibraryDir=";
        message += nativeDirPath;
        return env->NewStringUTF(message.c_str());
    }

    auto apiVersion = loadSymbol<unsigned (*)()>(core, "retro_api_version");
    auto setEnvironment = loadSymbol<void (*)(RetroEnvironment)>(core, "retro_set_environment");
    auto setVideo = loadSymbol<void (*)(RetroVideoRefresh)>(core, "retro_set_video_refresh");
    auto setAudio = loadSymbol<void (*)(RetroAudioSample)>(core, "retro_set_audio_sample");
    auto setAudioBatch = loadSymbol<void (*)(RetroAudioSampleBatch)>(core, "retro_set_audio_sample_batch");
    auto setInputPoll = loadSymbol<void (*)(RetroInputPoll)>(core, "retro_set_input_poll");
    auto setInputState = loadSymbol<void (*)(RetroInputState)>(core, "retro_set_input_state");
    auto init = loadSymbol<void (*)()>(core, "retro_init");
    auto deinit = loadSymbol<void (*)()>(core, "retro_deinit");
    auto getSystemInfo = loadSymbol<void (*)(RetroSystemInfo*)>(core, "retro_get_system_info");

    if (!apiVersion || !setEnvironment || !setVideo || !setAudio || !setAudioBatch ||
        !setInputPoll || !setInputState || !init || !deinit || !getSystemInfo) {
        dlclose(core);
        return env->NewStringUTF("RUNTIME_PROBE_FAILED: required libretro function missing");
    }

    const unsigned version = apiVersion();
    if (version != 1) {
        dlclose(core);
        return env->NewStringUTF(("RUNTIME_PROBE_FAILED: unsupported libretro API " +
                                  std::to_string(version)).c_str());
    }

    g_probe = &context;
    setEnvironment(environmentCallback);
    setVideo(videoRefresh);
    setAudio(audioSample);
    setAudioBatch(audioSampleBatch);
    setInputPoll(inputPoll);
    setInputState(inputState);

    bool initialized = false;
    std::string result;
    init();
    initialized = true;

    RetroSystemInfo info{};
    getSystemInfo(&info);

    // Copy core-owned strings before dlclose(), which invalidates their addresses.
    result = "RUNTIME_PROBE_OK: dlopen + libretro API ";
    result += std::to_string(version);
    result += "; retro_init/deinit OK; callbacks=";
    result += std::to_string(context.environment_calls);
    result += ", accepted=";
    result += std::to_string(context.accepted_commands);
    result += "; core=";
    result += info.library_name ? info.library_name : "unknown";
    result += " ";
    result += info.library_version ? info.library_version : "";
    result += "; extensions=";
    result += info.valid_extensions ? info.valid_extensions : "unknown";
    result += "; need_fullpath=";
    result += info.need_fullpath ? "true" : "false";
    result += "; block_extract=";
    result += info.block_extract ? "true" : "false";

    if (initialized) deinit();
    g_probe = nullptr;
    dlclose(core);

    __android_log_print(ANDROID_LOG_INFO, kTag, "%s", result.c_str());
    return env->NewStringUTF(result.c_str());
}
