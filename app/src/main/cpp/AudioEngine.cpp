#include "AudioEngine.h"

#include <android/log.h>

#include <algorithm>
#include <cstdio>
#include <ctime>

#define LOG_TAG "ViolinAudio"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace vs {

bool AudioEngine::openStream() {
    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Exclusive)
        ->setFormat(oboe::AudioFormat::Float)
        ->setChannelCount(oboe::ChannelCount::Stereo)
        ->setUsage(oboe::Usage::Game)
        ->setContentType(oboe::ContentType::Music)
        ->setDataCallback(this)
        ->setErrorCallback(this);
    oboe::Result r = builder.openStream(mStream);
    if (r != oboe::Result::OK) {
        LOGE("openStream failed: %s", oboe::convertToText(r));
        mStream.reset();
        return false;
    }
    mSampleRate.store(mStream->getSampleRate());
    // Start at two bursts (the usual sweet spot) and let the tuner grow the buffer on glitches,
    // up to eight bursts, so slower phones trade a little latency for clean sound.
    mStream->setBufferSizeInFrames(mStream->getFramesPerBurst() * 2);
    mTuner = std::make_unique<oboe::LatencyTuner>(
        *mStream, std::min(mStream->getBufferCapacityInFrames(), mStream->getFramesPerBurst() * 8));
    mFrameCounter.store(0, std::memory_order_release);
    mXRuns.store(0);
    for (int i = 0; i < FX_COUNT; ++i) mFxHandled[i] = mFxRequests[i].load();
    mVoicesReady = false;
    r = mStream->requestStart();
    if (r != oboe::Result::OK) {
        LOGE("requestStart failed: %s", oboe::convertToText(r));
        mStream->close();
        mStream.reset();
        return false;
    }
    LOGI("stream open: %s", infoLocked().c_str());
    return true;
}

bool AudioEngine::start() {
    std::lock_guard<std::mutex> lock(mStreamLock);
    if (mStream) return true;
    mRunning.store(true);
    return openStream();
}

void AudioEngine::stop() {
    std::lock_guard<std::mutex> lock(mStreamLock);
    mRunning.store(false);
    if (mStream) {
        mStream->stop();
        mStream->close();
        mStream.reset();
    }
    mTuner.reset();
}

void AudioEngine::onErrorAfterClose(oboe::AudioStream*, oboe::Result error) {
    LOGE("stream error %s, reopening", oboe::convertToText(error));
    std::lock_guard<std::mutex> lock(mStreamLock);
    mStream.reset();
    mTuner.reset();
    stopSong();  // frame positions restart from 0 on a new stream
    if (mRunning.load()) {
        mRestarts.fetch_add(1);
        openStream();
    }
}

int64_t AudioEngine::startSong(const std::vector<float>& times, const std::vector<int>& kinds,
                               const std::vector<float>& freqs, const std::vector<float>& durs,
                               const std::vector<float>& gains, float delaySec) {
    const float sr = static_cast<float>(mSampleRate.load());
    const int64_t start = mFrameCounter.load(std::memory_order_acquire) + static_cast<int64_t>(delaySec * sr);
    std::vector<SeqEvent> ev;
    ev.reserve(times.size());
    for (size_t i = 0; i < times.size(); ++i) {
        ev.push_back({start + static_cast<int64_t>(times[i] * sr), kinds[i], freqs[i], durs[i], gains[i]});
    }
    std::sort(ev.begin(), ev.end(), [](const SeqEvent& a, const SeqEvent& b) { return a.frame < b.frame; });
    std::lock_guard<std::mutex> lock(mSeqLock);
    mEvents.swap(ev);
    mNextEvent = 0;
    return start;
}

void AudioEngine::stopSong() {
    std::lock_guard<std::mutex> lock(mSeqLock);
    mEvents.clear();
    mNextEvent = 0;
}

bool AudioEngine::getTimestamp(int64_t* frame, int64_t* nanos) {
    std::lock_guard<std::mutex> lock(mStreamLock);
    if (!mStream) return false;
    auto r = mStream->getTimestamp(CLOCK_MONOTONIC);
    if (!r) return false;
    *frame = r.value().position;
    *nanos = r.value().timestamp;
    return true;
}

