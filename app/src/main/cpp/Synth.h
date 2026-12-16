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

// Sine oscillator by rotating a unit vector: one multiply-add pair per sample instead of a
// std::sin call. Renormalised now and then so rounding does not make it grow or shrink.
struct Rotor {
    float x = 1.f, y = 0.f, c = 1.f, s = 0.f;
    int n = 0;
    void set(float freq, float sr) {
        float w = kTwoPi * freq / sr;
        c = std::cos(w); s = std::sin(w); x = 1.f; y = 0.f; n = 0;
    }
    inline float next() {  // returns sin(phase), then advances
        float out = y;
        float nx = x * c - y * s;
        y = x * s + y * c;
        x = nx;
        if (++n >= 512) {
            n = 0;
            float g = 1.5f - 0.5f * (x * x + y * y);  // one Newton step towards length 1
            x *= g; y *= g;
        }
        return out;
    }
};

// Plucked accompaniment note (soft guitar/pizzicato-like): three harmonics with exponential decay.
// Harmonics come from the fundamental with sin(2a) = 2 sin a cos a, sin(3a) = sin a (3 - 4 sin^2 a),
// and envelopes are multiplied each sample, so a voice costs no transcendental calls per sample.
class PluckVoice {
public:
    bool active = false;
    void start(float sr, float freq, float dur, float gain) {
        mOsc.set(freq, sr);
        mDt = 1.f / sr; mDur = dur; mGain = gain * 0.35f; mT = 0.f; active = true;
        mE1 = 1.f; mE2 = 0.45f; mE3 = 0.22f; mTail = 1.f;
        mK1 = std::exp(-4.5f / sr); mK2 = std::exp(-10.5f / sr); mK3 = std::exp(-13.5f / sr);
        mKTail = std::exp(-30.f / sr);
    }
    inline float render() {
        if (!active) return 0.f;
        float cs = mOsc.x;  // cos and sin of the same phase
        float sn = mOsc.next();
        float s = mE1 * sn + mE2 * 2.f * sn * cs + mE3 * sn * (3.f - 4.f * sn * sn);
        float att = mT < 0.004f ? mT / 0.004f : 1.f;
        mE1 *= mK1; mE2 *= mK2; mE3 *= mK3;
        if (mT > mDur) mTail *= mKTail;
        mT += mDt;
        if (mT > mDur + 0.25f) active = false;
        return s * att * mTail * mGain;
    }

private:
    Rotor mOsc;
    float mDt = 1.f / 48000.f, mDur = 1.f, mGain = 0.2f, mT = 0.f;
    float mE1 = 1, mE2 = 0, mE3 = 0, mTail = 1, mK1 = 1, mK2 = 1, mK3 = 1, mKTail = 1;
};

// Short click for count-in, cue ticks and the calibration metronome.
class TickVoice {
public:
    bool active = false;
    void start(float sr, float freq, float gain) {
        mOsc.set(freq, sr);
        mDt = 1.f / sr; mGain = gain * 0.6f; mEnv = 1.f; mK = std::exp(-70.f / sr); mT = 0.f; active = true;
    }
    inline float render() {
        if (!active) return 0.f;
        float s = mOsc.next() * mEnv;
        mEnv *= mK;
        mT += mDt;
        if (mT > 0.12f) active = false;
        return s * mGain;
    }

private:
    Rotor mOsc;
    float mDt = 1.f / 48000.f, mGain = 0.3f, mEnv = 1.f, mK = 1.f, mT = 0.f;
};

}  // namespace vs
