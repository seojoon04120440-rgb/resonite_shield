#!/usr/bin/env python3
"""스카이호크 리소스: 날개·팩·블래스터·드론 공용 텍스처, 부품 아이콘, 효과음, 3인칭 모션, 아이템 모델, 레시피, 언어.
실행 (프로젝트 루트): python3 tools/gen_skyhawk_assets.py   /  모션만: --anims"""
import json
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_maul_assets import (ASSETS, SR, A, noise, noise_burst, sweep, thump, whoosh, clang, crackle, fit)  # noqa: E402

DATA = os.path.join(os.path.dirname(ASSETS), "..", "data", "hero_arsenal")


# ─────────────────────────── 텍스처 ───────────────────────────
def wings_texture():
    W = H = 64
    img = np.zeros((H, W, 4))
    img[..., 3] = 255
    n = noise(H, W, 3)
    yy, xx = np.mgrid[0:H, 0:W]

    def fill(u0, v0, u1, v1, rgb, var=10):
        for c in range(3):
            img[v0:v1, u0:u1, c] = rgb[c] + var * n[v0:v1, u0:u1]

    # 팩 (건메탈) + 판 이음선 + 볼트
    fill(0, 0, 16, 32, (58, 60, 67), 9)
    for v in (9, 21):
        img[v, 0:16, 0:3] = 34
        img[v + 1, 0:16, 0:3] = 84
    img[0:32, 8, 0:3] = 36
    for (u, v) in ((2, 3), (13, 3), (2, 27), (13, 27), (2, 15), (13, 15)):
        img[v, u, 0:3] = 120
    img[0, 0:16, 0:3] = 92
    # 팩 모서리 (밝은 금속, 위쪽 반사)
    fill(0, 32, 16, 48, (98, 101, 108), 8)
    img[32:34, 0:16, 0:3] += 30
    img[46:48, 0:16, 0:3] -= 22
    # 어두운 홈
    fill(0, 48, 16, 64, (28, 29, 33), 5)
    # 깃판 (은회색, 가운데가 밝은 솔질 금속 + 가장자리 선 + 판 마디선)
    for v in range(64):
        for u in range(16, 32):
            t = (u - 16) / 15
            base = 196 + 28 * (1 - abs(t - 0.45) * 2) + 6 * np.sin(v * 2.1 + u * 0.3)
            img[v, u, 0:3] = (base - 6, base - 1, base + 6)
    img[:, 16, 0:3] = 92
    img[:, 17, 0:3] = 128
    img[:, 31, 0:3] = 96
    for v in (15, 31, 47):
        img[v, 18:31, 0:3] = (120, 126, 138)
        img[v + 1, 18:31, 0:3] = 235
    img[0:6, 16:32, 0:3] -= 45
    img[:, 23, 0:3] -= 12
    # 뼈대 (중간 회색 + 갈비 홈 + 볼트)
    fill(32, 0, 40, 32, (118, 121, 129), 7)
    for v in range(2, 32, 5):
        img[v, 32:40, 0:3] = 82
    img[0:32, 32, 0:3] = 92
    img[0:32, 39, 0:3] = 92
    # 관절 (어두운 금속 + 고리선)
    fill(32, 32, 40, 64, (64, 66, 72), 6)
    for v in range(34, 64, 6):
        img[v, 32:40, 0:3] = 100
    # 끈 (검은 웨빙 + 박음질)
    fill(40, 0, 48, 64, (27, 27, 30), 5)
    img[:, 41, 0:3] = 52
    img[:, 46, 0:3] = 52
    img[(yy % 3 == 0) & (xx >= 42) & (xx < 46), 0:3] = 34
    # 붉은 표시등 (발광 레이어용: 밝게)
    for v in range(16):
        for u in range(48, 56):
            d = abs(v - 7.5) / 8 + abs(u - 51.5) / 6
            img[v, u, 0:3] = (255, 60 + 110 * max(0, 1 - d), 40 + 90 * max(0, 1 - d))
    # 분사구 안쪽 (가운데 어둡고 가장자리 열)
    for v in range(16, 32):
        for u in range(48, 56):
            d = np.hypot(u - 51.5, v - 23.5) / 5.5
            img[v, u, 0:3] = (20 + 60 * d, 20 + 30 * d, 22 + 18 * d)
    # 버클 (은색)
    fill(48, 32, 56, 48, (168, 170, 176), 6)
    img[32, 48:56, 0:3] = 220
    fill(48, 48, 56, 64, (90, 92, 98), 6)
    # 붉은 칠
    fill(56, 0, 64, 32, (150, 26, 24), 8)
    img[0, 56:64, 0:3] = (200, 60, 50)
    # 총기 폴리머 (검정)
    fill(56, 32, 64, 64, (34, 34, 38), 4)
    img[(yy % 2 == 0) & (xx % 2 == 0) & (xx >= 56) & (yy >= 32), 0:3] -= 4
    return np.clip(img, 0, 255).astype(np.uint8)


