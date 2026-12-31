#!/usr/bin/env python3
import argparse
import json
import math
import re
import sys
from pathlib import Path


def clamp(v, lo, hi):
    return max(lo, min(hi, v))


def smoothstep(edge0, edge1, x):
    if edge1 <= edge0:
        return 0.0
    t = clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def mix(a, b, t):
    return a * (1.0 - t) + b * t


def vec3_mix(a, b, t):
    return (mix(a[0], b[0], t), mix(a[1], b[1], t), mix(a[2], b[2], t))


def luma(c):
    return c[0] * 0.2126 + c[1] * 0.7152 + c[2] * 0.0722


def preserve_luma(graded, target_luma):
    graded_luma = max(luma(graded), 1.0e-4)
    scale = target_luma / graded_luma
    return (
        clamp(graded[0] * scale, 0.0, 1.0),
        clamp(graded[1] * scale, 0.0, 1.0),
        clamp(graded[2] * scale, 0.0, 1.0),
    )


def apply_cold_warm_shift(color, color_shift_strength, danger_red_strength, witch_time, tex_v=0.5):
    base_l = luma(color)
    safe_warm = smoothstep(0.12, 0.36, color[0] - color[2]) * smoothstep(0.08, 0.62, color[1])
    cool_amount = clamp(color_shift_strength * safe_warm, 0.0, 1.0)
    cooled = (color[0] * 0.93, color[1] * 0.98, min(1.0, color[2] + 0.10))
    color = vec3_mix(color, cooled, cool_amount)

    max_rgb = max(color)
    min_rgb = min(color)
    saturation = max_rgb - min_rgb
    danger_red = smoothstep(0.20, 0.46, color[0] - max(color[1], color[2])) * smoothstep(0.14, 0.62, saturation)
    pulse = 0.68 + 0.32 * math.sin(witch_time * 3.1 + tex_v * 21.0)
    red_amount = clamp(danger_red_strength * danger_red, 0.0, 1.2)
    danger_tint = (1.0, 0.28, 0.20)
    red_boost = vec3_mix(color, danger_tint, 0.32 * red_amount * pulse)
    color = vec3_mix(color, red_boost, red_amount * pulse)
    return preserve_luma(color, base_l)


def parse_defaults(config_text):
    values = {}
    patterns = {
        "stage2ColorShiftStrength": r'defineInRange\("stage2ColorShiftStrength",\s*([0-9.]+)D',
        "stage2DangerRedStrength": r'defineInRange\("stage2DangerRedStrength",\s*([0-9.]+)D',
        "stage2BreathStrength": r'defineInRange\("stage2BreathStrength",\s*([0-9.]+)D',
        "stage2BreathAmplitude": r'defineInRange\("stage2BreathAmplitude",\s*([0-9.]+)D',
        "stage2FarDepthStart": r'defineInRange\("stage2FarDepthStart",\s*([0-9.]+)D',
        "stage2FarDepthEnd": r'defineInRange\("stage2FarDepthEnd",\s*([0-9.]+)D',
        "stage2FarProtectBlend": r'defineInRange\("stage2FarProtectBlend",\s*([0-9.]+)D',
    }
    for key, pattern in patterns.items():
        m = re.search(pattern, config_text)
        if m:
            values[key] = float(m.group(1))
    return values


def analyze_sources(root):
    java_path = root / "src/main/java/com/rubbishpicker/manosabamagic/common/witchfactor/client/WitchFactorVisualLayer.java"
    config_path = root / "src/main/java/com/rubbishpicker/manosabamagic/common/witchfactor/WitchConfig.java"
    shader_json_path = root / "src/main/resources/assets/manosabamagic/shaders/program/witch_stage2_color.json"
    shader_fsh_path = root / "src/main/resources/assets/manosabamagic/shaders/program/witch_stage2_color.fsh"
    post_json_path = root / "src/main/resources/assets/manosabamagic/shaders/post/witch_stage2.json"

    java_text = java_path.read_text(encoding="utf-8")
    config_text = config_path.read_text(encoding="utf-8")
    shader_json = json.loads(shader_json_path.read_text(encoding="utf-8"))
    shader_fsh = shader_fsh_path.read_text(encoding="utf-8")
    post_json = json.loads(post_json_path.read_text(encoding="utf-8"))

    java_uniforms = set(re.findall(r'setUniform\(effect,\s*"([^"]+)"', java_text))
    json_uniforms = {u["name"] for u in shader_json.get("uniforms", [])}
    fsh_uniforms = set(re.findall(r"uniform\s+\w+\s+(\w+)\s*;", shader_fsh))

    missing_in_json = sorted(java_uniforms - json_uniforms)
    missing_in_fsh = sorted(java_uniforms - fsh_uniforms)

    depth_target_ok = False
    for p in post_json.get("passes", []):
        for aux in p.get("auxtargets", []):
            if aux.get("name") == "DiffuseDepthSampler":
                depth_target_ok = aux.get("id") == "minecraft:main:depth"
                break

    defaults = parse_defaults(config_text)
    return {
        "java_uniforms": java_uniforms,
        "missing_in_json": missing_in_json,
        "missing_in_fsh": missing_in_fsh,
        "depth_target_ok": depth_target_ok,
        "defaults": defaults,
    }


