// usb_pass.cpp
#include <jni.h>
#include <sys/resource.h>
#include <unistd.h>
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <condition_variable>
#include <memory>
#include <mutex>
#include <string>
#include <thread>
#include <vector>
#include <android/log.h>

#include "usb_io.h"

#define TAG "MyPlayerUsbPass"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)

using usbpass::Slot;
using usbpass::UsbIo;
using usbpass::kMaxPackets;

namespace {

constexpr int kPlanInts = 26;
constexpr int kSlots = 8;
constexpr int kCaptureSlots = 4;
constexpr uint32_t kUrbUs = 8000;

struct Plan {
    int control, streaming, alt, uac2, clock, selector, selectorPin;
    int endpoint, attributes, maxPacket, interval, rateControl;
    int feedback, feedbackMaxPacket;
    int rate, channels, subslot, bits;
    int sourceChannels;
    int implicitInterface, implicitAlt, implicitEndpoint, implicitMaxPacket, implicitInterval, implicitFrameBytes, implicitRateControl;
};

Plan planAt(const jint *v) {
    return Plan{v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11], v[12], v[13], v[14], v[15], v[16], v[17],
                v[18], v[19], v[20], v[21], v[22], v[23], v[24], v[25]};
}

class Stream {
public:
    std::unique_ptr<UsbIo> io;
    Plan plan{};
    int chosen = -1;
    bool highSpeed = true;
    uint32_t periodUs = 1000;
    uint32_t capturePeriodUs = 1000;
    int packetsPerUrb = 1;
    size_t frameBytes = 4;
    size_t sourceBytes = 4;
    std::vector<int> claimed;

    std::mutex lock;
    std::condition_variable changed;
    std::vector<uint8_t> ring;
    size_t ringStart = 0, ringSize = 0;
    uint64_t generation = 0;
    uint64_t played = 0;
    bool playing = false;
    bool closing = false;
    std::string error;

    std::vector<std::unique_ptr<Slot>> slots;
    double nominal = 0, pace = 0, remainder = 0;
    std::thread worker;

    explicit Stream(std::unique_ptr<UsbIo> io) : io(std::move(io)) {}

    bool claim(int iface) {
        for (int c : claimed) if (c == iface) return true;
        if (!io->claim(iface)) return false;
        claimed.push_back(iface);
        return true;
    }

    void giveBack() {
        for (auto it = claimed.rbegin(); it != claimed.rend(); ++it) io->release(*it);
        claimed.clear();
    }

    int control(uint8_t type, uint8_t request, uint16_t value, uint16_t index, void *data, uint16_t length) {
        return io->control(type, request, value, index, data, length);
    }

    bool setRate(const Plan &p) {
        if (p.uac2) {
            if (p.selector > 0 && p.selectorPin > 0) {
                uint8_t pin = static_cast<uint8_t>(p.selectorPin);
                control(0x21, 0x01, 0x0100, static_cast<uint16_t>((p.selector << 8) | p.control), &pin, 1);
            }
            uint16_t index = static_cast<uint16_t>((p.clock << 8) | p.control);
            uint32_t wanted = static_cast<uint32_t>(p.rate), now = 0;
            if (control(0xa1, 0x01, 0x0100, index, &now, 4) == 4 && now == wanted) return true;
            control(0x21, 0x01, 0x0100, index, &wanted, 4);
            now = 0;
            bool ok = control(0xa1, 0x01, 0x0100, index, &now, 4) == 4 && now == wanted;
            // Allow UAC2 PLL to settle before first audio packet so initial buffer has zero static
            if (ok) usleep(15000);
            return ok;
        }
        if (!p.rateControl) return true;
        return setEndpointRate(p.endpoint, p.rate);
    }

    bool setEndpointRate(int endpoint, int rate) {
        uint8_t wanted[3] = {static_cast<uint8_t>(rate), static_cast<uint8_t>(rate >> 8), static_cast<uint8_t>(rate >> 16)};
        uint8_t now[3] = {};
        control(0x22, 0x01, 0x0100, static_cast<uint16_t>(endpoint), wanted, 3);
        int read = control(0xa2, 0x81, 0x0100, static_cast<uint16_t>(endpoint), now, 3);
        bool ok = read != 3 || memcmp(now, wanted, 3) == 0;
        if (ok) usleep(15000);
        return ok;
    }

