#version 150

uniform sampler2D DiffuseSampler;

uniform float ColorShiftStrength;
uniform float DangerRedStrength;
uniform float DangerRedWarmThreshold;
uniform float DangerRedSatThreshold;
uniform float WarmIgnoreThreshold;
uniform float WarmFullThreshold;
uniform float TorchCyanBoost;
uniform float DebugColorShiftMode;
uniform float DebugColorShiftBoost;
uniform float BreathStrength;
uniform float BreathAmplitude;
uniform float WitchTime;
uniform float GeometryBreak;
uniform float MonoNoise;
uniform float SnowNoiseStrength;
uniform float MonoClear;
uniform float WitchSeed;
uniform vec4 FocusedParams;

in vec2 texCoord;
out vec4 fragColor;

float luma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

vec3 preserveLuma(vec3 graded, float targetLuma) {
    float gradedLuma = max(luma(graded), 0.0001);
    return clamp(graded * (targetLuma / gradedLuma), 0.0, 1.0);
}

float saturationOf(vec3 c) {
    float cMax = max(max(c.r, c.g), c.b);
    float cMin = min(min(c.r, c.g), c.b);
    return cMax - cMin;
}

float hash11(float n) {
    return fract(sin(n) * 43758.5453123);
}

vec2 applyGeometryBreakDistortion(vec2 uv) {
    if (GeometryBreak <= 0.0001) {
        return uv;
    }

    float frame = floor(WitchTime * 8.0);
    float stripe = floor(uv.y * 120.0);
    float stripeRand = hash11(stripe * 13.17 + frame * 0.71 + WitchSeed * 0.013);
    float stripeKick = (stripeRand - 0.5) * 0.08 * GeometryBreak;
    float ripple = sin((uv.y * 22.0 + WitchTime * 2.4) + stripeRand * 6.2831853) * 0.012 * GeometryBreak;
    float burstMask = step(0.84, hash11(stripe * 0.37 + frame * 0.19 + WitchSeed * 0.021));
    float burstKick = (stripeRand - 0.5) * 0.05 * GeometryBreak * burstMask;

    uv.x += stripeKick + ripple + burstKick;
    return clamp(uv, vec2(0.001), vec2(0.999));
}

vec2 applyGlobalBreathWarp(vec2 uv) {
    if (GeometryBreak <= 0.0001) {
        return uv;
    }

    vec2 center = vec2(0.5, 0.5);
    vec2 delta = uv - center;
    float wave = sin(WitchTime * 1.75 + WitchSeed * 0.031);
    float inhale = 0.5 + 0.5 * wave;
    float amp = (0.006 + GeometryBreak * 0.006) * (0.35 + inhale * 0.65);
    float scale = 1.0 - amp;

    vec2 warped = center + delta * scale;
    float swayX = sin(WitchTime * 0.95 + uv.y * 8.0 + WitchSeed * 0.017) * 0.0015 * (0.5 + GeometryBreak);
    float swayY = cos(WitchTime * 0.85 + uv.x * 7.0 + WitchSeed * 0.013) * 0.0010 * (0.5 + GeometryBreak);
    warped += vec2(swayX, swayY);
    return clamp(warped, vec2(0.001), vec2(0.999));
}

float computeDangerMask(vec3 color) {
    float sat = saturationOf(color);
    float warmth = color.r - max(color.g, color.b);
    float warmMask = smoothstep(DangerRedWarmThreshold, DangerRedWarmThreshold + 0.24, warmth);
    float satMask = smoothstep(DangerRedSatThreshold, DangerRedSatThreshold + 0.45, sat);
    return clamp(warmMask * satMask, 0.0, 1.0);
}

float computeSafeWarm(vec3 color) {
    float sat = saturationOf(color);
    float warmth = color.r - max(color.g, color.b);
    float warmGate = smoothstep(-0.02, 0.18, warmth);
    float satGate = smoothstep(0.02, 0.45, sat);
    float lightGate = smoothstep(0.015, 0.55, luma(color));
    return clamp(warmGate * satGate * lightGate, 0.0, 1.0);
}