def icons():
    blade = np.zeros((16, 16, 4), np.uint8)
    # 대각선 칼날형 깃판: 각진 끝, 가운데 골
    for k in range(13):
        x, y = 2 + k * 0.85, 13 - k * 0.85
        for w in range(-2, 3):
            xi, yi = int(round(x + w * 0.7)), int(round(y + w * 0.7))
            if 0 <= xi < 16 and 0 <= yi < 16:
                edge = abs(w) == 2
                blade[yi, xi] = (120, 124, 132, 255) if edge else ((205, 208, 216, 255) if w == 0 else (170, 174, 182, 255))
    blade[2, 13] = blade[1, 13] = (120, 124, 132, 255)
    thr = np.zeros((16, 16, 4), np.uint8)
    yy, xx = np.mgrid[0:16, 0:16]
    body = (np.abs(xx - 7.5) < 4) & (yy >= 2) & (yy <= 10)
    thr[body] = (70, 72, 80, 255)
    thr[body & (np.abs(xx - 7.5) > 3)] = (40, 41, 46, 255)
    thr[(yy == 4) & body] = (170, 140, 60, 255)
    nozzle = (np.abs(xx - 7.5) < 3 - (yy - 11) * 0.3) & (yy >= 11) & (yy <= 13)
    thr[nozzle] = (110, 112, 120, 255)
    thr[(yy == 14) & (np.abs(xx - 7.5) < 2)] = (255, 150, 60, 255)
    thr[(yy == 15) & (np.abs(xx - 7.5) < 1)] = (255, 220, 140, 255)
    thr[(yy == 7) & (np.abs(xx - 7.5) < 1.5)] = (255, 50, 30, 255)
    return blade, thr


# ─────────────────────────── 소리 ───────────────────────────
def clicks(dur, times, freq=2600, seed=40):
    x = np.zeros(int(SR * dur))
    for i, t in enumerate(times):
        c = fit(clang(0.06, [freq * (1 + 0.06 * (i % 3)), freq * 1.9], 0.012, seed + i), 0.06) * 0.7
        c += fit(noise_burst(0.03, 0.006, hp=3, seed=seed + 50 + i), 0.06) * 0.5
        s = int(SR * t)
        x[s:s + len(c)] += c[:len(x) - s]
    return x


def servo(dur, f0, f1, seed=3):
    n = int(SR * dur)
    f = np.linspace(f0, f1, n)
    ph = np.cumsum(f) / SR * 2 * np.pi
    x = np.sin(ph) * 0.5 + np.sin(ph * 2.01) * 0.25 + np.sign(np.sin(ph * 0.5)) * 0.08
    e = np.sin(np.linspace(0, np.pi, n)) ** 0.6
    return x * e


def loopify(x, fade=0.25):
    f = int(SR * fade)
    r = np.linspace(0, 1, f)
    head = x[:f] * r + x[-f:] * (1 - r)
    return np.concatenate([head, x[f:-f]])


def lowpass(x, k):
    return np.convolve(x, np.ones(k) / k, mode="same")