    bool implicit() const { return plan.implicitInterface >= 0 && plan.implicitEndpoint >= 0 && plan.implicitFrameBytes > 0; }

    bool configure(const Plan &p) {
        if (p.rate <= 0 || p.channels < 1 || p.subslot < 1 || p.maxPacket <= 0) return false;
        const int interval = std::clamp(p.interval, 1, 16);
        const uint32_t period = (highSpeed ? 125u : 1000u) << (interval - 1);
        if (period == 0) return false;
        double perPacket = static_cast<double>(p.rate) * period / 1e6;
        size_t bytes = static_cast<size_t>(p.channels) * static_cast<size_t>(p.subslot);
        if (bytes == 0 || (static_cast<size_t>(std::ceil(perPacket)) + 1) * bytes > static_cast<size_t>(p.maxPacket)) return false;
        if (p.sourceChannels < 1 || p.sourceChannels > p.channels) return false;
        bool follows = p.implicitInterface >= 0 && p.implicitEndpoint >= 0;
        if (!claim(p.control) || !claim(p.streaming)) return false;
        if (follows && !claim(p.implicitInterface)) return false;
        if (!io->setAlt(p.streaming, 0)) return false;
        if (follows) io->setAlt(p.implicitInterface, 0);
        if (p.uac2 && !setRate(p)) return false;
        if (!io->setAlt(p.streaming, p.alt)) return false;
        if (!p.uac2 && !setRate(p)) return false;
        if (follows) {
            if (!io->setAlt(p.implicitInterface, p.implicitAlt)) return false;
            if (!p.uac2 && p.implicitRateControl) setEndpointRate(p.implicitEndpoint, p.rate);
        }
        plan = p;
        plan.interval = interval;
        periodUs = period;
        const int impInterval = std::clamp(p.implicitInterval, 1, 16);
        capturePeriodUs = (highSpeed ? 125u : 1000u) << (impInterval - 1);
        if (capturePeriodUs == 0) capturePeriodUs = period;
        frameBytes = bytes;
        sourceBytes = static_cast<size_t>(p.sourceChannels) * static_cast<size_t>(p.subslot);
        nominal = perPacket;
        pace = perPacket;
        packetsPerUrb = static_cast<int>(std::min<uint32_t>(std::max<uint32_t>(kUrbUs / period, 1), kMaxPackets));
        return true;
    }

    size_t nextPacketFrames() {
        remainder += pace;
        double whole = std::floor(remainder);
        remainder -= whole;
        return static_cast<size_t>(whole);
    }

    void readFeedback(const uint8_t *data, int length) {
        double perFrame;
        if (length >= 4) {
            uint32_t v = data[0] | (data[1] << 8) | (data[2] << 16) | (static_cast<uint32_t>(data[3]) << 24);
            perFrame = v / 65536.0;
        } else if (length == 3) {
            uint32_t v = data[0] | (data[1] << 8) | (data[2] << 16);
            perFrame = v / 16384.0;
        } else {
            return;
        }
        double framesPerUnit = highSpeed ? perFrame * (periodUs / 125.0) : perFrame * (periodUs / 1000.0);
        for (double candidate : {framesPerUnit, framesPerUnit * 4.0, framesPerUnit / 4.0}) {
            if (std::fabs(candidate - nominal) <= nominal * 0.02) {
                pace = candidate;
                return;
            }
        }
    }

    void readCapture(const Slot &slot) {
        if (!slot.ok || slot.packets <= 0 || plan.implicitFrameBytes <= 0 || capturePeriodUs == 0) return;
        size_t bytes = 0;
        for (int i = 0; i < slot.packets; ++i) bytes += slot.actual[i];
        if (bytes == 0) return;
        double perCapture = static_cast<double>(bytes) / plan.implicitFrameBytes / slot.packets;
        double perOut = perCapture * periodUs / capturePeriodUs;
        if (std::fabs(perOut - nominal) > nominal * 0.02) return;
        pace += (perOut - pace) * 0.1;
    }

