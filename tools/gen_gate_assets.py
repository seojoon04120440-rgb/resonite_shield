#!/usr/bin/env python3
"""관문 반지 리소스: 반지 텍스처(금속·천문반·발광), 재료 아이콘, 효과음, 3인칭 모션.
실행 (프로젝트 루트): python3 tools/gen_gate_assets.py   /  모션만: --anims"""
import json
import math
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_maul_assets import (ASSETS, SR, A, N, NL, crackle, fit, noise, noise_burst, sweep, thump, whoosh, clang)  # noqa: E402


def textures():
    W, H = 64, 32
    base = np.zeros((H, W, 3))
    glow = np.zeros((H, W))
    # 금속 [0,32): 데운 황동 + 줄무늬 결
    n = noise(32, 32, 4)
    yy, xx = np.mgrid[0:32, 0:32].astype(float)
    brass = np.stack([196 + 40 * n, 150 + 35 * n, 78 + 25 * n], -1)
    brass[(yy.astype(int) % 8) == 0] *= 0.72
    brass[:, :2] *= 0.8
    base[:, 0:32] = brass
    # 천문반 윗면 [32,64): 동심원 눈금 + 12방위 + 룬 점
    cy, cx = np.mgrid[0:32, 0:32].astype(float)
    r = np.hypot(cx - 15.5, cy - 15.5) / 16
    ang = np.arctan2(cy - 15.5, cx - 15.5)
    disc = np.stack([150 + 50 * n, 104 + 40 * n, 52 + 20 * n], -1)
    rings = (np.abs(r - 0.92) < 0.035) | (np.abs(r - 0.7) < 0.03) | (np.abs(r - 0.45) < 0.03)
    ticks = (np.abs(np.sin(ang * 12)) < 0.12) & (r > 0.72) & (r < 0.9)
    spokes = (np.abs(np.sin(ang * 4)) < 0.06) & (r > 0.45) & (r < 0.7)
    dots = (np.abs(np.sin(ang * 8)) > 0.97) & (np.abs(r - 0.57) < 0.06)
    mark = rings | ticks | spokes
    disc[mark] *= 0.45
    base[:, 32:64] = disc
    g = np.zeros((32, 32))
    g[ticks | dots | (np.abs(r - 0.92) < 0.03)] = 1.0
    g[spokes] = 0.6
    # 결정 (가운데)
    gem = r < 0.12
    base[:, 32:64][gem] = [255, 190, 90]
    g[gem] = 1.0
    glow[:, 32:64] = g
    b = np.dstack([np.clip(base, 0, 255), np.full((H, W), 255)]).astype(np.uint8)
    gl = np.clip(glow, 0, 1)
    gi = np.dstack([gl * 255, gl * 255, gl * 255, gl * 255]).astype(np.uint8)
    return b, gi


