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

// Comic stage effects. Codes must match Fx in NativeAudio.kt.
enum FxType {
    FX_SCREECH = 1,      // bowed far too hard
    FX_STRING_SNAP = 2,  // crack + "boing"
    FX_APPLAUSE = 3,     // short clapping
    FX_THROW = 4,        // whoosh + splat (sandal or tomato)
    FX_SAD_HORN = 5,     // "wah wah wah waaah" when the audience walks out
    FX_BRAVO = 6,        // big applause + whistles
    FX_COUNT = 7,
};

class FxVoice {
public:
    bool active = false;
    void init(float sr) { mSr = sr; }
    void trigger(int type) {
        mType = type; mT = 0.f; mPhase = 0.f; mPhase2 = 0.f; active = true;
        for (float& c : mClap) c = 0.f;
        mBp.setBandpass(1500.f, 1.2f, mSr);
        mBp2.setBandpass(900.f, 0.8f, mSr);
        mLp.setLowpass(900.f, 0.9f, mSr);
        mCounter = 0;
        switch (type) {
            case FX_SCREECH: mDur = 0.6f; break;
            case FX_STRING_SNAP: mDur = 0.9f; break;
            case FX_APPLAUSE: mDur = 1.6f; break;
            case FX_THROW: mDur = 0.75f; break;
            case FX_SAD_HORN: mDur = 2.6f; break;
            case FX_BRAVO: mDur = 2.6f; break;
            default: active = false;
        }
    }
    inline float render() {
        if (!active) return 0.f;
        float s = 0.f;
        switch (mType) {
            case FX_SCREECH: s = screech(); break;
            case FX_STRING_SNAP: s = snap(); break;
            case FX_APPLAUSE: s = applause(0.45f, 7); break;
            case FX_THROW: s = throwSplat(); break;
            case FX_SAD_HORN: s = sadHorn(); break;
            case FX_BRAVO: s = applause(0.6f, 10) + whistle(); break;
        }
        mT += 1.f / mSr;
        if (mT > mDur) active = false;
        return s;
    }

private:
    inline float saw(float& ph, float f) {
        float dt = f / mSr;
        float v = 2.f * ph - 1.f - polyBlep(ph, dt);
        ph += dt;
        if (ph >= 1.f) ph -= 1.f;
        return v;
    }

    float screech() {
        float env = (mT < 0.02f ? mT / 0.02f : 1.f) * (mT > mDur - 0.15f ? (mDur - mT) / 0.15f : 1.f);
        float f = 2300.f + 500.f * std::sin(kTwoPi * 13.f * mT) + 300.f * mRng.next();
        float a = saw(mPhase, f), b = saw(mPhase2, f * 1.06f);
        return softClip(2.5f * (a + b)) * env * 0.22f + 0.12f * env * mRng.next();
    }

    float snap() {
        float crack = mT < 0.025f ? mRng.next() * (1.f - mT / 0.025f) : 0.f;
        float boing = 0.f;
        if (mT > 0.02f) {
            float t = mT - 0.02f;
            float f = 120.f + 780.f * std::exp(-t * 6.f);
            f *= 1.f + 0.06f * std::sin(kTwoPi * 9.f * t);
            mPhase += kTwoPi * f / mSr;
            if (mPhase > kTwoPi) mPhase -= kTwoPi;
            boing = (std::sin(mPhase) + 0.3f * std::sin(2.f * mPhase)) * std::exp(-t * 3.5f);
        }
        return crack * 0.7f + boing * 0.35f;
    }

    // A crowd of hands: each "hand" restarts a short noise burst at random moments.
    float applause(float gain, int hands) {
        float sum = 0.f;
        float rate = 9.f / mSr;  // claps per second per hand
        for (int i = 0; i < hands && i < 10; ++i) {
            if ((mRng.next() * 0.5f + 0.5f) < rate) mClap[i] = 1.f;
            sum += mClap[i];
            mClap[i] *= 0.9985f;  // ~15 ms decay at 48 kHz
        }
        float env = (mT < 0.12f ? mT / 0.12f : 1.f) * (mT > mDur - 0.5f ? clampf((mDur - mT) / 0.5f, 0.f, 1.f) : 1.f);
        return mBp.process(mRng.next() * sum) * env * gain;
    }

    float whistle() {
        // Two rising whistles ("fiu fiu").
        float t = mT < 0.8f ? mT : mT - 0.8f;
        if (mT > 1.6f || t > 0.55f) return 0.f;
        float f = 1400.f + 1500.f * (t / 0.55f);
        mPhase += kTwoPi * f / mSr;
        if (mPhase > kTwoPi) mPhase -= kTwoPi;
        float env = std::sin(3.14159f * t / 0.55f);
        return std::sin(mPhase) * env * 0.22f;
    }

    float throwSplat() {
        float s = 0.f;
        if (mT < 0.4f) {
            if ((mCounter++ & 31) == 0) mBp2.setBandpass(400.f + 5000.f * mT, 2.f, mSr);
            float env = std::sin(3.14159f * mT / 0.4f);
            s += mBp2.process(mRng.next()) * env * 1.4f;
        } else {
            float t = mT - 0.4f;
            s += mLp.process(mRng.next()) * std::exp(-t * 14.f) * 1.6f;
        }
        return s * 0.5f;
    }

    float sadHorn() {
        // G3, F#3, F3 short, then a long E3 with a wobbly vibrato.
        static const float notes[4] = {196.0f, 185.0f, 174.6f, 164.8f};
        static const float starts[4] = {0.f, 0.42f, 0.84f, 1.26f};
        int i = mT < starts[1] ? 0 : (mT < starts[2] ? 1 : (mT < starts[3] ? 2 : 3));
        float t = mT - starts[i];
        float len = i < 3 ? 0.38f : 1.3f;
        if (t > len) return 0.f;
        float f = notes[i] * (i == 3 ? 1.f + 0.03f * std::sin(kTwoPi * 6.f * t) : 1.f);
        float env = (t < 0.03f ? t / 0.03f : 1.f) * (t > len - 0.08f ? (len - t) / 0.08f : 1.f);
        if ((mCounter++ & 31) == 0) mLp.setLowpass(500.f + 1400.f * env, 1.2f, mSr);  // "wah"
        return mLp.process(saw(mPhase2, f)) * env * 0.5f;
    }

    float mSr = 48000.f, mT = 0.f, mDur = 1.f, mPhase = 0.f, mPhase2 = 0.f;
    int mType = 0, mCounter = 0;
    float mClap[10] = {};
    Biquad mBp, mBp2, mLp;
    Rng mRng;
};

}  // namespace vs