    void fill(Slot *slot) {
        size_t total = 0;
        for (int i = 0; i < packetsPerUrb; ++i) {
            size_t frames = nextPacketFrames();
            slot->lengths[i] = static_cast<unsigned>(std::min(frames * frameBytes, static_cast<size_t>(plan.maxPacket) / frameBytes * frameBytes));
            total += slot->lengths[i];
        }
        size_t music = 0;
        {
            std::lock_guard<std::mutex> guard(lock);
            if (playing) {
                music = std::min(total, ringSize) / frameBytes * frameBytes;
                size_t first = std::min(music, ring.size() - ringStart);
                memcpy(slot->bytes.data(), ring.data() + ringStart, first);
                memcpy(slot->bytes.data() + first, ring.data(), music - first);
                ringStart = (ringStart + music) % ring.size();
                ringSize -= music;
            }
            slot->generation = generation;
            changed.notify_all();
        }
        memset(slot->bytes.data() + music, 0, total - music);
        slot->musicFrames = music / frameBytes;
    }

    void prime(Slot *slot) {
        if (slot->kind == Slot::Kind::Out) {
            fill(slot);
            return;
        }
        for (int i = 0; i < slot->packets; ++i) slot->lengths[i] = static_cast<unsigned>(slot->bytes.size() / slot->packets);
    }

    void fail(const std::string &why) {
        std::lock_guard<std::mutex> guard(lock);
        if (error.empty()) error = why;
        playing = false;
        changed.notify_all();
    }

    Slot *add(Slot::Kind kind, int endpoint, int packets, size_t packetBytes) {
        auto slot = std::make_unique<Slot>(kind, endpoint, packets, packetBytes);
        if (!io->attach(slot.get())) return nullptr;
        slots.push_back(std::move(slot));
        return slots.back().get();
    }

    void run() {
        if (setpriority(PRIO_PROCESS, 0, -19) != 0) setpriority(PRIO_PROCESS, 0, -16);
        if (implicit()) {
            for (int i = 0; i < kCaptureSlots; ++i) {
                add(Slot::Kind::Capture, plan.implicitEndpoint, packetsPerUrb, static_cast<size_t>(plan.implicitMaxPacket));
            }
        }
        if (plan.feedback >= 0 && plan.feedbackMaxPacket > 0) {
            add(Slot::Kind::Feedback, plan.feedback, 1, static_cast<size_t>(plan.feedbackMaxPacket));
        }
        for (int i = 0; i < kSlots; ++i) add(Slot::Kind::Out, plan.endpoint, packetsPerUrb, static_cast<size_t>(plan.maxPacket));
        for (auto &s : slots) {
            prime(s.get());
            if (!io->submit(s.get()) && s->kind == Slot::Kind::Out) {
                fail("the dac refused the stream");
                break;
            }
        }
        while (true) {
            {
                std::lock_guard<std::mutex> guard(lock);
                if (closing || !error.empty()) break;
            }
            bool gone = false;
            Slot *done = io->reap(50, &gone);
            if (gone) {
                fail("the dac was unplugged");
                break;
            }
            if (done == nullptr) continue;
            if (done->kind == Slot::Kind::Feedback) {
                if (done->ok) readFeedback(done->bytes.data(), static_cast<int>(done->actual[0]));
                prime(done);
                io->submit(done);
                continue;
            }
            if (done->kind == Slot::Kind::Capture) {
                readCapture(*done);
                prime(done);
                io->submit(done);
                continue;
            }
            {
                std::lock_guard<std::mutex> guard(lock);
                if (done->generation == generation) played += done->musicFrames;
                changed.notify_all();
                if (closing) continue;
            }
            fill(done);
            if (!io->submit(done)) {
                fail("the dac stopped taking packets");
                break;
            }
        }
        for (auto &s : slots) if (s->inFlight) io->cancel(s.get());
        for (int tries = 0; tries < 200; ++tries) {
            bool any = false;
            for (auto &s : slots) any |= s->inFlight;
            if (!any) break;
            bool gone = false;
            io->reap(5, &gone);
        }
        for (auto &s : slots) {
            if (!s->inFlight) io->detach(s.get());
        }
    }