def simulate_breath(defaults):
    stage2_visual_weight = 0.24
    pressure = 0.0
    base_intensity = clamp(stage2_visual_weight + pressure * 0.45, 0.0, 1.45)
    breath_strength = clamp(base_intensity * defaults.get("stage2BreathStrength", 1.0), 0.0, 3.0)
    breath_amplitude = clamp(defaults.get("stage2BreathAmplitude", 3.5), 0.0, 12.0)
    breath_factor = 1.0

    peak_uv_offset = 0.0
    peak_dist = 0.0
    for i in range(1, 80):
        dist = i / 200.0
        radial_mask = math.exp(-dist * dist * 42.0)
        active = radial_mask * breath_factor
        amp = breath_strength * breath_amplitude * active
        scale = 1.0 - 0.018 * amp
        displacement = 0.0065 * amp
        offset = abs(dist * scale + displacement - dist)
        if offset > peak_uv_offset:
            peak_uv_offset = offset
            peak_dist = dist

    return {
        "breath_strength_runtime": breath_strength,
        "breath_amplitude_runtime": breath_amplitude,
        "peak_uv_offset": peak_uv_offset,
        "peak_px_1920": peak_uv_offset * 1920.0,
        "peak_dist": peak_dist,
    }


def simulate_far_protect(defaults):
    color_shift_strength = defaults.get("stage2ColorShiftStrength", 1.0) * 0.24
    danger_red_strength = defaults.get("stage2DangerRedStrength", 1.0) * 0.24
    far_start = defaults.get("stage2FarDepthStart", 0.992)
    far_end = defaults.get("stage2FarDepthEnd", 0.9995)
    far_blend = defaults.get("stage2FarProtectBlend", 1.0)

    sample_colors = [
        (0.05, 0.05, 0.05),
        (0.10, 0.08, 0.07),
        (0.22, 0.24, 0.35),
        (0.45, 0.40, 0.35),
        (0.76, 0.80, 0.88),
    ]
    sample_depths = [0.996, 0.999, 1.0]

    worst_far_darkening = 0.0
    for color in sample_colors:
        graded = apply_cold_warm_shift(color, color_shift_strength, danger_red_strength, witch_time=4.0)
        for depth in sample_depths:
            far_mask = smoothstep(far_start, far_end, depth)
            far_protect = clamp(far_mask * far_blend, 0.0, 1.0)
            final = vec3_mix(graded, color, far_protect)
            delta = luma(final) - luma(color)
            if delta < worst_far_darkening:
                worst_far_darkening = delta
    return {"worst_far_darkening": worst_far_darkening}


def resolve_log_path(root, log_arg):
    if log_arg and log_arg.lower() != "auto":
        return (root / log_arg).resolve()

    candidates = [
        root / "run/logs/debug.log",
        root / "run-client2/logs/debug.log",
        root / "run/logs/latest.log",
        root / "run-client2/logs/latest.log",
    ]
    existing = [p for p in candidates if p.exists()]
    if not existing:
        return (root / "run/logs/debug.log").resolve()
    existing.sort(key=lambda p: p.stat().st_mtime, reverse=True)
    return existing[0].resolve()


