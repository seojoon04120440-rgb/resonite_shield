#!/usr/bin/env python3
"""진동 건틀릿 리소스: 건틀릿 텍스처(금속·방사기·코어 + 발광), 운석 코어 블록 텍스처, 외계 코어 파편 아이콘, 효과음, 3인칭 모션.
실행 (프로젝트 루트): python3 tools/gen_tremor_assets.py   /  모션만: --anims"""
import json
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_maul_assets import (ASSETS, SR, A, N, NL, crackle, fit, noise, noise_burst, sweep, thump, whoosh, clang, mirror)  # noqa: E402


def textures():
    W, H = 64, 32
    base = np.zeros((H, W, 3))
    glow = np.zeros((H, W))
    yy, xx = np.mgrid[0:32, 0:32].astype(float)
    n = noise(32, 32, 4)
    metal = np.stack([62 + 30 * n, 66 + 30 * n, 74 + 32 * n], -1)
    metal[(yy.astype(int) % 5) == 0] *= 0.6                       # 판 이음새
    stripe = (yy.astype(int) % 10 == 7)
    metal[stripe] = [210, 150, 40]                                  # 호박색 경고 띠
    metal[(xx.astype(int) % 8 == 3) & (yy.astype(int) % 5 == 2)] = [150, 156, 168]   # 리벳
    base[:, 0:32] = metal
    glow[:, 0:32][stripe] = 0.35
    # 방사기 [32,48): 바깥 금속 → 안쪽 발광 원판
    em = np.zeros((32, 16, 3))
    for v in range(32):
        t = v / 31
        em[v] = [80 + 40 * t, 88 + 60 * t, 100 + 90 * t] if t < 0.7 else [180, 235, 255]
        glow[v, 32:48] = 0.0 if t < 0.55 else min(1.0, (t - 0.55) * 3)
    em[:, ::4] *= 0.75
    base[:, 32:48] = em
    # 코어 [48,64): 외계 코어 (청록 결정 + 어두운 집)
    for v in range(32):
        t = v / 31
        base[v, 48:64] = [40, 44, 54] if t < 0.35 else [90, 230, 255]
        glow[v, 48:64] = 0 if t < 0.35 else 0.9
    b = np.dstack([np.clip(base, 0, 255), np.full((H, W), 255)]).astype(np.uint8)
    g = np.clip(glow, 0, 1)
    gi = np.dstack([g * 255, g * 255, g * 255, g * 255]).astype(np.uint8)

    # 운석 코어 블록 16x16: 거친 흑암 + 청록 발광 맥
    r = np.random.default_rng(7)
    core = np.zeros((16, 16, 4), np.uint8)
    nn = noise(16, 16, 3)
    for y in range(16):
        for x in range(16):
            v = 30 + 35 * nn[y, x] + r.integers(-6, 6)
            core[y, x] = [v, v, v + 8, 255]
    for (x0, y0, x1, y1) in ((1, 3, 14, 11), (4, 14, 12, 2), (0, 8, 7, 15)):
        for k in range(30):
            t = k / 29
            x, y = int(round(x0 + (x1 - x0) * t)), int(round(y0 + (y1 - y0) * t))
            core[y, x] = [90, 230, 255, 255]
    shard = np.zeros((16, 16, 4), np.uint8)
    sy, sx = np.mgrid[0:16, 0:16]
    m = (np.abs(sx - 8) * 1.3 + np.abs(sy - 8) * 0.7) < 6
    shard[m] = [70, 200, 235, 255]
    shard[m & (sx < 8) & (sy < 8)] = [190, 250, 255, 255]
    shard[m & (sx > 9)] = [30, 120, 160, 255]
    return b, gi, core, shard


