#!/usr/bin/env python3
"""크라켄 리그 리소스: 촉수 텍스처(기본·강화·발광), 아이템 아이콘, 효과음, 3인칭 모션.
실행 (프로젝트 루트): python3 tools/gen_kraken_assets.py   /  모션만: --anims"""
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


def rig_texture(disc, tube, claw, seed):
    W, H = 64, 32
    img = np.zeros((H, W, 3))
    n = noise(32, 64, 4)
    yy, xx = np.mgrid[0:32, 0:64]
    # 원판 테 [0,32): 금속 + 가장자리 하이라이트 + 볼트 홈
    d = np.array(disc, float)
    img[:, 0:32] = d * (0.82 + 0.3 * n[:, 0:32, None])
    img[(yy % 8 == 0) & (xx < 32)] *= 0.6
    img[(yy % 8 == 1) & (xx < 32)] = np.minimum(255, img[(yy % 8 == 1) & (xx < 32)] * 1.35)
    img[(xx % 8 == 4) & (yy % 8 == 4) & (xx < 32)] = d * 0.45
    # 관 [32,48): 어두운 강철 + 결
    t = np.array(tube, float)
    img[:, 32:48] = t * (0.85 + 0.25 * n[:, 32:48, None])
    img[:, 32:48][:, ::4] *= 0.75
    img[(yy % 4 == 0) & (xx >= 32) & (xx < 48)] *= 0.7
    # 집게 [48,64): 밝은 강철 + 모서리
    c = np.array(claw, float)
    img[:, 48:64] = c * (0.85 + 0.2 * n[:, 48:64, None])
    img[:, 48:64][::5] *= 0.65
    img[:, 52] *= 0.7
    img[:, 60] *= 0.7
    return np.dstack([np.clip(img, 0, 255), np.full((H, W), 255)]).astype(np.uint8)


def icons():
    plate = np.zeros((16, 16, 4), np.uint8)
    yy, xx = np.mgrid[0:16, 0:16]
    r = np.hypot(xx - 7.5, yy - 7.5)
    plate[(r < 7) & (r > 2.2)] = [150, 152, 160, 255]
    plate[(r < 7) & (r > 6)] = [90, 92, 100, 255]
    plate[(r < 3.2) & (r > 2.2)] = [190, 120, 90, 255]
    plate[(r < 5) & (r > 4.4) & ((xx + yy) % 3 == 0)] = [205, 208, 215, 255]
    arm = np.zeros((16, 16, 4), np.uint8)
    pts = [(2 + k * 0.9, 13 - 9 * np.sin(k / 12 * np.pi * 0.9)) for k in range(13)]
    for k, (x, y) in enumerate(pts):
        rad = 2.0 - k * 0.09
        m = np.hypot(xx - x, yy - y) < rad
        arm[m] = [130, 66, 52, 255] if k % 2 == 0 else [72, 74, 82, 255]
    arm[2:5, 12:15] = [170, 175, 185, 255]
    arm[3, 13] = [255, 40, 30, 255]
    return plate, arm


def make_sounds():
    s = {}
    s["kraken_deploy1"] = 0.7 * fit(sweep(1.1, 90, 420, 1.1), 1.2) + 0.6 * fit(sweep(1.1, 180, 840, 0.9), 1.2) + 0.7 * fit(clang(1.2, [320, 760], 0.12), 1.2) + 0.4 * crackle(1.2, 14, 90)
    s["kraken_retract1"] = 0.7 * fit(sweep(0.9, 420, 90, 0.9), 1.0) + 0.5 * fit(sweep(0.9, 840, 180, 0.7), 1.0) + 0.6 * fit(clang(1.0, [300, 700], 0.1), 1.0)
    s["kraken_step1"] = 1.2 * fit(thump(0.35, 150, 60, 0.06), 0.35) + 0.5 * fit(noise_burst(0.2, 0.04, lp=8, seed=91), 0.35) + 0.25 * fit(clang(0.35, [900], 0.05), 0.35)
    s["kraken_stab1"] = 1.0 * fit(noise_burst(0.3, 0.05, lp=5, seed=92), 0.4) + 0.8 * fit(clang(0.4, [620, 1400], 0.07), 0.4) + 0.8 * fit(thump(0.4, 200, 80, 0.06), 0.4)
    s["kraken_whip1"] = 1.0 * whoosh(0.45, False, 93) + 0.4 * fit(sweep(0.3, 700, 250, 0.08), 0.45)
    s["kraken_slam1"] = 2.0 * fit(thump(0.9, 110, 30, 0.25), 0.9) + 1.0 * fit(noise_burst(0.8, 0.25, lp=10, seed=94), 0.9) + 0.4 * fit(clang(0.9, [240, 520], 0.2), 0.9)
    s["kraken_grab1"] = 1.0 * fit(clang(0.45, [520, 1180, 1900], 0.08), 0.45) + 0.8 * fit(thump(0.45, 260, 90, 0.05), 0.45) + 0.3 * fit(sweep(0.3, 300, 600, 0.1), 0.45)
    s["kraken_throw1"] = 1.2 * whoosh(0.7, False, 95) + 0.6 * fit(sweep(0.6, 220, 80, 0.3), 0.7)
    s["kraken_sweep1"] = 0.8 * whoosh(0.9, False, 96) + 0.7 * fit(whoosh(0.6, False, 97), 0.9) + 0.5 * fit(sweep(0.9, 160, 520, 0.6), 0.9)
    s["kraken_servo1"] = 0.6 * fit(sweep(0.45, 260, 420, 0.45), 0.5) + 0.35 * fit(sweep(0.45, 520, 840, 0.4), 0.5)
    s["kraken_impact1"] = 2.0 * fit(thump(1.0, 95, 28, 0.3), 1.0) + 1.2 * fit(noise_burst(0.9, 0.3, lp=9, seed=98), 1.0) + 0.6 * fit(clang(1.0, [180, 410, 960], 0.3), 1.0)
    s["kraken_leap1"] = 1.6 * fit(thump(0.7, 120, 40, 0.15), 0.7) + 0.9 * whoosh(0.7, True, 99)
    s["kraken_spark1"] = 0.9 * crackle(0.7, 46, 100) + 0.4 * fit(noise_burst(0.7, 0.2, hp=3, seed=101), 0.7)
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