def analyze_log(log_path):
    if not log_path.exists():
        return {
            "exists": False,
            "lines": 0,
            "bad_uniform_lines": 0,
            "legacy_uniform_lines": 0,
            "chain_lines": [],
        }

    chain_lines = []
    bad_uniform_lines = 0
    legacy_uniform_lines = 0
    witch_time_samples = []
    for line in log_path.read_text(encoding="utf-8", errors="ignore").splitlines():
        if "[WITCH_STAGE2_CHAIN]" in line:
            chain_lines.append(line)
            m = re.search(r"uniforms=([a-z/]+)", line)
            if not m:
                bad_uniform_lines += 1
                continue
            parts = m.group(1).split("/")
            if any(p != "true" for p in parts):
                bad_uniform_lines += 1
            if len(parts) < 6:
                legacy_uniform_lines += 1
            tm = re.search(r"witchTimeSec=([-0-9.Ee]+)", line)
            if tm:
                try:
                    witch_time_samples.append(float(tm.group(1)))
                except ValueError:
                    pass

    return {
        "exists": True,
        "lines": len(chain_lines),
        "bad_uniform_lines": bad_uniform_lines,
        "legacy_uniform_lines": legacy_uniform_lines,
        "witch_time_samples": witch_time_samples,
        "chain_lines": chain_lines[-5:],
    }


def main():
    parser = argparse.ArgumentParser(description="Verify Witch Stage2 full-chain wiring and effect viability.")
    parser.add_argument("--root", default=".", help="Repository root")
    parser.add_argument("--log", default="auto", help="Client debug log path, or 'auto'")
    args = parser.parse_args()

    root = Path(args.root).resolve()
    log_path = resolve_log_path(root, args.log)

    src = analyze_sources(root)
    breath = simulate_breath(src["defaults"])
    far = simulate_far_protect(src["defaults"])
    log_result = analyze_log(log_path)

    failed = False

    print("== Stage2 Source Chain ==")
    print(f"java uniforms: {len(src['java_uniforms'])}")
    print(f"missing in shader json: {src['missing_in_json'] or 'none'}")
    print(f"missing in fsh: {src['missing_in_fsh'] or 'none'}")
    print(f"depth aux target ok: {src['depth_target_ok']}")

    if src["missing_in_json"] or src["missing_in_fsh"] or not src["depth_target_ok"]:
        failed = True

    print("\n== Stage2 Breath Simulation ==")
    print(f"runtime breathStrength (stage2 default): {breath['breath_strength_runtime']:.4f}")
    print(f"runtime breathAmplitude: {breath['breath_amplitude_runtime']:.4f}")
    print(f"peak uv offset: {breath['peak_uv_offset']:.6f} at dist={breath['peak_dist']:.3f}")
    print(f"peak offset @1920px width: {breath['peak_px_1920']:.2f}px")
    if breath["peak_px_1920"] < 1.2:
        print("WARN: predicted distortion is very subtle (<1.2px).")
        failed = True

    print("\n== Stage2 Far Protect Simulation ==")
    print(f"worst far-region luma delta: {far['worst_far_darkening']:.6f}")
    if far["worst_far_darkening"] < -0.02:
        print("WARN: far-protect still darkens too much.")
        failed = True

    print("\n== Runtime Log Chain ==")
    print(f"log path: {log_path}")
    if not log_result["exists"]:
        print(f"log not found: {log_path}")
    else:
        print(f"chain lines found: {log_result['lines']}")
        print(f"bad uniform lines: {log_result['bad_uniform_lines']}")
        print(f"legacy uniform lines: {log_result['legacy_uniform_lines']}")
        if log_result["witch_time_samples"]:
            wt = log_result["witch_time_samples"]
            print(f"witchTimeSec samples: {len(wt)} (min={min(wt):.3f}, max={max(wt):.3f})")
            if len(wt) >= 2 and (max(wt) - min(wt) < 0.05):
                print("WARN: witchTimeSec appears frozen; breathing wave may be static.")
        else:
            print("WARN: witchTimeSec not found in chain log; game may still be running old code.")
        if log_result["lines"] == 0:
            print("WARN: no [WITCH_STAGE2_CHAIN] lines found. Enable stage2DebugBreathOverlay and re-run game.")
        else:
            print("latest chain lines:")
            for line in log_result["chain_lines"]:
                print(line)
        if log_result["bad_uniform_lines"] > 0:
            failed = True
        if log_result["legacy_uniform_lines"] > 0:
            print("WARN: log contains truncated uniform flags. Rebuild/restart game to pick latest code.")

    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