    void close() {
        {
            std::lock_guard<std::mutex> guard(lock);
            closing = true;
            changed.notify_all();
        }
        if (worker.joinable()) worker.join();
        if (plan.alt > 0) io->setAlt(plan.streaming, 0);
        if (implicit()) io->setAlt(plan.implicitInterface, 0);
        giveBack();
    }
};

void throwState(JNIEnv *env, const char *message) {
    jclass cls = env->FindClass("java/lang/IllegalStateException");
    if (cls != nullptr) env->ThrowNew(cls, message);
}

Stream *streamOf(jlong handle) { return handle == 0 ? nullptr : reinterpret_cast<Stream *>(handle); }

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_myplayer_app_playback_usb_UsbPassNative_usbOpen(JNIEnv *env, jobject, jint fd, jintArray plans, jint bcdUsb) {
    if (plans == nullptr) {
        throwState(env, "no way to stream to this dac");
        return 0;
    }
    jsize count = env->GetArrayLength(plans);
    if (count <= 0 || count % kPlanInts != 0) {
        throwState(env, "no way to stream to this dac");
        return 0;
    }
    std::vector<jint> values(static_cast<size_t>(count));
    env->GetIntArrayRegion(plans, 0, count, values.data());
    std::unique_ptr<UsbIo> io = usbpass::openUsbfs(fd);
    if (!io) {
        throwState(env, "cannot open usb device");
        return 0;
    }
    auto *stream = new Stream(std::move(io));
    stream->highSpeed = stream->io->highSpeed(bcdUsb);
    for (int i = 0; i < count / kPlanInts; ++i) {
        Plan p = planAt(values.data() + i * kPlanInts);
        if (stream->configure(p)) {
            stream->chosen = i;
            break;
        }
        LOGI("plan %d (%d Hz, %d-bit in %d bytes, %d of %d ch, clk %d) refused", i, p.rate, p.bits, p.subslot, p.sourceChannels, p.channels, p.clock);
    }
    if (stream->chosen < 0) {
        stream->giveBack();
        delete stream;
        throwState(env, "the dac wouldn't run at this song's rate");
        return 0;
    }
    size_t ringBytes = std::max<size_t>(static_cast<size_t>(stream->plan.rate), 4096) * stream->frameBytes;
    stream->ring.resize(ringBytes);
    stream->worker = std::thread([stream] { stream->run(); });
    return reinterpret_cast<jlong>(stream);
}

JNIEXPORT jint JNICALL
Java_com_myplayer_app_playback_usb_UsbPassNative_usbChosen(JNIEnv *, jobject, jlong handle) {
    Stream *s = streamOf(handle);
    return s ? s->chosen : -1;
}

JNIEXPORT jint JNICALL
Java_com_myplayer_app_playback_usb_UsbPassNative_usbCapacity(JNIEnv *, jobject, jlong handle) {
    Stream *s = streamOf(handle);
    if (!s || s->frameBytes == 0) return 0;
    return static_cast<jint>(s->ring.size() / s->frameBytes);
}

