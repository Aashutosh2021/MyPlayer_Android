// usb_io.h
#pragma once

#include <cstdint>
#include <memory>
#include <vector>

namespace usbpass {

constexpr int kMaxPackets = 64;

struct Slot {
    enum class Kind { Out, Feedback, Capture };

    Slot(Kind kind, int endpoint, int packets, size_t packetBytes)
        : kind(kind), endpoint(endpoint), packets(packets), bytes(static_cast<size_t>(packets) * packetBytes) {}

    Kind kind;
    int endpoint;
    int packets;
    std::vector<uint8_t> bytes;
    unsigned lengths[kMaxPackets] = {};
    unsigned actual[kMaxPackets] = {};
    bool ok = false;
    bool gone = false;
    bool inFlight = false;
    uint64_t musicFrames = 0;
    uint64_t generation = 0;
    void *native = nullptr;
    void *owner = nullptr;
};

class UsbIo {
public:
    virtual ~UsbIo() = default;

    virtual bool highSpeed(int bcdUsb) = 0;
    virtual bool claim(int iface) = 0;
    virtual void release(int iface) = 0;
    virtual bool setAlt(int iface, int alt) = 0;
    virtual int control(uint8_t type, uint8_t request, uint16_t value, uint16_t index, void *data, uint16_t length) = 0;
    virtual bool attach(Slot *slot) = 0;
    virtual void detach(Slot *slot) = 0;
    virtual bool submit(Slot *slot) = 0;
    virtual Slot *reap(int ms, bool *gone) = 0;
    virtual void cancel(Slot *slot) = 0;
};

std::unique_ptr<UsbIo> openUsbfs(int fd);

}  // namespace usbpass