def make_sounds():
    s = {}
    s["tremor_meteor_hum1"] = 0.8 * fit(sweep(1.6, 55, 62, 1.6), 1.6) + 0.3 * fit(sweep(1.6, 110, 118, 1.4), 1.6) + 0.3 * crackle(1.6, 8, 40)
    s["tremor_extract_charge1"] = 0.7 * fit(sweep(0.9, 80, 420, 0.9), 0.9) + 0.4 * fit(sweep(0.9, 160, 840, 0.8), 0.9) + 0.6 * crackle(0.9, 20, 41)
    s["tremor_extract_burst1"] = 1.8 * fit(thump(1.6, 100, 28, 0.5), 1.6) + 1.1 * fit(noise_burst(1.3, 0.35, lp=12, seed=42), 1.6) + 0.8 * crackle(1.6, 24, 43)
    s["tremor_blast1"] = 1.3 * fit(thump(0.5, 220, 70, 0.09), 0.5) + 0.8 * whoosh(0.5, False, 44) + 0.5 * fit(sweep(0.5, 600, 150, 0.15), 0.5)
    s["tremor_charge1"] = 0.9 * fit(sweep(0.8, 70, 90, 0.8), 0.8) + 0.5 * fit(sweep(0.8, 140, 180, 0.6), 0.8) + 0.3 * crackle(0.8, 8, 45)
    s["tremor_mega1"] = 2.0 * fit(thump(1.8, 90, 24, 0.55), 1.8) + 1.0 * fit(noise_burst(1.4, 0.4, lp=16, seed=46), 1.8) + 0.6 * whoosh(1.8, False, 47)
    s["tremor_recoil1"] = 1.2 * fit(thump(0.6, 160, 60, 0.12), 0.6) + 0.9 * whoosh(0.6, True, 48)
    s["tremor_punch1"] = 1.5 * fit(thump(0.45, 180, 55, 0.08), 0.45) + 0.6 * fit(noise_burst(0.08, 0.01, hp=3, seed=49), 0.45) + 0.4 * crackle(0.45, 6, 50)
    s["tremor_slam1"] = 2.0 * fit(thump(1.5, 85, 22, 0.5), 1.5) + 1.2 * fit(noise_burst(1.3, 0.4, lp=14, seed=51), 1.5) + 0.6 * fit(clang(1.5, [140, 330], 0.5), 1.5)
    out = os.path.join(ASSETS, "sounds")
    tmp = tempfile.mkdtemp()
    for name, x in s.items():
        x = x / (np.max(np.abs(x)) + 1e-9) * 0.89
        f = int(SR * 0.01)
        x[-f:] *= np.linspace(1, 0, f)
        wav = os.path.join(tmp, name + ".wav")
        with wave.open(wav, "wb") as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
            w.writeframes((x * 32767).astype(np.int16).tobytes())
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-c:a", "libvorbis", "-q:a", "5",
                        os.path.join(out, name + ".ogg")], check=True)
    return sorted(s)


