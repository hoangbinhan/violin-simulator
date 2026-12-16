// Sound generators for the violin prototype. Everything is synthesized in code:
// no recorded samples, so no third-party audio assets. All functions run on the audio thread
// and must not allocate or lock.
#pragma once

#include <cmath>
#include <cstdint>

namespace vs {

constexpr float kTwoPi = 6.28318530718f;

inline float clampf(float x, float lo, float hi) { return x < lo ? lo : (x > hi ? hi : x); }

// Cheap soft clipper (Padé tanh approximation).
inline float softClip(float x) {
    x = clampf(x, -3.f, 3.f);
    return x * (27.f + x * x) / (27.f + 9.f * x * x);
}

struct Rng {
    uint32_t s = 0x12345678u;
    inline float next() {  // white noise in [-1, 1)
        s ^= s << 13; s ^= s >> 17; s ^= s << 5;
        return (static_cast<int32_t>(s) * (1.0f / 2147483648.0f));
    }
};

// RBJ biquad.
struct Biquad {
    float b0 = 1, b1 = 0, b2 = 0, a1 = 0, a2 = 0, z1 = 0, z2 = 0;
    void setBandpass(float f, float q, float sr) {
        float w = kTwoPi * f / sr, alpha = std::sin(w) / (2.f * q), c = std::cos(w);
        float a0 = 1.f + alpha;
        b0 = alpha / a0; b1 = 0.f; b2 = -alpha / a0; a1 = -2.f * c / a0; a2 = (1.f - alpha) / a0;
    }
    void setLowpass(float f, float q, float sr) {
        float w = kTwoPi * f / sr, alpha = std::sin(w) / (2.f * q), c = std::cos(w);
        float a0 = 1.f + alpha;
        b0 = (1.f - c) * 0.5f / a0; b1 = (1.f - c) / a0; b2 = b0; a1 = -2.f * c / a0; a2 = (1.f - alpha) / a0;
    }
    inline float process(float x) {
        float y = b0 * x + z1;
        z1 = b1 * x - a1 * y + z2;
        z2 = b2 * x - a2 * y;
        return y;
    }
};

inline float polyBlep(float t, float dt) {
    if (t < dt) { t /= dt; return t + t - t * t - 1.f; }
    if (t > 1.f - dt) { t = (t - 1.f) / dt; return t * t + t + t + 1.f; }
    return 0.f;
}

// Bowed string: band-limited sawtooth (like the stick-slip of a bowed string) through a few
// body resonances, plus bow noise. Loudness and brightness follow the bow speed so the player's
// hand shapes the sound directly.
class ViolinVoice {
public:
    void init(float sr) {
        mSr = sr;
        mAttack = 1.f - std::exp(-1.f / (0.010f * sr));
        mRelease = 1.f - std::exp(-1.f / (0.080f * sr));
        mGlide = 1.f - std::exp(-1.f / (0.018f * sr));
        mBody1.setBandpass(290.f, 2.5f, sr);
        mBody2.setBandpass(520.f, 2.5f, sr);
        mBody3.setBandpass(2900.f, 1.6f, sr);
        mNoiseBp.setBandpass(3500.f, 0.9f, sr);
        mLp.setLowpass(2500.f, 0.7f, sr);
    }