def make_sounds():
    s = {}
    loops = set()
    s["skyhawk_deploy1"] = (0.8 * fit(servo(0.9, 280, 900), 1.1) + clicks(1.1, [0.05, 0.16, 0.25, 0.33, 0.4, 0.46, 0.52, 0.57, 0.62, 0.67, 0.71], seed=60)
                            + 1.1 * np.concatenate([np.zeros(int(SR * 0.78)), fit(thump(0.3, 160, 60, 0.07), 0.32)])
                            + 0.5 * whoosh(1.1, True, 61))
    s["skyhawk_fold1"] = (0.8 * fit(servo(0.7, 800, 260), 0.9) + clicks(0.9, [0.02, 0.08, 0.14, 0.2, 0.27, 0.35, 0.44], seed=70)
                          + 1.0 * np.concatenate([np.zeros(int(SR * 0.6)), fit(thump(0.3, 120, 50, 0.06), 0.3)]))
    r = np.random.default_rng(80)
    n = int(SR * 2.4)
    t = np.arange(n) / SR
    rumble = lowpass(r.standard_normal(n), 30) * 1.6 + lowpass(r.standard_normal(n), 6) * 0.35
    hum = np.sin(2 * np.pi * 58 * t) * 0.35 + np.sin(2 * np.pi * 116 * t + 0.4) * 0.15
    s["skyhawk_jet_loop1"] = loopify((rumble + hum) * (1 + 0.08 * np.sin(2 * np.pi * 3 * t)))
    loops.add("skyhawk_jet_loop1")
    wind = lowpass(r.standard_normal(n), 12) - lowpass(r.standard_normal(n), 60) * 0.5
    s["skyhawk_wind_loop1"] = loopify(wind * (0.8 + 0.2 * np.sin(2 * np.pi * 0.83 * t) + 0.1 * np.sin(2 * np.pi * 2.1 * t)))
    loops.add("skyhawk_wind_loop1")
    s["skyhawk_boost1"] = (1.2 * fit(noise_burst(1.0, 0.45, lp=10, seed=81), 1.0) * np.linspace(0.4, 1, int(SR * 1.0))
                           + 1.0 * fit(thump(0.5, 110, 45, 0.12), 1.0) + 0.6 * whoosh(1.0, True, 82))
    s["skyhawk_hop1"] = 1.2 * fit(thump(0.4, 130, 50, 0.08), 0.6) + 1.0 * fit(noise_burst(0.6, 0.16, lp=8, seed=83), 0.6)
    s["skyhawk_slam1"] = (2.0 * fit(thump(1.0, 120, 34, 0.2), 1.2) + 0.9 * crackle(1.2, 40, 84)
                          + 1.0 * fit(noise_burst(1.0, 0.25, lp=14, seed=85), 1.2) + 0.5 * whoosh(1.2, False, 86))
    s["skyhawk_guard_hit1"] = 1.0 * fit(clang(0.6, [620, 1240, 1930, 2710], 0.12, 87), 0.6) + 0.6 * fit(noise_burst(0.08, 0.02, hp=3, seed=88), 0.6)
    s["skyhawk_guard_on1"] = clicks(0.45, [0.0, 0.05, 0.1, 0.16, 0.22], freq=1900, seed=90) + 0.5 * fit(servo(0.35, 500, 300), 0.45)
    for i in range(3):
        x = (1.0 * fit(noise_burst(0.12, 0.018, hp=2, seed=100 + i), 0.2) + 0.7 * fit(sweep(0.1, 2100 - i * 150, 380, 0.03), 0.2)
             + 0.9 * fit(thump(0.12, 220, 80, 0.025), 0.2))
        s[f"skyhawk_shot{i + 1}"] = x
    s["skyhawk_overheat1"] = 1.0 * fit(noise_burst(1.1, 0.5, hp=2, seed=110), 1.1) + 0.5 * fit(clang(0.5, [3100, 4200], 0.1, 111), 1.1)
    s["skyhawk_drone_launch1"] = 0.8 * fit(servo(0.7, 400, 1600), 0.8) + 0.6 * whoosh(0.8, True, 112) + 0.4 * clicks(0.8, [0.02, 0.06], seed=113)
    s["skyhawk_drone_recall1"] = 0.8 * fit(servo(0.6, 1500, 400), 0.7) + 0.5 * clicks(0.7, [0.55, 0.6], seed=114)
    s["skyhawk_drone_pulse1"] = 1.0 * fit(sweep(0.25, 1600, 280, 0.08), 0.3) + 0.5 * crackle(0.3, 10, 115) + 0.4 * fit(thump(0.15, 300, 120, 0.03), 0.3)
    tb = np.arange(int(SR * 1.2)) / SR
    buzz = (np.sin(2 * np.pi * 190 * tb) + 0.5 * np.sin(2 * np.pi * 380 * tb) + 0.25 * np.sin(2 * np.pi * 570 * tb)) * (1 + 0.3 * np.sin(2 * np.pi * 23 * tb))
    s["skyhawk_drone_hum1"] = buzz * np.sin(np.linspace(0, np.pi, len(tb))) ** 0.4
    s["skyhawk_equip1"] = 0.9 * fit(clang(0.3, [900, 1700], 0.05, 116), 0.4) + 0.6 * fit(noise_burst(0.2, 0.05, lp=4, seed=117), 0.4)
    out = os.path.join(ASSETS, "sounds")
    tmp = tempfile.mkdtemp()
    for name, x in s.items():
        x = x / (np.max(np.abs(x)) + 1e-9) * 0.89
        if name not in loops:
            f = int(SR * 0.01)
            x[-f:] *= np.linspace(1, 0, f)
        wav = os.path.join(tmp, name + ".wav")
        with wave.open(wav, "wb") as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
            w.writeframes((x * 32767).astype(np.int16).tobytes())
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-c:a", "libvorbis", "-q:a", "5",
                        os.path.join(out, name + ".ogg")], check=True)
    return sorted(s)


SOUND_EVENTS = {
    "deploy": ["skyhawk_deploy1"], "fold": ["skyhawk_fold1"], "jet_loop": ["skyhawk_jet_loop1"], "wind_loop": ["skyhawk_wind_loop1"],
    "boost": ["skyhawk_boost1"], "hop": ["skyhawk_hop1"], "slam": ["skyhawk_slam1"], "guard_hit": ["skyhawk_guard_hit1"],
    "guard_on": ["skyhawk_guard_on1"], "shot": ["skyhawk_shot1", "skyhawk_shot2", "skyhawk_shot3"], "overheat": ["skyhawk_overheat1"],
    "drone_launch": ["skyhawk_drone_launch1"], "drone_recall": ["skyhawk_drone_recall1"], "drone_pulse": ["skyhawk_drone_pulse1"],
    "drone_hum": ["skyhawk_drone_hum1"], "equip": ["skyhawk_equip1"],
}


def sounds_json():
    p = os.path.join(ASSETS, "sounds.json")
    d = json.load(open(p))
    for k, files in SOUND_EVENTS.items():
        d["skyhawk." + k] = {"subtitle": "subtitles.skyhawk." + k, "sounds": ["hero_arsenal:" + f for f in files]}
    with open(p, "w") as f:
        json.dump(d, f, indent=2, ensure_ascii=False)