double AudioEngine::latencyMillis() {
    std::lock_guard<std::mutex> lock(mStreamLock);
    if (!mStream) return -1.0;
    auto r = mStream->calculateLatencyMillis();
    return r ? r.value() : -1.0;
}

int32_t AudioEngine::deviceId() {
    std::lock_guard<std::mutex> lock(mStreamLock);
    return mStream ? mStream->getDeviceId() : 0;
}

std::string AudioEngine::info() {
    std::lock_guard<std::mutex> lock(mStreamLock);
    return infoLocked();
}

std::string AudioEngine::infoLocked() {
    auto s = mStream;
    if (!s) return "no stream";
    char buf[256];
    snprintf(buf, sizeof(buf), "%s|%s|%s|%d|%d|%d|%d|%d",
             s->getAudioApi() == oboe::AudioApi::AAudio ? "AAudio" : "OpenSL ES",
             s->getSharingMode() == oboe::SharingMode::Exclusive ? "Exclusive" : "Shared",
             s->getPerformanceMode() == oboe::PerformanceMode::LowLatency ? "LowLatency" : "Normal",
             s->getFramesPerBurst(), s->getBufferSizeInFrames(), s->getSampleRate(),
             mXRuns.load(), s->getDeviceId());
    return std::string(buf);
}

oboe::DataCallbackResult AudioEngine::onAudioReady(oboe::AudioStream* stream, void* audioData, int32_t numFrames) {
    const float sr = static_cast<float>(stream->getSampleRate());
    if (!mVoicesReady) {
        mViolin.init(sr);
        mSqueak.init(sr);
        for (auto& f : mFx) f.init(sr);
        mVoicesReady = true;
    }
    if (mTuner) mTuner->tune();
    if (auto x = stream->getXRunCount()) mXRuns.store(x.value(), std::memory_order_relaxed);
    for (int type = 1; type < FX_COUNT; ++type) {
        const int req = mFxRequests[type].load(std::memory_order_relaxed);
        if (req != mFxHandled[type]) {
            mFxHandled[type] = req;
            mFx[mNextFx].trigger(type);
            mNextFx = (mNextFx + 1) % kFx;
        }
    }
    auto* out = static_cast<float*>(audioData);
    const int channels = stream->getChannelCount();
    const float bow = mBowLevel.load(std::memory_order_relaxed);
    const float pitch = mPitch.load(std::memory_order_relaxed);
    const int squeaks = mSqueakRequests.load(std::memory_order_relaxed);
    if (squeaks != mSqueakHandled) {
        mSqueakHandled = squeaks;
        mSqueak.trigger();
    }

    int64_t frame = mFrameCounter.load(std::memory_order_relaxed);
    std::unique_lock<std::mutex> seq(mSeqLock, std::try_to_lock);
    const bool haveSeq = seq.owns_lock();

    for (int i = 0; i < numFrames; ++i, ++frame) {
        if (haveSeq) {
            while (mNextEvent < mEvents.size() && mEvents[mNextEvent].frame <= frame) {
                const SeqEvent& e = mEvents[mNextEvent++];
                if (e.kind == 0) {
                    mPlucks[mNextPluck].start(sr, e.freq, e.dur, e.gain);
                    mNextPluck = (mNextPluck + 1) % kPlucks;
                } else {
                    mTicks[mNextTick].start(sr, e.freq, e.gain);
                    mNextTick = (mNextTick + 1) % kTicks;
                }
            }
        }
        float s = mViolin.render(bow, pitch) + mSqueak.render();
        for (auto& p : mPlucks) s += p.render();
        for (auto& t : mTicks) s += t.render();
        for (auto& f : mFx) s += f.render();
        s = softClip(s * 0.9f);
        for (int c = 0; c < channels; ++c) out[i * channels + c] = s;
    }
    mFrameCounter.store(frame, std::memory_order_release);
    return oboe::DataCallbackResult::Continue;
}

}  // namespace vs
