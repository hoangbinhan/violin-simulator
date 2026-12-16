#pragma once

#include <cstring>  // memset, used by an Oboe header

#include <oboe/Oboe.h>

#include <atomic>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

#include "Synth.h"

namespace vs {

struct SeqEvent {
    int64_t frame;   // absolute frame (stream frame counter) when the event starts
    int kind;        // 0 = pluck, 1 = tick (must match SoundKind in Song.kt)
    float freq;
    float dur;
    float gain;
};

// Low-latency output stream plus the synth. Bow parameters are set from the sensor thread
// through atomics; the song is scheduled before it starts.
class AudioEngine : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    bool start();
    void stop();

    // Sensor thread.
    void setBow(float level) { mBowLevel.store(level, std::memory_order_relaxed); }
    void setPitch(float hz) { mPitch.store(hz, std::memory_order_relaxed); }
    void squeak() { mSqueakRequests.fetch_add(1, std::memory_order_relaxed); }
    // Any thread: plays a comic effect (FxType in Synth.h).
    void fx(int type) {
        if (type > 0 && type < FX_COUNT) mFxRequests[type].fetch_add(1, std::memory_order_relaxed);
    }

    // Schedules events at song time (seconds) and starts the song after delaySec.
    // Returns the absolute frame of song time 0.
    int64_t startSong(const std::vector<float>& times, const std::vector<int>& kinds,
                      const std::vector<float>& freqs, const std::vector<float>& durs,
                      const std::vector<float>& gains, float delaySec);
    void stopSong();

    // Queries (not the audio thread).
    bool getTimestamp(int64_t* frame, int64_t* nanos);
    int64_t framesRendered() const { return mFrameCounter.load(std::memory_order_acquire); }
    int32_t sampleRate() const { return mSampleRate.load(); }
    double latencyMillis();
    std::string info();
    int32_t restartCount() const { return mRestarts.load(); }
    int32_t xRunCount() const { return mXRuns.load(std::memory_order_relaxed); }
    int32_t deviceId();

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream* stream, void* audioData, int32_t numFrames) override;
    void onErrorAfterClose(oboe::AudioStream* stream, oboe::Result error) override;

private:
    bool openStream();
    std::string infoLocked();

    std::mutex mStreamLock;
    std::shared_ptr<oboe::AudioStream> mStream;
    std::atomic<int32_t> mSampleRate{48000};
    std::atomic<int64_t> mFrameCounter{0};
    std::atomic<int32_t> mRestarts{0};
    std::atomic<bool> mRunning{false};

    std::atomic<float> mBowLevel{0.f};
    std::atomic<float> mPitch{293.66f};
    std::atomic<int> mSqueakRequests{0};
    int mSqueakHandled = 0;
    std::atomic<int> mFxRequests[FX_COUNT] = {};
    int mFxHandled[FX_COUNT] = {};
    std::atomic<int32_t> mXRuns{0};

    // Raises the buffer one burst at a time when the phone can't keep up (glitches), starting
    // from two bursts. Created with each stream; used only on the audio thread.
    std::unique_ptr<oboe::LatencyTuner> mTuner;

    // Sequencer. The audio thread only try_locks; scheduling happens before playback.
    std::mutex mSeqLock;
    std::vector<SeqEvent> mEvents;
    size_t mNextEvent = 0;

    // Audio-thread state.
    ViolinVoice mViolin;
    SqueakVoice mSqueak;
    static constexpr int kPlucks = 24;
    static constexpr int kTicks = 6;
    PluckVoice mPlucks[kPlucks];
    TickVoice mTicks[kTicks];
    static constexpr int kFx = 4;
    FxVoice mFx[kFx];
    int mNextFx = 0;
    int mNextPluck = 0, mNextTick = 0;
    bool mVoicesReady = false;
};

}  // namespace vs