# ─────────────────────────── 모션 ───────────────────────────
# 규칙: head 없음, 몸통 pitch ±0.14. 공중 전용 지속 자세는 다리 허용 (땅에선 재생하지 않는다).
# 동작(deploy 등)의 다리는 ±0.12.
def L(p, y=0.0, r=0.0):
    return {"pitch": p, "yaw": y, "roll": r}


NL = {"rightArm": A(0), "leftArm": A(0), "torso": {"yaw": 0.0, "pitch": 0.0}, "rightLeg": {"pitch": 0.0}, "leftLeg": {"pitch": 0.0}}

AIR = {
    # 활공: 두 팔을 몸 옆으로 붙여 뒤로 (조종 손잡이), 다리는 모아 곧게
    "glide": [
        (0, "EASEINOUTSINE", {"rightArm": A(0.22, 0.0, 0.38), "leftArm": A(0.22, 0.0, -0.38), "torso": {"pitch": 0.0, "yaw": 0.0},
                              "rightLeg": L(0.05, 0, 0.03), "leftLeg": L(0.05, 0, -0.03)}),
        (20, "EASEINOUTSINE", {"rightArm": A(0.28, 0.0, 0.42), "leftArm": A(0.28, 0.0, -0.42), "torso": {"pitch": 0.0},
                               "rightLeg": L(0.1, 0, 0.03), "leftLeg": L(0.02, 0, -0.03)}),
        (40, "EASEINOUTSINE", {"rightArm": A(0.22, 0.0, 0.38), "leftArm": A(0.22, 0.0, -0.38), "torso": {"pitch": 0.0, "yaw": 0.0},
                               "rightLeg": L(0.05, 0, 0.03), "leftLeg": L(0.05, 0, -0.03)}),
    ],
    # 제트 가속: 팔을 뒤로 바짝 붙이고 다리를 곧게
    "boost": [
        (0, "LINEAR", {"rightArm": A(0.55, 0.0, 0.16), "leftArm": A(0.55, 0.0, -0.16), "torso": {"pitch": 0.0, "yaw": 0.0},
                       "rightLeg": L(0.0, 0, 0.0), "leftLeg": L(0.0, 0, 0.0)}),
        (3, "LINEAR", {"rightArm": A(0.58, 0.0, 0.18), "leftArm": A(0.53, 0.0, -0.15), "torso": {"pitch": 0.0}}),
        (6, "LINEAR", {"rightArm": A(0.55, 0.0, 0.16), "leftArm": A(0.55, 0.0, -0.16), "torso": {"pitch": 0.0, "yaw": 0.0},
                       "rightLeg": L(0.0, 0, 0.0), "leftLeg": L(0.0, 0, 0.0)}),
    ],
    # 급강하: 몸을 화살처럼 — 팔을 옆구리에 딱 붙이고 다리를 모음
    "dive": [
        (0, "LINEAR", {"rightArm": A(0.18, 0.0, 0.06), "leftArm": A(0.18, 0.0, -0.06), "torso": {"pitch": 0.0, "yaw": 0.0},
                       "rightLeg": L(0.0, 0, -0.04), "leftLeg": L(0.0, 0, 0.04)}),
        (4, "LINEAR", {"rightArm": A(0.2, 0.0, 0.07), "leftArm": A(0.16, 0.0, -0.06), "torso": {"pitch": 0.0}}),
        (8, "LINEAR", {"rightArm": A(0.18, 0.0, 0.06), "leftArm": A(0.18, 0.0, -0.06), "torso": {"pitch": 0.0, "yaw": 0.0},
                       "rightLeg": L(0.0, 0, -0.04), "leftLeg": L(0.0, 0, 0.04)}),
    ],
    # 호버링: 팔을 벌려 균형, 다리는 늘어뜨려 살짝 흔들림 (날갯짓과 함께 오르내림)
    "hover": [
        (0, "EASEINOUTSINE", {"rightArm": A(-0.35, 0.1, 0.62), "leftArm": A(-0.35, -0.1, -0.62), "torso": {"pitch": 0.06, "yaw": 0.0},
                              "rightLeg": L(-0.1, 0, 0.06), "leftLeg": L(0.14, 0, -0.06)}),
        (14, "EASEINOUTSINE", {"rightArm": A(-0.28, 0.1, 0.72), "leftArm": A(-0.28, -0.1, -0.72), "torso": {"pitch": 0.08},
                               "rightLeg": L(0.06, 0, 0.08), "leftLeg": L(0.02, 0, -0.08)}),
        (28, "EASEINOUTSINE", {"rightArm": A(-0.35, 0.1, 0.62), "leftArm": A(-0.35, -0.1, -0.62), "torso": {"pitch": 0.06, "yaw": 0.0},
                               "rightLeg": L(-0.1, 0, 0.06), "leftLeg": L(0.14, 0, -0.06)}),
    ],
    # 날개 가드 (공중): 두 팔을 가슴 앞에 모아 날개를 끌어당김, 무릎을 살짝 올림
    "guard": [
        (0, "EASEINOUTSINE", {"rightArm": A(-1.25, -0.55, 0.0), "leftArm": A(-1.25, 0.55, 0.0), "torso": {"pitch": 0.1, "yaw": 0.0},
                              "rightLeg": L(-0.3, 0, 0.0), "leftLeg": L(-0.15, 0, 0.0)}),
        (16, "EASEINOUTSINE", {"rightArm": A(-1.3, -0.58, 0.0), "leftArm": A(-1.2, 0.55, 0.0), "torso": {"pitch": 0.12},
                               "rightLeg": L(-0.28, 0, 0.0), "leftLeg": L(-0.18, 0, 0.0)}),
        (32, "EASEINOUTSINE", {"rightArm": A(-1.25, -0.55, 0.0), "leftArm": A(-1.25, 0.55, 0.0), "torso": {"pitch": 0.1, "yaw": 0.0},
                               "rightLeg": L(-0.3, 0, 0.0), "leftLeg": L(-0.15, 0, 0.0)}),
    ],
}

