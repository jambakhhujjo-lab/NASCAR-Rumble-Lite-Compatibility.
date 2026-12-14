#include <jni.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <dlfcn.h>
#include <cstddef>
#include <cstdint>
#include <cstdarg>
#include <cstdio>
#include <cstring>
#include <string>
#include <mutex>
#include <atomic>
#include <thread>
#include <chrono>
#include <vector>
#include <fstream>
#include <algorithm>
#include <sys/stat.h>

namespace {
using EnvFn = bool (*)(unsigned, void*);
using VideoFn = void (*)(const void*, unsigned, unsigned, std::size_t);
using AudioFn = void (*)(std::int16_t, std::int16_t);
using AudioBatchFn = std::size_t (*)(const std::int16_t*, std::size_t);
using InputPollFn = void (*)();
using InputStateFn = std::int16_t (*)(unsigned, unsigned, unsigned, unsigned);
struct GameInfo { const char* path; const void* data; std::size_t size; const char* meta; };
struct LogCallback { void (*log)(int, const char*, ...); };
struct Geometry { unsigned baseWidth, baseHeight, maxWidth, maxHeight; float aspectRatio; };
struct Timing { double fps, sampleRate; };
struct SystemAvInfo { Geometry geometry; Timing timing; };

struct Session {
    void* handle = nullptr;
    std::string systemDir, saveDir;
    bool initialized = false, loaded = false;
    unsigned envCalls = 0, pixelFormat = 2;
    unsigned width = 0, height = 0;
    double fps = 60.0, sampleRate = 44100.0;
    using VoidFn = void (*)();
    VoidFn deinit = nullptr, run = nullptr;
    void (*unloadGame)() = nullptr;
    bool (*loadGame)(const GameInfo*) = nullptr;
    void (*setController)(unsigned, unsigned) = nullptr;
    void (*getAvInfo)(SystemAvInfo*) = nullptr;
    std::size_t (*serializeSize)() = nullptr;
    bool (*serialize)(void*, std::size_t) = nullptr;
    bool (*unserialize)(const void*, std::size_t) = nullptr;
};
Session g;
std::mutex gSessionMutex, gWindowMutex, gAudioMutex;
std::atomic<std::uint16_t> gJoypadMask{0};
std::atomic<bool> gRunning{false};
std::thread gLoopThread;
ANativeWindow* gWindow = nullptr;
std::vector<std::int16_t> gAudioRing(44100 * 2 * 2);
std::size_t gAudioRead = 0, gAudioWrite = 0, gAudioCount = 0;

void logCore(int, const char* fmt, ...) {
    if (!fmt) return;
    char buffer[1024]; va_list args; va_start(args, fmt);
    vsnprintf(buffer, sizeof(buffer), fmt, args); va_end(args);
    __android_log_print(ANDROID_LOG_INFO, "NASCAR-RUMBLE", "PCSX: %s", buffer);
}
bool environment(unsigned cmd, void* data) {
    ++g.envCalls;
    switch (cmd) {
        case 3: if (!data) return false; *static_cast<bool*>(data)=true; return true;
        case 9: if (!data) return false; *static_cast<const char**>(data)=g.systemDir.c_str(); return true;
        case 10:
            if (!data) return false;
            g.pixelFormat=*static_cast<unsigned*>(data);
            return g.pixelFormat <= 2;
        case 27: if (!data) return false; static_cast<LogCallback*>(data)->log=logCore; return true;
        case 31: if (!data) return false; *static_cast<const char**>(data)=g.saveDir.c_str(); return true;
        case 51: if (!data) return false; *static_cast<bool*>(data)=true; return true;
        case 17: if (!data) return false; *static_cast<bool*>(data)=false; return true;
        default: return false;
    }
}
void video(const void* data, unsigned w, unsigned h, std::size_t pitch) {
    if (!data || !w || !h) return;
    g.width=w; g.height=h;
    std::lock_guard<std::mutex> lock(gWindowMutex);
    if (!gWindow) return;
    ANativeWindow_setBuffersGeometry(gWindow, static_cast<int>(w), static_cast<int>(h), WINDOW_FORMAT_RGBA_8888);
    ANativeWindow_Buffer buffer{};
    if (ANativeWindow_lock(gWindow, &buffer, nullptr) != 0) return;
    const auto* src=static_cast<const std::uint8_t*>(data);
    for (unsigned y=0; y<h && y<static_cast<unsigned>(buffer.height); ++y) {
        auto* dst=reinterpret_cast<std::uint32_t*>(static_cast<std::uint8_t*>(buffer.bits)+y*buffer.stride*4);
        const auto* row=src+y*pitch;
        for (unsigned x=0; x<w && x<static_cast<unsigned>(buffer.width); ++x) {
            std::uint8_t r=0,gc=0,b=0;
            if (g.pixelFormat==2) {
                std::uint16_t px; std::memcpy(&px,row+x*2,2);
                r=static_cast<std::uint8_t>(((px>>11)&31)*255/31);
                gc=static_cast<std::uint8_t>(((px>>5)&63)*255/63);
                b=static_cast<std::uint8_t>((px&31)*255/31);
            } else if (g.pixelFormat==1) {
                std::uint32_t px; std::memcpy(&px,row+x*4,4);
                r=(px>>16)&255; gc=(px>>8)&255; b=px&255;
            } else {
                std::uint16_t px; std::memcpy(&px,row+x*2,2);
                r=static_cast<std::uint8_t>(((px>>10)&31)*255/31);
                gc=static_cast<std::uint8_t>(((px>>5)&31)*255/31);
                b=static_cast<std::uint8_t>((px&31)*255/31);
            }
            dst[x]=0xFF000000u|(static_cast<std::uint32_t>(b)<<16)|(static_cast<std::uint32_t>(gc)<<8)|r;
        }
    }
    ANativeWindow_unlockAndPost(gWindow);
}
void audio(std::int16_t left, std::int16_t right) {
    const std::int16_t pair[2]={left,right};
    std::lock_guard<std::mutex> lock(gAudioMutex);
    if (gAudioCount+2>gAudioRing.size()) { gAudioRead=(gAudioRead+2)%gAudioRing.size(); gAudioCount-=2; }
    gAudioRing[gAudioWrite]=pair[0]; gAudioWrite=(gAudioWrite+1)%gAudioRing.size();
    gAudioRing[gAudioWrite]=pair[1]; gAudioWrite=(gAudioWrite+1)%gAudioRing.size(); gAudioCount+=2;
}
std::size_t audioBatch(const std::int16_t* data, std::size_t frames) {
    if (!data || gAudioRing.size() < 2) return 0;
    std::lock_guard<std::mutex> lock(gAudioMutex);

    // The ring stores interleaved stereo samples. Keep read/write/count aligned
    // to complete L/R frames so the consumer can never lose channel alignment.
    const std::size_t capacityFrames = gAudioRing.size() / 2;
    if (frames > capacityFrames) {
        data += (frames - capacityFrames) * 2;
        frames = capacityFrames;
    }

    for (std::size_t frame = 0; frame < frames; ++frame) {
        if (gAudioCount + 2 > gAudioRing.size()) {
            gAudioRead = (gAudioRead + 2) % gAudioRing.size();
            gAudioCount -= 2;
        }

        gAudioRing[gAudioWrite] = data[frame * 2];
        gAudioWrite = (gAudioWrite + 1) % gAudioRing.size();
        gAudioRing[gAudioWrite] = data[frame * 2 + 1];
        gAudioWrite = (gAudioWrite + 1) % gAudioRing.size();
        gAudioCount += 2;
    }
    return frames;
}
void pollInput() {}
std::int16_t inputState(unsigned port,unsigned device,unsigned index,unsigned id) {
    if(port!=0||device!=1||index!=0)return 0;
    const std::uint16_t mask=gJoypadMask.load(std::memory_order_relaxed);
    if(id==256)return static_cast<std::int16_t>(mask);
    if(id>=16)return 0;
    return (mask&(static_cast<std::uint16_t>(1u)<<id))?1:0;
}
unsigned buttonId(const std::string& k) {
    if(k=="B")return 0;if(k=="Y")return 1;if(k=="SELECT")return 2;if(k=="START")return 3;
    if(k=="UP")return 4;if(k=="DOWN")return 5;if(k=="LEFT")return 6;if(k=="RIGHT")return 7;
    if(k=="A")return 8;if(k=="X")return 9;if(k=="L1")return 10;if(k=="R1")return 11;if(k=="L2")return 12;if(k=="R2")return 13;return 16;
}
template<class T>T sym(const char* n){return reinterpret_cast<T>(dlsym(g.handle,n));}
std::string toStdString(JNIEnv* e,jstring v){const char* c=e->GetStringUTFChars(v,nullptr);if(!c)return {};std::string s(c);e->ReleaseStringUTFChars(v,c);return s;}
void clearAudio(){std::lock_guard<std::mutex> l(gAudioMutex);gAudioRead=gAudioWrite=gAudioCount=0;}
void closeSession(){
    if(g.loaded&&g.unloadGame)g.unloadGame();g.loaded=false;
    if(g.initialized&&g.deinit)g.deinit();g.initialized=false;
    if(g.handle)dlclose(g.handle);g=Session{};gJoypadMask.store(0);clearAudio();
}
void loopFrames(){
    auto next=std::chrono::steady_clock::now();
    while(gRunning.load()){
        double fps=60.0;
        {
            std::lock_guard<std::mutex> lock(gSessionMutex);
            if(!g.loaded||!g.run)break;
            g.run(); fps=(g.fps>1.0&&g.fps<240.0)?g.fps:60.0;
        }
        next+=std::chrono::microseconds(static_cast<long long>(1000000.0/fps));
        const auto now=std::chrono::steady_clock::now();
        if(next>now)std::this_thread::sleep_until(next);
        else if(now-next>std::chrono::milliseconds(100))next=now;
    }
    gRunning.store(false);
}
void stopLoop(){
    gRunning.store(false);
    if(gLoopThread.joinable()&&gLoopThread.get_id()!=std::this_thread::get_id())gLoopThread.join();
}
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_nascar_rumble_MainActivity_nativeLoadGame(JNIEnv* env,jobject,jstring gamePath,jstring filesDir){
    stopLoop();
    std::lock_guard<std::mutex> lock(gSessionMutex);closeSession();
    const std::string path=toStdString(env,gamePath),base=toStdString(env,filesDir);
    if(path.empty()||base.empty())return env->NewStringUTF("LOAD_FAILED: invalid game path");
    struct stat st{};if(stat(path.c_str(),&st)!=0||!S_ISREG(st.st_mode)||st.st_size<=0)return env->NewStringUTF("LOAD_FAILED: game image is missing or empty");
    g.systemDir=base+"/system";g.saveDir=base+"/saves";
    g.handle=dlopen("libpcsx_rearmed_libretro.so",RTLD_NOW|RTLD_LOCAL);
    if(!g.handle){const char* e=dlerror();std::string m="LOAD_FAILED: core dlopen: ";m+=e?e:"unknown";return env->NewStringUTF(m.c_str());}
    auto api=sym<unsigned(*)()>("retro_api_version");auto setEnv=sym<void(*)(EnvFn)>("retro_set_environment");
    auto setVideo=sym<void(*)(VideoFn)>("retro_set_video_refresh");auto setAudio=sym<void(*)(AudioFn)>("retro_set_audio_sample");
    auto setBatch=sym<void(*)(AudioBatchFn)>("retro_set_audio_sample_batch");auto setPoll=sym<void(*)(InputPollFn)>("retro_set_input_poll");
    auto setInput=sym<void(*)(InputStateFn)>("retro_set_input_state");auto init=sym<Session::VoidFn>("retro_init");
    g.deinit=sym<Session::VoidFn>("retro_deinit");g.loadGame=sym<bool(*)(const GameInfo*)>("retro_load_game");
    g.unloadGame=sym<void(*)()>("retro_unload_game");g.run=sym<Session::VoidFn>("retro_run");
    g.setController=sym<void(*)(unsigned,unsigned)>("retro_set_controller_port_device");
    g.getAvInfo=sym<void(*)(SystemAvInfo*)>("retro_get_system_av_info");
    g.serializeSize=sym<std::size_t(*)()>("retro_serialize_size");
    g.serialize=sym<bool(*)(void*,std::size_t)>("retro_serialize");
    g.unserialize=sym<bool(*)(const void*,std::size_t)>("retro_unserialize");
    if(!api||api()!=1||!setEnv||!setVideo||!setAudio||!setBatch||!setPoll||!setInput||!init||!g.deinit||!g.loadGame||!g.unloadGame||!g.run){closeSession();return env->NewStringUTF("LOAD_FAILED: core missing required libretro API functions");}
    setEnv(environment);setVideo(video);setAudio(audio);setBatch(audioBatch);setPoll(pollInput);setInput(inputState);
    init();g.initialized=true;if(g.setController)g.setController(0,1);
    GameInfo info{path.c_str(),nullptr,static_cast<std::size_t>(st.st_size),nullptr};
    if(!g.loadGame(&info)){closeSession();return env->NewStringUTF("LOAD_FAILED: PCSX-ReARMed rejected image. Check format, disc files and BIOS.");}
    g.loaded=true;
    if(g.getAvInfo){SystemAvInfo av{};g.getAvInfo(&av);g.fps=av.timing.fps;g.sampleRate=av.timing.sampleRate;
        if(av.geometry.baseWidth)g.width=av.geometry.baseWidth;if(av.geometry.baseHeight)g.height=av.geometry.baseHeight;}
    const std::string msg="CORE_GAME_LOAD_OK: disc loaded; "+std::to_string(g.width)+"x"+std::to_string(g.height)+
        ", "+std::to_string(g.fps)+" FPS, "+std::to_string(g.sampleRate)+" Hz. Waiting for gameplay surface.";
    return env->NewStringUTF(msg.c_str());
}
extern "C" JNIEXPORT void JNICALL
Java_com_nascar_rumble_MainActivity_nativeSetSurface(JNIEnv* env,jobject,jobject surface){
    ANativeWindow* next=surface?ANativeWindow_fromSurface(env,surface):nullptr;
    std::lock_guard<std::mutex> lock(gWindowMutex);
    if(gWindow)ANativeWindow_release(gWindow);gWindow=next;
}
extern "C" JNIEXPORT void JNICALL
Java_com_nascar_rumble_MainActivity_nativeStartLoop(JNIEnv*,jobject){
    {
        std::lock_guard<std::mutex> lock(gSessionMutex);
        if(!g.loaded||!g.run)return;
    }
    if(gRunning.exchange(true))return;
    if(gLoopThread.joinable())gLoopThread.join();
    gLoopThread=std::thread(loopFrames);
}
extern "C" JNIEXPORT void JNICALL
Java_com_nascar_rumble_MainActivity_nativeStopLoop(JNIEnv*,jobject){stopLoop();}
extern "C" JNIEXPORT jint JNICALL
Java_com_nascar_rumble_MainActivity_nativeGetAudioSampleRate(JNIEnv*,jobject){
    std::lock_guard<std::mutex> lock(gSessionMutex);return static_cast<jint>(g.sampleRate>8000&&g.sampleRate<192000?g.sampleRate:44100);
}
extern "C" JNIEXPORT jint JNICALL
Java_com_nascar_rumble_MainActivity_nativePullAudio(JNIEnv* env,jobject,jshortArray output,jint maxFrames){
    if(!output||maxFrames<=0)return 0;
    const jsize len=env->GetArrayLength(output);
    const jsize sampleCount=static_cast<jsize>(
        std::min<std::int64_t>(len,static_cast<std::int64_t>(maxFrames)*2));
    const jsize stereoSamples=sampleCount-(sampleCount%2);
    if(stereoSamples<=0)return 0;

    // Fill the caller's reusable PCM array directly. Avoid constructing a
    // temporary std::vector on every audio pull (roughly 86 pulls/second
    // with the current 1024-sample Kotlin buffer at 44.1 kHz).
    jshort* outputSamples=env->GetShortArrayElements(output,nullptr);
    if(!outputSamples)return 0;
    std::fill_n(outputSamples,stereoSamples,static_cast<jshort>(0));

    int copied=0;
    {
        std::lock_guard<std::mutex> lock(gAudioMutex);
        copied=std::min<int>(stereoSamples,static_cast<int>(gAudioCount));
        copied-=copied%2;
        for(int i=0;i<copied;++i){
            outputSamples[i]=gAudioRing[gAudioRead];
            gAudioRead=(gAudioRead+1)%gAudioRing.size();
        }
        gAudioCount-=static_cast<std::size_t>(copied);
    }
    env->ReleaseShortArrayElements(output,outputSamples,0);
    return copied/2;
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_nascar_rumble_MainActivity_nativeSaveState(JNIEnv* env,jobject,jstring statePath){
    const std::string path=toStdString(env,statePath);
    if(path.empty())return env->NewStringUTF("SAVE_STATE_FAILED: empty path");
    std::lock_guard<std::mutex> lock(gSessionMutex);
    if(!g.loaded||!g.serializeSize||!g.serialize)return env->NewStringUTF("SAVE_STATE_UNAVAILABLE: core does not expose serialization");
    const std::size_t size=g.serializeSize();
    if(size==0||size>128u*1024u*1024u)return env->NewStringUTF("SAVE_STATE_FAILED: invalid state size");
    std::vector<std::uint8_t> data(size);
    if(!g.serialize(data.data(),data.size()))return env->NewStringUTF("SAVE_STATE_FAILED: core serialization failed");
    const std::string temp=path+".tmp";
    {
        std::ofstream out(temp,std::ios::binary|std::ios::trunc);
        if(!out)return env->NewStringUTF("SAVE_STATE_FAILED: cannot create temporary file");
        out.write(reinterpret_cast<const char*>(data.data()),static_cast<std::streamsize>(data.size()));
        out.close();
        if(!out){std::remove(temp.c_str());return env->NewStringUTF("SAVE_STATE_FAILED: write failed");}
    }
    if(std::rename(temp.c_str(),path.c_str())!=0){std::remove(temp.c_str());return env->NewStringUTF("SAVE_STATE_FAILED: atomic rename failed");}
    return env->NewStringUTF("SAVE_STATE_SAVED");
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_nascar_rumble_MainActivity_nativeLoadState(JNIEnv* env,jobject,jstring statePath){
    const std::string path=toStdString(env,statePath);
    if(path.empty())return env->NewStringUTF("SAVE_STATE_FAILED: empty path");
    std::lock_guard<std::mutex> lock(gSessionMutex);
    if(!g.loaded||!g.serializeSize||!g.unserialize)return env->NewStringUTF("SAVE_STATE_UNAVAILABLE: core does not expose unserialization");
    std::ifstream in(path,std::ios::binary|std::ios::ate);
    if(!in)return env->NewStringUTF("NO_SAVE_STATE");
    const auto end=in.tellg();
    const std::size_t expected=g.serializeSize();
    if(end<=0||static_cast<std::uint64_t>(end)>128u*1024u*1024u||static_cast<std::size_t>(end)!=expected)
        return env->NewStringUTF("SAVE_STATE_IGNORED: state size does not match current core");
    std::vector<std::uint8_t> data(expected);
    in.seekg(0,std::ios::beg);
    in.read(reinterpret_cast<char*>(data.data()),static_cast<std::streamsize>(data.size()));
    if(!in||!g.unserialize(data.data(),data.size()))return env->NewStringUTF("SAVE_STATE_FAILED: core rejected saved state");
    return env->NewStringUTF("SAVE_STATE_RESTORED");
}
extern "C" JNIEXPORT void JNICALL
Java_com_nascar_rumble_MainActivity_nativeUnloadGame(JNIEnv*,jobject){
    stopLoop();std::lock_guard<std::mutex> lock(gSessionMutex);closeSession();
    std::lock_guard<std::mutex> wl(gWindowMutex);if(gWindow){ANativeWindow_release(gWindow);gWindow=nullptr;}
}
extern "C" JNIEXPORT void JNICALL
Java_com_nascar_rumble_MainActivity_nativeSetButton(JNIEnv* env,jobject,jstring key,jboolean pressed){
    const unsigned id=buttonId(toStdString(env,key));if(id>=16)return;
    const std::uint16_t bit=static_cast<std::uint16_t>(1u<<id);
    if(pressed==JNI_TRUE)gJoypadMask.fetch_or(bit);else gJoypadMask.fetch_and(static_cast<std::uint16_t>(~bit));
}