# 규칙: head 없음, 지속 자세에 다리 없음, 다리 ±0.12, 몸통 pitch ±0.14.
ANIMS = {
    # 전개: 두 팔을 활짝 벌리고 가슴을 편다 (촉수가 뒤에서 펼쳐짐)
    "deploy": (20, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.3, 0, 0.3), "leftArm": A(-0.3, 0, -0.3), "torso": {"pitch": 0.1, "yaw": 0.0}}),
        (6, "EASEOUTBACK", {"rightArm": A(-0.6, 0, 1.25), "leftArm": A(-0.6, 0, -1.25), "torso": {"pitch": -0.12},
                            "rightLeg": {"pitch": -0.06}, "leftLeg": {"pitch": 0.06}}),
        (14, "EASEINOUTSINE", {"rightArm": A(-0.4, 0, 0.9), "leftArm": A(-0.4, 0, -0.9), "torso": {"pitch": -0.06}}),
        (20, "EASEINOUTSINE", NL),
    ]),
    "retract": (14, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.4, 0, 0.6), "leftArm": A(-0.4, 0, -0.6), "torso": {"pitch": -0.05, "yaw": 0.0}}),
        (6, "EASEINOUTSINE", {"rightArm": A(-0.1, 0, 0.05), "leftArm": A(-0.1, 0, -0.05), "torso": {"pitch": 0.1}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    # 찌르기 지시: 촉수가 나가는 쪽 손으로 가리킴
    "strike": (10, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.9, 0.3, 0.3), "torso": {"yaw": 0.18, "pitch": 0.0}}),
        (2, "EASEOUTEXPO", {"rightArm": A(-1.55, -0.1, 0.0), "leftArm": A(-0.3, 0, -0.35), "torso": {"yaw": -0.2, "pitch": 0.06},
                            "rightLeg": {"pitch": -0.06}, "leftLeg": {"pitch": 0.06}}),
        (10, "EASEINOUTSINE", NL),
    ]),
    # 낚아채기: 손을 뻗었다 움켜쥐며 당김
    "grab": (14, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-1.5, 0.1, 0.0), "leftArm": A(-1.3, -0.2), "torso": {"pitch": 0.08, "yaw": 0.0}}),
        (4, "EASEINOUTSINE", {"rightArm": A(-1.6, 0.0), "leftArm": A(-1.4, -0.1), "torso": {"pitch": 0.1}}),
        (8, "EASEOUTQUAD", {"rightArm": A(-0.7, 0.35, 0.3), "leftArm": A(-0.6, -0.35, -0.3), "torso": {"pitch": -0.1},
                            "rightLeg": {"pitch": 0.08}, "leftLeg": {"pitch": -0.08}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    # 던지기: 두 팔로 밀어냄
    "throw": (14, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.4, 0.4, 0.4), "leftArm": A(-0.4, -0.4, -0.4), "torso": {"pitch": -0.12, "yaw": 0.0}}),
        (4, "EASEOUTEXPO", {"rightArm": A(-1.7, -0.2), "leftArm": A(-1.7, 0.2), "torso": {"pitch": 0.13},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    # 쓸어치기: 몸을 비틀며 팔을 크게
    "sweep": (16, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.5, 0, 1.2), "leftArm": A(-0.5, 0, -1.2), "torso": {"yaw": 0.5, "pitch": 0.0}}),
        (6, "EASEINOUTSINE", {"rightArm": A(-0.6, 0, 1.3), "leftArm": A(-0.6, 0, -1.3), "torso": {"yaw": -0.5},
                              "rightLeg": {"pitch": 0.1}, "leftLeg": {"pitch": -0.1}}),
        (16, "EASEINOUTSINE", NL),
    ]),
    "leap": (14, False, [
        (0, "EASEOUTEXPO", {"rightArm": A(0.5, 0, 0.35), "leftArm": A(0.5, 0, -0.35), "torso": {"pitch": 0.12, "yaw": 0.0},
                            "rightLeg": {"pitch": 0.12}, "leftLeg": {"pitch": 0.1}}),
        (8, "EASEINOUTSINE", {"rightArm": A(-0.4, 0, 0.6), "leftArm": A(-0.4, 0, -0.6), "torso": {"pitch": -0.06},
                              "rightLeg": {"pitch": -0.1}, "leftLeg": {"pitch": -0.12}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    # 떠서 걷기: 팔을 살짝 벌려 균형 (천천히 흔들림)
    "hover": (30, True, [
        (0, "EASEINOUTSINE", {"rightArm": A(-0.25, 0, 0.45), "leftArm": A(-0.25, 0, -0.45), "torso": {"pitch": -0.04, "yaw": 0.0}}),
        (15, "EASEINOUTSINE", {"rightArm": A(-0.35, 0, 0.55), "leftArm": A(-0.35, 0, -0.55), "torso": {"pitch": -0.06, "yaw": 0.04}}),
        (30, "EASEINOUTSINE", {"rightArm": A(-0.25, 0, 0.45), "leftArm": A(-0.25, 0, -0.45), "torso": {"pitch": -0.04, "yaw": 0.0}}),
    ]),
    # 벽 타기: 팔을 번갈아 위로
    "climb": (16, True, [
        (0, "EASEINOUTSINE", {"rightArm": A(-2.6, 0.1), "leftArm": A(-1.9, -0.1), "torso": {"pitch": 0.1, "yaw": 0.0}}),
        (8, "EASEINOUTSINE", {"rightArm": A(-1.9, 0.1), "leftArm": A(-2.6, -0.1), "torso": {"pitch": 0.1}}),
        (16, "EASEINOUTSINE", {"rightArm": A(-2.6, 0.1), "leftArm": A(-1.9, -0.1), "torso": {"pitch": 0.1, "yaw": 0.0}}),
    ]),
}


def make_animations():
    out = os.path.join(ASSETS, "player_animation")
    for f in os.listdir(out):
        if f.startswith("kraken_") and f.endswith(".json"):
            os.remove(os.path.join(out, f))
    count = 0
    for key, (end, loop, spec) in ANIMS.items():
        variants = [("", spec)] + ([("_l", mirror(spec))] if key == "strike" else [])
        for suffix, sp in variants:
            moves = []
            for tick, ease, parts in sp:
                for part, axes in parts.items():
                    assert part != "head"
                    if loop:
                        assert "Leg" not in part
                    if "Leg" in part:
                        assert abs(axes.get("pitch", 0)) <= 0.12
                    if part == "torso":
                        assert abs(axes.get("pitch", 0)) <= 0.14
                    moves.append({"tick": tick, "easing": ease, "turn": 0, part: axes})
            name = "kraken_" + key + suffix
            data = {"name": name, "author": "kraken", "description": "Kraken Rig motion",
                    "emote": {"beginTick": 0, "endTick": end, "stopTick": end if loop else end + 3, "isLoop": loop, "returnTick": 0,
                              "nsfw": False, "degrees": False, "moves": moves}}
            with open(os.path.join(out, name + ".json"), "w") as f:
                json.dump(data, f, indent=2)
            count += 1
    return count


if __name__ == "__main__":
    if "--anims" in sys.argv:
        print(make_animations())
        raise SystemExit
    tex = os.path.join(ASSETS, "textures/entity")
    Image.fromarray(rig_texture((128, 62, 50), (58, 60, 68), (150, 154, 164), 1), "RGBA").save(os.path.join(tex, "kraken_rig_base.png"))
    Image.fromarray(rig_texture((212, 166, 72), (66, 78, 96), (204, 208, 218), 2), "RGBA").save(os.path.join(tex, "kraken_rig_reinforced.png"))
    Image.fromarray(np.full((32, 64, 4), 255, np.uint8), "RGBA").save(os.path.join(tex, "kraken_rig_glow.png"))
    plate, arm = icons()
    Image.fromarray(plate, "RGBA").save(os.path.join(ASSETS, "textures/item/vertebra_plate.png"))
    Image.fromarray(arm, "RGBA").save(os.path.join(ASSETS, "textures/item/kraken_arm.png"))
    print(make_sounds(), make_animations())