def icon(kind):
    img = np.zeros((16, 16, 4), np.uint8)
    yy, xx = np.mgrid[0:16, 0:16]
    if kind == "spark_shard":
        m = (np.abs(xx - 8) + np.abs(yy - 8) * 0.55) < 5
        img[m] = [255, 160, 40, 255]
        img[m & (xx < 8) & (yy < 8)] = [255, 220, 140, 255]
        img[m & (xx > 9)] = [210, 100, 20, 255]
        for p in ((2, 3), (13, 4), (3, 13), (12, 12)):
            img[p] = [255, 230, 160, 255]
    elif kind == "mystic_alloy_ingot":
        body = (yy >= 6) & (yy <= 11) & (xx >= 2 + (11 - yy) // 2) & (xx <= 13 - (11 - yy) // 2)
        top = (yy >= 5) & (yy <= 6) & (xx >= 5) & (xx <= 10)
        m = body | top
        img[m] = [198, 150, 70, 255]
        img[(yy == 6) & m] = [240, 205, 130, 255]
        img[(yy == 11) & m] = [120, 82, 34, 255]
        img[(yy == 8) & (xx >= 6) & (xx <= 9)] = [255, 120, 30, 255]
    else:  # astral_plate
        m = (np.hypot(xx - 7.5, yy - 7.5) < 6.6)
        img[m] = [190, 140, 66, 255]
        rr = np.hypot(xx - 7.5, yy - 7.5)
        img[m & (np.abs(rr - 4.5) < 0.6)] = [110, 76, 30, 255]
        img[m & (rr < 1.2)] = [255, 170, 60, 255]
        img[m & (rr > 5.9)] = [235, 196, 120, 255]
    return Image.fromarray(img, "RGBA")


def make_sounds():
    s = {}
    s["gate_spark1"] = 1.2 * crackle(0.5, 18, 21) + 0.3 * fit(sweep(0.5, 1800, 2600, 0.2), 0.5)
    s["gate_open1"] = 0.9 * whoosh(0.9, True, 22) + 0.9 * crackle(0.9, 26, 23) + 0.35 * fit(sweep(0.9, 300, 620, 0.6), 0.9)
    s["gate_cut1"] = 1.2 * fit(noise_burst(0.25, 0.05, hp=2, seed=24), 0.45) + 0.8 * crackle(0.45, 14, 25) + 0.6 * whoosh(0.45, False, 26)
    s["gate_slice1"] = 1.3 * fit(noise_burst(0.12, 0.03, hp=2, seed=27), 0.6) + 0.8 * fit(thump(0.6, 180, 60, 0.12), 0.6) \
        + 0.5 * fit(clang(0.6, [1400, 2300], 0.12), 0.6) + 0.5 * crackle(0.6, 10, 28)
    s["gate_warp1"] = 1.1 * whoosh(0.6, True, 29) + 0.5 * fit(sweep(0.6, 900, 200, 0.35), 0.6) + 0.5 * crackle(0.6, 10, 30)
    s["gate_reflect1"] = 0.8 * fit(clang(0.7, [880, 1320, 1980], 0.3), 0.7) + 0.7 * whoosh(0.7, False, 31) + 0.6 * crackle(0.7, 10, 32)
    s["gate_engrave1"] = 0.7 * fit(clang(1.2, [659, 988, 1319, 1976], 0.6), 1.2) + 0.5 * crackle(1.2, 12, 33)
    s["gate_close1"] = 1.0 * fit(noise_burst(0.2, 0.04, lp=4, seed=34), 0.5) + 0.7 * fit(sweep(0.5, 700, 120, 0.2), 0.5) + 0.6 * crackle(0.5, 10, 35)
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


# 반지는 왼손(leftArm)에 끼고 앞으로 내밀고, 오른손(rightArm)으로 원을 그린다. 규칙: head 없음, 다리 ±0.12, 몸통 pitch ±0.14.
def circle(t0, step, rad=0.55, base=(-1.45, 0.0)):
    out = []
    for k in range(9):
        a = k / 8 * math.tau
        out.append((t0 + k * step, "LINEAR", {"rightArm": A(base[0] + rad * math.sin(a), base[1] + rad * 0.8 * math.cos(a), 0.0),
                                             "leftArm": A(-1.5, -0.35, 0.0), "torso": {"yaw": -0.1, "pitch": 0.0}}))
    return out


ANIMS = {
    "draw": (24, circle(0, 2) + [(24, "EASEINOUTSINE", N)]),
    "gate": (34, [(0, "EASEOUTQUAD", {"rightArm": A(-1.2, 0.3), "leftArm": A(-1.2, -0.3), "torso": {"yaw": 0.0, "pitch": 0.0}})]
             + [(2 + k * 3, "LINEAR", {"rightArm": A(-1.6 + 0.9 * math.sin(k / 8 * math.tau), -0.2 + 0.8 * math.cos(k / 8 * math.tau)),
                                       "leftArm": A(-1.6 - 0.9 * math.sin(k / 8 * math.tau), 0.2 - 0.8 * math.cos(k / 8 * math.tau)),
                                       "torso": {"pitch": -0.04}}) for k in range(9)]
             + [(34, "EASEINOUTSINE", N)]),
    "cut": (12, [
        (0, "EASEOUTQUAD", {"rightArm": A(-2.4, 0.7, 0.2), "leftArm": A(-1.4, -0.35), "torso": {"yaw": 0.25, "pitch": 0.0}}),
        (3, "EASEOUTEXPO", {"rightArm": A(-0.9, -0.75, -0.2), "torso": {"yaw": -0.3, "pitch": 0.08}, "rightLeg": {"pitch": -0.1}, "leftLeg": {"pitch": 0.08}}),
        (12, "EASEINOUTSINE", NL),
    ]),
    "shutter": (16, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.9, 0.2), "leftArm": A(-0.9, -0.2), "torso": {"pitch": 0.0, "yaw": 0.0}}),
        (2, "EASEOUTEXPO", {"rightArm": A(-1.62, -0.25, -0.1), "leftArm": A(-1.62, 0.25, 0.1), "torso": {"pitch": 0.06},
                            "rightLeg": {"pitch": -0.1}, "leftLeg": {"pitch": 0.1}}),
        (9, "LINEAR", {"rightArm": A(-1.6, -0.25, -0.1), "leftArm": A(-1.6, 0.25, 0.1), "torso": {"pitch": 0.06}}),
        (16, "EASEINOUTSINE", NL),
    ]),
    "step": (10, [
        (0, "EASEOUTQUAD", {"rightArm": A(0.4, 0.0, 0.3), "leftArm": A(-1.5, -0.3), "torso": {"pitch": 0.12, "yaw": 0.0},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
        (10, "EASEINOUTSINE", NL),
    ]),
    "close": (12, [
        (0, "EASEOUTQUAD", {"rightArm": A(-1.5, 0.4, 0.2), "leftArm": A(-1.5, -0.35), "torso": {"yaw": 0.0, "pitch": 0.0}}),
        (3, "EASEOUTEXPO", {"rightArm": A(-1.2, -0.15), "leftArm": A(-1.0, -0.1), "torso": {"pitch": 0.05}}),
        (12, "EASEINOUTSINE", N),
    ]),
}


def make_animations():
    out = os.path.join(ASSETS, "player_animation")
    for f in os.listdir(out):
        if f.startswith("gate_") and f.endswith(".json"):
            os.remove(os.path.join(out, f))
    for key, (end, spec) in ANIMS.items():
        moves = []
        for tick, ease, parts in spec:
            for part, axes in parts.items():
                assert part != "head"
                moves.append({"tick": tick, "easing": ease, "turn": 0, part: axes})
        name = "gate_" + key
        data = {"name": name, "author": "gate_ring", "description": "Gate Ring motion",
                "emote": {"beginTick": 0, "endTick": end, "stopTick": end + 3, "isLoop": False, "returnTick": 0,
                          "nsfw": False, "degrees": False, "moves": moves}}
        with open(os.path.join(out, name + ".json"), "w") as f:
            json.dump(data, f, indent=2)
    return len(ANIMS)


if __name__ == "__main__":
    if "--anims" in sys.argv:
        print(make_animations())
        raise SystemExit
    b, g = textures()
    Image.fromarray(b, "RGBA").save(os.path.join(ASSETS, "textures/entity/gate_ring_base.png"))
    Image.fromarray(g, "RGBA").save(os.path.join(ASSETS, "textures/entity/gate_ring_glow.png"))
    for k in ("spark_shard", "mystic_alloy_ingot", "astral_plate"):
        icon(k).save(os.path.join(ASSETS, "textures/item", k + ".png"))
    print(make_sounds(), make_animations())