JNIEXPORT jint JNICALL
Java_com_myplayer_app_playback_usb_UsbPassNative_usbWrite(JNIEnv *env, jobject, jlong handle, jobject buffer, jint offset, jint length) {
    Stream *s = streamOf(handle);
    if (!s) {
        throwState(env, "invalid usb handle");
        return 0;
    }
    if (!buffer || offset < 0 || length < 0) {
        throwState(env, "invalid buffer arguments");
        return 0;
    }
    auto *data = static_cast<uint8_t *>(env->GetDirectBufferAddress(buffer));
    jlong cap = env->GetDirectBufferCapacity(buffer);
    if (!data || cap < 0 || static_cast<jlong>(offset) + static_cast<jlong>(length) > cap) {
        throwState(env, "not a direct buffer or out of bounds");
        return 0;
    }
    std::lock_guard<std::mutex> guard(s->lock);
    if (!s->error.empty()) {
        throwState(env, s->error.c_str());
        return 0;
    }
    if (s->ring.empty() || s->frameBytes == 0 || s->sourceBytes == 0) return 0;
    const uint8_t *in = data + offset;
    size_t roomFrames = (s->ring.size() - s->ringSize) / s->frameBytes;
    size_t frames = std::min(static_cast<size_t>(length) / s->sourceBytes, roomFrames);
    size_t end = (s->ringStart + s->ringSize) % s->ring.size();
    if (s->sourceBytes == s->frameBytes) {
        size_t take = frames * s->frameBytes;
        size_t first = std::min(take, s->ring.size() - end);
        memcpy(s->ring.data() + end, in, first);
        memcpy(s->ring.data(), in + first, take - first);
    } else {
        for (size_t f = 0; f < frames; ++f) {
            memcpy(s->ring.data() + end, in + f * s->sourceBytes, s->sourceBytes);
            memset(s->ring.data() + end + s->sourceBytes, 0, s->frameBytes - s->sourceBytes);
            end = (end + s->frameBytes) % s->ring.size();
        }
    }
    s->ringSize += frames * s->frameBytes;
    return static_cast<jint>(frames * s->sourceBytes);
}

JNIEXPORT void JNICALL
Java_com_myplayer_app_playback_usb_UsbPassNative_usbPlay(JNIEnv *env, jobject, jlong handle, jboolean playing) {
    Stream *s = streamOf(handle);
    if (!s) {
        throwState(env, "invalid usb handle");
        return;
    }
    std::lock_guard<std::mutex> guard(s->lock);
    if (!s->error.empty()) {
        throwState(env, s->error.c_str());
        return;
    }
    s->playing = playing;
}

JNIEXPORT void JNICALL
Java_com_myplayer_app_playback_usb_UsbPassNative_usbFlush(JNIEnv *, jobject, jlong handle) {
    Stream *s = streamOf(handle);
    if (!s) return;
    std::lock_guard<std::mutex> guard(s->lock);
    s->playing = false;
    s->ringStart = 0;
    s->ringSize = 0;
    s->played = 0;
    s->pace = s->nominal;
    s->remainder = 0;
    s->generation++;
}

JNIEXPORT jlong JNICALL
Java_com_myplayer_app_playback_usb_UsbPassNative_usbPlayed(JNIEnv *env, jobject, jlong handle) {
    Stream *s = streamOf(handle);
    if (!s) {
        throwState(env, "invalid usb handle");
        return 0;
    }
    std::lock_guard<std::mutex> guard(s->lock);
    if (!s->error.empty()) {
        throwState(env, s->error.c_str());
        return 0;
    }
    return static_cast<jlong>(s->played);
}

JNIEXPORT jint JNICALL
Java_com_myplayer_app_playback_usb_UsbPassNative_usbControl(JNIEnv *env, jobject, jlong handle, jint type, jint request, jint value, jint index, jbyteArray data) {
    Stream *s = streamOf(handle);
    if (!s || !data) return -1;
    jsize length = env->GetArrayLength(data);
    if (length < 0) return -1;
    std::vector<uint8_t> bytes(static_cast<size_t>(length));
    if (length > 0) env->GetByteArrayRegion(data, 0, length, reinterpret_cast<jbyte *>(bytes.data()));
    int result = s->control(static_cast<uint8_t>(type), static_cast<uint8_t>(request), static_cast<uint16_t>(value),
                            static_cast<uint16_t>(index), bytes.data(), static_cast<uint16_t>(length));
    if (result > 0 && (type & 0x80) && length > 0) {
        env->SetByteArrayRegion(data, 0, std::min<jsize>(result, length), reinterpret_cast<const jbyte *>(bytes.data()));
    }
    return result;
}

JNIEXPORT void JNICALL
Java_com_myplayer_app_playback_usb_UsbPassNative_usbClose(JNIEnv *, jobject, jlong handle) {
    Stream *s = streamOf(handle);
    if (!s) return;
    s->close();
    delete s;
}

}  // extern "C"