vec3 applyColdWarmShift(vec3 color, out float safeWarmOut, out float coolAmountOut) {
    float baseLuma = luma(color);
    float dangerProtect = computeDangerMask(color);
    float nonDangerGate = 1.0 - step(0.001, dangerProtect);
    float safeWarm = computeSafeWarm(color);
    float rawWarmth = max(0.0, color.r - max(color.g, color.b));
    float warmFull = max(WarmIgnoreThreshold + 0.001, WarmFullThreshold);
    float warmGate = smoothstep(WarmIgnoreThreshold, warmFull, rawWarmth);
    float torchGate = smoothstep(warmFull * 0.85 + 0.04, warmFull + 0.22, rawWarmth);

    // Ignore weak warm tint; strongly warm pixels (like torch light) still shift to cyan.
    float coolResponse = pow(clamp(max(safeWarm, rawWarmth * 2.1) * warmGate, 0.0, 1.0), 0.60);
    float coolAmount = clamp(ColorShiftStrength * coolResponse * 1.55 * DebugColorShiftBoost, 0.0, 1.0);
    coolAmount *= nonDangerGate;
    vec3 cooled = vec3(color.r * 0.58, color.g * 1.03, min(1.0, color.b + 0.40));
    color = mix(color, cooled, coolAmount);

    float torchWarm = smoothstep(0.10, 0.34, color.r - color.b) * smoothstep(0.20, 0.90, baseLuma) * torchGate;
    float torchFlicker = 0.5 + 0.5 * sin(WitchTime * 6.8 + texCoord.x * 37.0 + texCoord.y * 19.0);
    float torchUnease = torchWarm * torchFlicker * clamp(ColorShiftStrength * TorchCyanBoost, 0.0, 2.4)
        * nonDangerGate;
    vec3 sickTorchTint = vec3(color.r * 0.46, color.g * 1.04, min(1.0, color.b + 0.56));
    color = mix(color, sickTorchTint, 0.30 * torchUnease);
    color = mix(color, vec3(luma(color)), 0.10 * torchUnease);

    float dangerRed = pow(dangerProtect, 0.72);
    float pulse = 0.68 + 0.32 * sin(WitchTime * 3.1 + texCoord.y * 21.0);
    float redAmount = clamp(DangerRedStrength * dangerRed, 0.0, 1.2);
    vec3 dangerTint = vec3(1.0, 0.28, 0.20);
    vec3 redBoost = mix(color, dangerTint, 0.32 * redAmount * pulse);
    color = mix(color, redBoost, redAmount * pulse);

    safeWarmOut = safeWarm;
    coolAmountOut = coolAmount;
    vec3 lumaKept = preserveLuma(color, baseLuma);
    return mix(color, lumaKept, 0.70);
}

vec2 applyBreathingOffset(vec2 uv) {
    if (FocusedParams.w <= 0.0001 || BreathStrength <= 0.0001) {
        return uv;
    }

    vec2 focusUv = FocusedParams.xy;
    vec2 delta = uv - focusUv;
    float dist = length(delta);
    if (dist <= 0.0001) {
        return uv;
    }

    float radialMask = exp(-dist * dist * 16.0);
    float active = radialMask * FocusedParams.w;
    if (active <= 0.0001) {
        return uv;
    }

    vec2 direction = delta / dist;
    float wave = sin(WitchTime * 2.2 + FocusedParams.z * 6.2831853);
    float wave01 = 0.5 + 0.5 * wave;
    float amp = 2.2 * BreathStrength * BreathAmplitude * active * (0.35 + wave01 * 0.65);
    float scale = 1.0 - 0.032 * amp * wave;
    float displacement = 0.010 * amp * wave;
    vec2 warped = focusUv + delta * scale + direction * displacement;
    return clamp(warped, vec2(0.001), vec2(0.999));
}