# 건틀릿은 오른팔 기준 (왼팔이면 _l 반전). 규칙: head 없음, 지속 자세에 다리 없음, 다리 ±0.12, 몸통 pitch ±0.14.
ANIMS = {
    "blast": (12, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-1.2, 0.2), "leftArm": A(-0.3, 0.1), "torso": {"yaw": 0.15, "pitch": 0.0}}),
        (2, "EASEOUTEXPO", {"rightArm": A(-1.62, -0.05), "torso": {"yaw": -0.2, "pitch": 0.05}, "rightLeg": {"pitch": -0.08}, "leftLeg": {"pitch": 0.08}}),
        (4, "EASEOUTQUAD", {"rightArm": A(-1.85, 0.0), "torso": {"yaw": -0.1, "pitch": -0.06}}),   # 반동으로 튀어 오름
        (12, "EASEINOUTSINE", NL),
    ]),
    "mega": (18, False, [
        (0, "LINEAR", {"rightArm": A(-1.55, 0.0), "leftArm": A(-1.25, -0.55, 0.2), "torso": {"yaw": 0.1, "pitch": 0.0}}),
        (2, "EASEOUTEXPO", {"rightArm": A(-1.6, -0.1), "leftArm": A(-1.3, -0.5, 0.2), "torso": {"yaw": -0.25, "pitch": 0.1},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
        (5, "EASEOUTQUAD", {"rightArm": A(-2.05, 0.1), "leftArm": A(-0.9, -0.3), "torso": {"yaw": -0.05, "pitch": -0.12}}),
        (18, "EASEINOUTSINE", NL),
    ]),
    "recoil": (14, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.3, 0.1, 0.1), "leftArm": A(-0.4, 0, -0.5), "torso": {"pitch": 0.1, "yaw": 0.0},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": -0.12}}),
        (5, "EASEOUTQUAD", {"rightArm": A(0.3, 0.1, 0.3), "leftArm": A(0.2, 0, -0.6), "torso": {"pitch": -0.1},
                            "rightLeg": {"pitch": 0.1}, "leftLeg": {"pitch": 0.06}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    "slam": (20, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-2.9, 0.1, 0.1), "leftArm": A(-0.4, 0, -0.5), "torso": {"pitch": -0.1, "yaw": 0.0}}),
        (4, "EASEINCUBIC", {"rightArm": A(-0.3, 0.1), "leftArm": A(-0.2, 0, -0.6), "torso": {"pitch": 0.14},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
        (20, "LINEAR", {"rightArm": A(-0.3, 0.1), "leftArm": A(-0.2, 0, -0.6), "torso": {"pitch": 0.14}}),
    ]),
    "slam_land": (14, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.2, 0.1, 0.3), "leftArm": A(-0.3, 0, -0.6), "torso": {"pitch": 0.14, "yaw": 0.0},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    "punch": (10, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.5, 0.45), "torso": {"yaw": 0.3, "pitch": 0.0}}),
        (2, "EASEOUTEXPO", {"rightArm": A(-1.6, -0.15), "torso": {"yaw": -0.4, "pitch": 0.08}, "rightLeg": {"pitch": -0.1}, "leftLeg": {"pitch": 0.08}}),
        (10, "EASEINOUTSINE", NL),
    ]),
    # 지속 자세: 건틀릿 팔을 앞으로 곧게, 다른 손으로 팔뚝을 받친다 (진동에 떨리듯 미세하게 흔들림)
    "charge": (8, True, [
        (0, "LINEAR", {"rightArm": A(-1.55, 0.0), "leftArm": A(-1.25, -0.55, 0.2), "torso": {"yaw": 0.1, "pitch": 0.0}}),
        (2, "LINEAR", {"rightArm": A(-1.58, 0.02), "leftArm": A(-1.27, -0.53, 0.2), "torso": {"yaw": 0.11}}),
        (4, "LINEAR", {"rightArm": A(-1.53, -0.02), "leftArm": A(-1.24, -0.56, 0.2), "torso": {"yaw": 0.09}}),
        (6, "LINEAR", {"rightArm": A(-1.57, 0.01), "leftArm": A(-1.26, -0.54, 0.2), "torso": {"yaw": 0.1}}),
        (8, "LINEAR", {"rightArm": A(-1.55, 0.0), "leftArm": A(-1.25, -0.55, 0.2), "torso": {"yaw": 0.1, "pitch": 0.0}}),
    ]),
}


def make_animations():
    out = os.path.join(ASSETS, "player_animation")
    for f in os.listdir(out):
        if f.startswith("tremor_") and f.endswith(".json"):
            os.remove(os.path.join(out, f))
    for key, (end, loop, spec) in ANIMS.items():
        for suffix, sp in (("", spec), ("_l", mirror(spec))):
            moves = []
            for tick, ease, parts in sp:
                for part, axes in parts.items():
                    assert part != "head"
                    if loop:
                        assert "Leg" not in part
                    moves.append({"tick": tick, "easing": ease, "turn": 0, part: axes})
            name = "tremor_" + key + suffix
            data = {"name": name, "author": "tremor", "description": "Tremor Gauntlet motion",
                    "emote": {"beginTick": 0, "endTick": end, "stopTick": end if loop else end + 3, "isLoop": loop, "returnTick": 0,
                              "nsfw": False, "degrees": False, "moves": moves}}
            with open(os.path.join(out, name + ".json"), "w") as f:
                json.dump(data, f, indent=2)
    return len(ANIMS) * 2


if __name__ == "__main__":
    if "--anims" in sys.argv:
        print(make_animations())
        raise SystemExit
    b, g, core, shard = textures()
    Image.fromarray(b, "RGBA").save(os.path.join(ASSETS, "textures/entity/tremor_gauntlet_base.png"))
    Image.fromarray(g, "RGBA").save(os.path.join(ASSETS, "textures/entity/tremor_gauntlet_glow.png"))
    os.makedirs(os.path.join(ASSETS, "textures/block"), exist_ok=True)
    Image.fromarray(core, "RGBA").save(os.path.join(ASSETS, "textures/block/meteor_core.png"))
    Image.fromarray(shard, "RGBA").save(os.path.join(ASSETS, "textures/item/xeno_core_shard.png"))
    print(make_sounds(), make_animations())