    // level: 0..1.4 bow loudness; freq: target pitch in Hz.
    inline float render(float targetLevel, float targetFreq) {
        mLevel += (targetLevel - mLevel) * (targetLevel > mLevel ? mAttack : mRelease);
        if (mFreq <= 0.f) mFreq = targetFreq;
        mFreq += (targetFreq - mFreq) * mGlide;

        if (mLevel > 0.04f) mBowTime += 1.f / mSr; else mBowTime = 0.f;
        float vibDepth = clampf((mBowTime - 0.25f) / 0.4f, 0.f, 1.f) * 0.009f;
        mVibPhase += kTwoPi * 5.6f / mSr;
        if (mVibPhase > kTwoPi) mVibPhase -= kTwoPi;
        float f = mFreq * (1.f + vibDepth * std::sin(mVibPhase));

        float dt = f / mSr;
        float saw = 2.f * mPhase - 1.f - polyBlep(mPhase, dt);
        mPhase += dt;
        if (mPhase >= 1.f) mPhase -= 1.f;

        // Brightness follows bow speed; coefficients updated every 32 samples.
        if (++mLpCounter >= 32) {
            mLpCounter = 0;
            mLp.setLowpass(900.f + 4200.f * clampf(mLevel, 0.f, 1.3f), 0.8f, mSr);
        }
        float noise = mNoiseBp.process(mRng.next()) * (0.10f + 0.35f * clampf(mLevel - 1.0f, 0.f, 0.4f));
        float x = mLp.process(saw + noise);
        float body = 0.45f * x + 1.1f * mBody1.process(x) + 0.8f * mBody2.process(x) + 0.6f * mBody3.process(x);
        return body * mLevel * 0.42f;
    }

private:
    float mSr = 48000.f, mAttack = 0, mRelease = 0, mGlide = 0;
    float mLevel = 0.f, mFreq = 0.f, mPhase = 0.f, mVibPhase = 0.f, mBowTime = 0.f;
    int mLpCounter = 0;
    Biquad mBody1, mBody2, mBody3, mNoiseBp, mLp;
    Rng mRng;
};

// Comic squeak for a wrong-direction stroke: wobbling high whistle plus scratch noise.
class SqueakVoice {
public:
    void init(float sr) { mSr = sr; mHp.setBandpass(2500.f, 0.7f, sr); }
    void trigger() { mT = 0.f; mActive = true; }
    inline float render() {
        if (!mActive) return 0.f;
        float dur = 0.38f;
        float env = mT < 0.01f ? mT / 0.01f : std::exp(-(mT - 0.01f) * 7.f);
        float f = 1700.f + 650.f * std::sin(kTwoPi * 21.f * mT) + 900.f * mT;
        mPhase += kTwoPi * f / mSr;
        if (mPhase > kTwoPi) mPhase -= kTwoPi;
        float s = 0.5f * std::sin(mPhase) + 0.35f * softClip(3.f * std::sin(mPhase * 0.5f)) + 0.5f * mHp.process(mRng.next());
        mT += 1.f / mSr;
        if (mT > dur) mActive = false;
        return s * env * 0.5f;
    }

private:
    float mSr = 48000.f, mT = 0.f, mPhase = 0.f;
    bool mActive = false;
    Biquad mHp;
    Rng mRng;
};

// Plucked accompaniment note (soft guitar/pizzicato-like): a few harmonics with exponential decay.
class PluckVoice {
public:
    bool active = false;
    void start(float sr, float freq, float dur, float gain) {
        mSr = sr; mFreq = freq; mDur = dur; mGain = gain; mT = 0.f; mPhase = 0.f; active = true;
    }
    inline float render() {
        if (!active) return 0.f;
        float env = (mT < 0.004f ? mT / 0.004f : 1.f) * std::exp(-mT * 4.5f);
        if (mT > mDur) env *= std::exp(-(mT - mDur) * 30.f);
        mPhase += kTwoPi * mFreq / mSr;
        if (mPhase > kTwoPi) mPhase -= kTwoPi;
        float s = std::sin(mPhase) + 0.45f * std::sin(2.f * mPhase) * std::exp(-mT * 6.f) +
                  0.22f * std::sin(3.f * mPhase) * std::exp(-mT * 9.f);
        mT += 1.f / mSr;
        if (mT > mDur + 0.25f) active = false;
        return s * env * mGain * 0.35f;
    }

private:
    float mSr = 48000.f, mFreq = 220.f, mDur = 1.f, mGain = 0.5f, mT = 0.f, mPhase = 0.f;
};

// Short click for count-in, cue ticks and the calibration metronome.
class TickVoice {
public:
    bool active = false;
    void start(float sr, float freq, float gain) {
        mSr = sr; mFreq = freq; mGain = gain; mT = 0.f; mPhase = 0.f; active = true;
    }
    inline float render() {
        if (!active) return 0.f;
        float env = std::exp(-mT * 70.f);
        mPhase += kTwoPi * mFreq / mSr;
        if (mPhase > kTwoPi) mPhase -= kTwoPi;
        float s = std::sin(mPhase) * env;
        mT += 1.f / mSr;
        if (mT > 0.12f) active = false;
        return s * mGain * 0.6f;
    }

private:
    float mSr = 48000.f, mFreq = 1000.f, mGain = 0.5f, mT = 0.f, mPhase = 0.f;
};

}  // namespace vs