void main() {
    vec4 originalColor = texture(DiffuseSampler, texCoord);
    vec2 sampleUv = applyBreathingOffset(texCoord);
    sampleUv = applyGeometryBreakDistortion(sampleUv);
    sampleUv = applyGlobalBreathWarp(sampleUv);
    vec4 warpedColor = texture(DiffuseSampler, sampleUv);
    float safeWarm;
    float coolAmount;
    vec3 graded = applyColdWarmShift(warpedColor.rgb, safeWarm, coolAmount);

    if (DebugColorShiftMode >= 3.5) {
        float danger = computeDangerMask(warpedColor.rgb);
        fragColor = vec4(danger, danger * 0.08, danger * 0.08, 1.0);
        return;
    }
    if (DebugColorShiftMode >= 2.5) {
        float forced = clamp(ColorShiftStrength * DebugColorShiftBoost, 0.0, 1.0);
        vec3 forcedCool = vec3(warpedColor.r * 0.88, warpedColor.g * 0.96, min(1.0, warpedColor.b + 0.22));
        fragColor = vec4(mix(warpedColor.rgb, forcedCool, forced), 1.0);
        return;
    }
    if (DebugColorShiftMode >= 1.5) {
        fragColor = vec4(vec3(coolAmount, 0.0, 1.0 - coolAmount), 1.0);
        return;
    }
    if (DebugColorShiftMode >= 0.5) {
        float warmDebug = clamp((warpedColor.r - max(warpedColor.g, warpedColor.b) + 0.08) * 2.4, 0.0, 1.0);
        fragColor = vec4(vec3(max(safeWarm, warmDebug * 0.35)), 1.0);
        return;
    }

    vec3 warpedBase = warpedColor.rgb;
    vec3 gradeDelta = graded - warpedBase;
    vec3 finalColor = warpedBase + gradeDelta;

    vec2 focusDelta = texCoord - FocusedParams.xy;
    float focusDist = length(focusDelta);
    float pulseMask = exp(-focusDist * focusDist * 10.0) * FocusedParams.w;
    float pulseWave = 0.5 + 0.5 * sin(WitchTime * 2.2 + FocusedParams.z * 6.2831853);
    float pulse = pulseMask * pulseWave;
    finalColor = clamp(finalColor * (1.0 + pulse * 0.22), 0.0, 1.0);

    if (MonoNoise > 0.0001) {
        float monoWeight = clamp(MonoNoise, 0.0, 1.0);
        float monoBase = luma(finalColor);
        float hardContrast = mix(1.45, 2.10, monoWeight);
        float monoHigh = clamp((monoBase - 0.5) * hardContrast + 0.5, 0.0, 1.0);
        monoHigh = clamp(pow(monoHigh, 0.88), 0.0, 1.0);
        vec3 mono = vec3(monoHigh);
        finalColor = mix(finalColor, mono, monoWeight);

        float snowRnd = hash11(
            floor(texCoord.x * 960.0) * 0.13 +
            floor(texCoord.y * 540.0) * 0.91 +
            floor(WitchTime * 120.0) * 0.37 +
            WitchSeed * 0.11);
        float snow = (snowRnd - 0.5) * (0.32 + SnowNoiseStrength * 0.88);
        float scan = step(0.986, fract(texCoord.y * 240.0 + WitchTime * 26.0 + WitchSeed * 0.07));
        finalColor += vec3(snow * monoWeight + scan * SnowNoiseStrength * 0.18);
        finalColor = clamp(finalColor, 0.0, 1.0);
    }

    if (MonoClear <= 0.0001) {
        float breathAmt = GeometryBreak * 0.022;
        if (breathAmt > 0.0001) {
            float breathLight = 1.0 + sin(WitchTime * 1.75 + WitchSeed * 0.021) * breathAmt;
            finalColor = clamp(finalColor * breathLight, 0.0, 1.0);
        }
    }

    if (MonoClear > 0.0001) {
        float monoBase = luma(finalColor);
        float monoHigh = clamp((monoBase - 0.5) * 1.05 + 0.5, 0.0, 1.0);
        vec3 mono = mix(finalColor, vec3(monoHigh), 0.86);
        float monoMix = clamp(MonoClear, 0.0, 1.0);
        monoMix = monoMix * monoMix * (3.0 - 2.0 * monoMix);
        monoMix *= 0.72;
        finalColor = mix(finalColor, mono, monoMix);
    }

    fragColor = vec4(finalColor, 1.0);
}