GROUND_LOOPS = {
    # 땅에서 가드: 팔만 (다리는 바닐라 걸음 그대로)
    # 땅에서 가드: 몸을 숙여 버티고 두 팔로 날개를 앞으로 끌어당김 (가드 중엔 거의 못 움직이므로 다리도 버팀 자세)
    "guard_ground": [
        (0, "EASEINOUTSINE", {"rightArm": A(-1.3, -0.6, 0.0), "leftArm": A(-1.3, 0.6, 0.0), "torso": {"pitch": 0.14, "yaw": 0.0},
                              "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
        (16, "EASEINOUTSINE", {"rightArm": A(-1.36, -0.62, 0.0), "leftArm": A(-1.26, 0.58, 0.0), "torso": {"pitch": 0.14},
                               "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
        (32, "EASEINOUTSINE", {"rightArm": A(-1.3, -0.6, 0.0), "leftArm": A(-1.3, 0.6, 0.0), "torso": {"pitch": 0.14, "yaw": 0.0},
                               "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
    ],
}

ACTIONS = {
    # 날개 전개: 어깨를 뒤로 젖히고 가슴을 펴며 팔을 옆으로 털어냄 → 날개가 뒤에서 촤르륵
    "deploy": (18, [
        (0, "EASEOUTQUAD", {"rightArm": A(0.1, 0.0, 0.1), "leftArm": A(0.1, 0.0, -0.1), "torso": {"pitch": 0.08, "yaw": 0.0}}),
        (4, "EASEOUTBACK", {"rightArm": A(0.45, 0.0, 0.55), "leftArm": A(0.45, 0.0, -0.55), "torso": {"pitch": -0.12},
                            "rightLeg": {"pitch": 0.05}, "leftLeg": {"pitch": -0.05}}),
        (11, "EASEINOUTSINE", {"rightArm": A(0.3, 0.0, 0.42), "leftArm": A(0.3, 0.0, -0.42), "torso": {"pitch": -0.08}}),
        (18, "EASEINOUTSINE", NL),
    ]),
    # 접기: 어깨를 움츠렸다 폄
    "fold": (14, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.15, 0.0, 0.25), "leftArm": A(-0.15, 0.0, -0.25), "torso": {"pitch": 0.1, "yaw": 0.0}}),
        (6, "EASEINOUTSINE", {"rightArm": A(0.05, 0.0, 0.05), "leftArm": A(0.05, 0.0, -0.05), "torso": {"pitch": 0.04}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    # 제트 도약: 팔을 아래·뒤로 차내며 솟구침
    "hop": (12, [
        (0, "EASEOUTEXPO", {"rightArm": A(0.6, 0.0, 0.3), "leftArm": A(0.6, 0.0, -0.3), "torso": {"pitch": -0.1, "yaw": 0.0},
                            "rightLeg": {"pitch": 0.12}, "leftLeg": {"pitch": 0.1}}),
        (12, "EASEINOUTSINE", NL),
    ]),
    # 슬램 착지: 몸을 숙이며 두 팔을 아래로 내리찍음
    "slam": (16, [
        (0, "EASEOUTEXPO", {"rightArm": A(-0.4, 0.0, 0.55), "leftArm": A(-0.4, 0.0, -0.55), "torso": {"pitch": 0.14, "yaw": 0.0},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
        (7, "EASEOUTQUAD", {"rightArm": A(-0.2, 0.0, 0.4), "leftArm": A(-0.2, 0.0, -0.4), "torso": {"pitch": 0.1}}),
        (16, "EASEINOUTSINE", NL),
    ]),
}


def write_anim(out, name, end, loop, spec):
    moves = []
    for tick, ease, parts in spec:
        for part, axes in parts.items():
            assert part != "head"
            if part == "torso":
                assert abs(axes.get("pitch", 0)) <= 0.14
            moves.append({"tick": tick, "easing": ease, "turn": 0, part: axes})
    data = {"name": name, "author": "skyhawk", "description": "Skyhawk motion",
            "emote": {"beginTick": 0, "endTick": end, "stopTick": end if loop else end + 3, "isLoop": loop, "returnTick": 0,
                      "nsfw": False, "degrees": False, "moves": moves}}
    with open(os.path.join(out, name + ".json"), "w") as f:
        json.dump(data, f, indent=2)


def make_animations():
    out = os.path.join(ASSETS, "player_animation")
    for f in os.listdir(out):
        if f.startswith("skyhawk_") and f.endswith(".json"):
            os.remove(os.path.join(out, f))
    n = 0
    for key, spec in AIR.items():
        end = spec[-1][0]
        write_anim(out, "skyhawk_" + key, end, True, spec)
        # 블래스터 조준용: 팔을 뺀 판
        legs = [(t, e, {k: v for k, v in p.items() if "Arm" not in k}) for t, e, p in spec]
        write_anim(out, "skyhawk_" + key + "_legs", end, True, legs)
        n += 2
    for key, spec in GROUND_LOOPS.items():
        write_anim(out, "skyhawk_" + key, spec[-1][0], True, spec)
        n += 1
    for key, (end, spec) in ACTIONS.items():
        for _, _, p in spec:
            for k, v in p.items():
                if "Leg" in k:
                    assert abs(v.get("pitch", 0)) <= 0.12
        write_anim(out, "skyhawk_" + key, end, False, spec)
        n += 1
    return n


# ─────────────────────────── 모델·레시피·언어 ───────────────────────────
def display(gui_rot, gui_scale, tp_rot, tp_tr, tp_scale, fp_rot, fp_tr, fp_scale, ground=0.5, fixed_rot=(0, 180, 0)):
    def t(r, tr, s):
        return {"rotation": list(r), "translation": list(tr), "scale": [s, s, s]}
    return {"gui": t(gui_rot, (0, 0, 0), gui_scale), "ground": t((0, 0, 0), (0, 3, 0), ground), "fixed": t(fixed_rot, (0, 0, 0), 1),
            "head": t((0, 0, 0), (0, 0, 0), 1),
            "thirdperson_righthand": t(tp_rot, tp_tr, tp_scale), "thirdperson_lefthand": t(tp_rot, tp_tr, tp_scale),
            "firstperson_righthand": t(fp_rot, fp_tr, fp_scale), "firstperson_lefthand": t(fp_rot, fp_tr, fp_scale)}


def models():
    d = os.path.join(ASSETS, "models", "item")
    items = {
        "skyhawk_wings": display((10, 0, 0), 1.0, (60, 0, 0), (0, 2, 2), 0.5, (0, 20, 0), (0, 2, 0), 0.5),
        "twin_blasters": display((15, -90, 0), 1.25, (75, 0, 0), (0, 1.0, -0.5), 0.85, (0, 0, 0), (0.5, 2.0, -2.0), 0.6,
                                 fixed_rot=(0, -90, 0)),
        "wingman_drone": display((25, 30, 0), 1.0, (60, 0, 0), (0, 3, 1), 0.6, (0, 15, 0), (0, 4, 0), 0.7),
    }
    for name, disp in items.items():
        with open(os.path.join(d, name + ".json"), "w") as f:
            json.dump({"parent": "builtin/entity", "gui_light": "front", "textures": {"particle": "minecraft:block/gray_concrete"},
                       "display": disp}, f, indent=2)
    for name in ("wing_blade", "jet_thruster"):
        with open(os.path.join(d, name + ".json"), "w") as f:
            json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "hero_arsenal:item/" + name}}, f, indent=2)


CREATE = [{"condition": "fabric:all_mods_loaded", "values": ["create"]}]
NO_CREATE = [{"condition": "fabric:not", "value": {"condition": "fabric:all_mods_loaded", "values": ["create"]}}]


def recipes():
    r = os.path.join(DATA, "recipes")

    def put(path, obj):
        p = os.path.join(r, path)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, "w") as f:
            json.dump(obj, f, indent=2)

    def item(i):
        return {"item": i}

    put("pressing/wing_blade.json", {"fabric:load_conditions": CREATE, "type": "create:pressing",
                                     "ingredients": [item("create:iron_sheet")], "results": [{"item": "hero_arsenal:wing_blade"}]})

    def mech(name, pattern, key, count=1):
        put(f"mechanical_crafting/{name}.json", {"fabric:load_conditions": CREATE, "type": "create:mechanical_crafting", "acceptMirrored": True,
                                                 "pattern": pattern, "key": {k: item(v) for k, v in key.items()},
                                                 "result": {"item": "hero_arsenal:" + name, "count": count}})

    def shaped(name, pattern, key, count=1):
        put(f"{name}_vanilla.json", {"fabric:load_conditions": NO_CREATE, "type": "minecraft:crafting_shaped",
                                     "pattern": pattern, "key": {k: item(v) for k, v in key.items()},
                                     "result": {"item": "hero_arsenal:" + name, "count": count}})

    mech("jet_thruster", [" B ", "BPB", "FEF"], {"B": "create:brass_sheet", "P": "create:propeller", "F": "minecraft:blaze_powder",
                                                 "E": "create:electron_tube"})
    mech("skyhawk_wings", ["WW   WW", "WWBMBWW", "  TLT  "], {"W": "hero_arsenal:wing_blade", "B": "create:brass_sheet",
                                                              "M": "create:precision_mechanism", "T": "hero_arsenal:jet_thruster",
                                                              "L": "minecraft:leather"})
    mech("twin_blasters", ["SSEP", "  RS", "  S "], {"S": "create:iron_sheet", "E": "create:electron_tube",
                                                     "P": "create:precision_mechanism", "R": "minecraft:redstone"})
    mech("wingman_drone", ["P P", "BEB", "PRP"], {"P": "create:propeller", "B": "create:brass_sheet", "E": "create:electron_tube",
                                                  "R": "minecraft:observer"})
    shaped("wing_blade", ["  I", " I ", "I  "], {"I": "minecraft:iron_ingot"}, 2)
    shaped("jet_thruster", [" I ", "IRI", "BFB"], {"I": "minecraft:iron_ingot", "R": "minecraft:redstone_block",
                                                   "B": "minecraft:blaze_rod", "F": "minecraft:fire_charge"})
    shaped("skyhawk_wings", ["W W", "TCT", "WLW"], {"W": "hero_arsenal:wing_blade", "T": "hero_arsenal:jet_thruster",
                                                    "C": "minecraft:iron_chestplate", "L": "minecraft:leather"})
    shaped("twin_blasters", ["III", "RGR", "I I"], {"I": "minecraft:iron_ingot", "R": "minecraft:redstone", "G": "minecraft:gold_ingot"})
    shaped("wingman_drone", ["I I", "ROR", "I I"], {"I": "minecraft:iron_ingot", "R": "minecraft:redstone", "O": "minecraft:observer"})


LANG = {
    "ko_kr": {
        "item.hero_arsenal.skyhawk_wings": "스카이호크 기계 날개",
        "item.hero_arsenal.twin_blasters": "쌍연사 블래스터",
        "item.hero_arsenal.wingman_drone": "윙맨 드론",
        "item.hero_arsenal.wing_blade": "날개 깃판",
        "item.hero_arsenal.jet_thruster": "제트 추진기",
        "entity.hero_arsenal.wingman_drone": "윙맨 드론",
        "tooltip.skyhawk.wings": "등 포드에서 펼쳐지는 가변익 비행 장비 (가슴 칸 또는 등 장신구 칸)",
        "tooltip.skyhawk.ctrl.deploy": "C: 날개 펴기/접기 (떨어지다 점프해도 펴짐)",
        "tooltip.skyhawk.ctrl.takeoff": "날개 편 채 점프: 제트 도약 → 계속 누르면 호버링",
        "tooltip.skyhawk.ctrl.glide": "공중: 활공 (시선으로 고도·속도 조절), W 순항 분사, S 공기 제동",
        "tooltip.skyhawk.ctrl.boost": "Ctrl+W: 제트 가속",
        "tooltip.skyhawk.ctrl.turn": "A/D: 옆으로 이동 (몸과 날개가 기울어짐), 방향은 마우스로",
        "tooltip.skyhawk.ctrl.hover": "스페이스 누르기: 호버링 (W+위 보기 상승, Shift 같이 하강)",
        "tooltip.skyhawk.ctrl.dive": "Shift: 급강하 / 공중 좌클릭: 강습 → 빠르게 착지하면 충격파",
        "tooltip.skyhawk.ctrl.guard": "빈손 우클릭 또는 왼쪽 Alt 누르기: 날개 가드 (앞을 감싸 정면 피해 감소·투사체 반사)",
        "tooltip.skyhawk.ctrl.fall": "입고 있으면 낙하 피해 없음",
        "tooltip.skyhawk.ctrl.slot": "장신구 모드가 있으면 등 칸에 껴도 됨",
        "tooltip.skyhawk.blasters": "양손에 한 정씩 쥐는 경량 연사 화기",
        "tooltip.skyhawk.blasters2": "우클릭 누르기: 좌우 번갈아 연사 (탄약 무한)",
        "tooltip.skyhawk.blasters3": "오래 쏘면 잠깐 과열 — 날면서도 쏠 수 있음",
        "tooltip.skyhawk.drone": "머리 위를 따라다니는 전술 드론",
        "tooltip.skyhawk.drone2": "우클릭 또는 M: 띄우기/불러들이기 — 적을 표시하고 펄스 사격",
        "key.hero_arsenal.skyhawk_deploy": "날개 펴기/접기",
        "key.hero_arsenal.skyhawk_guard": "날개 가드 (누르고 있기)",
        "key.hero_arsenal.skyhawk_drone": "윙맨 드론 띄우기/불러들이기",
        "category.hero_arsenal.skyhawk": "스카이호크",
        "subtitles.skyhawk.deploy": "기계 날개 펼쳐짐", "subtitles.skyhawk.fold": "기계 날개 접힘",
        "subtitles.skyhawk.jet_loop": "제트 분사", "subtitles.skyhawk.wind_loop": "바람 가르는 소리",
        "subtitles.skyhawk.boost": "제트 가속", "subtitles.skyhawk.hop": "제트 도약", "subtitles.skyhawk.slam": "다이브 슬램",
        "subtitles.skyhawk.guard_hit": "날개 가드에 맞음", "subtitles.skyhawk.guard_on": "날개 가드",
        "subtitles.skyhawk.shot": "블래스터 발사", "subtitles.skyhawk.overheat": "블래스터 과열",
        "subtitles.skyhawk.drone_launch": "드론 출격", "subtitles.skyhawk.drone_recall": "드론 귀환",
        "subtitles.skyhawk.drone_pulse": "드론 펄스", "subtitles.skyhawk.drone_hum": "드론 날개 소리", "subtitles.skyhawk.equip": "비행 장비 착용",
    },
    "en_us": {
        "item.hero_arsenal.skyhawk_wings": "Skyhawk Wing Rig",
        "item.hero_arsenal.twin_blasters": "Twin Micro Blasters",
        "item.hero_arsenal.wingman_drone": "Wingman Drone",
        "item.hero_arsenal.wing_blade": "Wing Blade",
        "item.hero_arsenal.jet_thruster": "Jet Thruster",
        "entity.hero_arsenal.wingman_drone": "Wingman Drone",
        "tooltip.skyhawk.wings": "Variable wings that unfold from twin back pods (chest slot or back accessory slot)",
        "tooltip.skyhawk.ctrl.deploy": "C: deploy/fold wings (also jump while falling)",
        "tooltip.skyhawk.ctrl.takeoff": "Jump with wings open: jet hop → keep holding to hover",
        "tooltip.skyhawk.ctrl.glide": "In air: glide (look to trade height/speed), W cruise thrust, S air brake",
        "tooltip.skyhawk.ctrl.boost": "Ctrl+W: jet boost",
        "tooltip.skyhawk.ctrl.turn": "A/D: sidestep (body and wings lean), steer with the mouse",
        "tooltip.skyhawk.ctrl.hover": "Hold Space: hover (W+look up climbs, add Shift to descend)",
        "tooltip.skyhawk.ctrl.dive": "Shift: dive / left-click in air: strike dive → hit the ground fast for a shockwave",
        "tooltip.skyhawk.ctrl.guard": "Hold right-click with an empty hand or Left Alt: wing guard (front damage reduced, projectiles deflected)",
        "tooltip.skyhawk.ctrl.fall": "No fall damage while worn",
        "tooltip.skyhawk.ctrl.slot": "Can be worn in a back accessory slot if an accessory mod is installed",
        "tooltip.skyhawk.blasters": "Lightweight rapid-fire pair, one in each hand",
        "tooltip.skyhawk.blasters2": "Hold right-click: alternating fire (infinite ammo)",
        "tooltip.skyhawk.blasters3": "Overheats briefly after long bursts — works while flying",
        "tooltip.skyhawk.drone": "Tactical drone that follows above you",
        "tooltip.skyhawk.drone2": "Right-click or M: launch/recall — marks foes and fires pulses",
        "key.hero_arsenal.skyhawk_deploy": "Deploy/fold wings",
        "key.hero_arsenal.skyhawk_guard": "Wing guard (hold)",
        "key.hero_arsenal.skyhawk_drone": "Launch/recall wingman drone",
        "category.hero_arsenal.skyhawk": "Skyhawk",
        "subtitles.skyhawk.deploy": "Mechanical wings unfold", "subtitles.skyhawk.fold": "Mechanical wings fold",
        "subtitles.skyhawk.jet_loop": "Jet thrust", "subtitles.skyhawk.wind_loop": "Wind rushes",
        "subtitles.skyhawk.boost": "Jet boost", "subtitles.skyhawk.hop": "Jet hop", "subtitles.skyhawk.slam": "Dive slam",
        "subtitles.skyhawk.guard_hit": "Wing guard struck", "subtitles.skyhawk.guard_on": "Wing guard",
        "subtitles.skyhawk.shot": "Blaster fires", "subtitles.skyhawk.overheat": "Blaster overheats",
        "subtitles.skyhawk.drone_launch": "Drone launches", "subtitles.skyhawk.drone_recall": "Drone returns",
        "subtitles.skyhawk.drone_pulse": "Drone pulse", "subtitles.skyhawk.drone_hum": "Drone hums", "subtitles.skyhawk.equip": "Flight rig equipped",
    },
}


def lang():
    for code, entries in LANG.items():
        p = os.path.join(ASSETS, "lang", code + ".json")
        d = json.load(open(p))
        d.update(entries)
        with open(p, "w") as f:
            json.dump(d, f, indent=2, ensure_ascii=False)


if __name__ == "__main__":
    if "--anims" in sys.argv:
        print(make_animations())
        raise SystemExit
    Image.fromarray(wings_texture(), "RGBA").save(os.path.join(ASSETS, "textures/entity/skyhawk_wings.png"))
    blade, thr = icons()
    Image.fromarray(blade, "RGBA").save(os.path.join(ASSETS, "textures/item/wing_blade.png"))
    Image.fromarray(thr, "RGBA").save(os.path.join(ASSETS, "textures/item/jet_thruster.png"))
    models()
    recipes()
    lang()
    sounds_json()
    print(make_sounds(), make_animations())
