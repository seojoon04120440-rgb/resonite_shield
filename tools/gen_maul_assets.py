#!/usr/bin/env python3
"""
폭풍추 리소스 생성기: 망치 텍스처(금속·룬 발광), 재료 아이콘, 효과음 ogg, playerAnimator 모션 JSON.
실행 (프로젝트 루트): python3 tools/gen_maul_assets.py   /  모션만: --anims  /  소리만: --sounds
"""
import json
import math
import os
import subprocess
import sys
import tempfile
import wave

import cairocffi as cairo
import numpy as np
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/hero_arsenal")
rng = np.random.default_rng(31)

W, H = 128, 64

# MaulMesh.HEAD_PROFILE 와 같아야 한다 (v 좌표 구간 계산)
HEAD_PROFILE = [(-4.0, 2.05), (-3.8, 2.62), (-3.4, 2.8), (-3.15, 2.5), (-2.85, 2.5), (-2.6, 2.64),
                (-0.85, 2.64), (-0.65, 2.8), (0.65, 2.8), (0.85, 2.64),
                (2.6, 2.64), (2.85, 2.5), (3.15, 2.5), (3.4, 2.8), (3.8, 2.62), (4.0, 2.05)]


def head_v_bounds():
    acc = [0.0]
    for i in range(1, len(HEAD_PROFILE)):
        (x0, r0), (x1, r1) = HEAD_PROFILE[i - 1], HEAD_PROFILE[i]
        acc.append(acc[-1] + math.hypot(x1 - x0, r1 - r0))
    t = acc[-1]
    return [a / t * 32 for a in acc]


def noise(h, w, scale, octaves=3):
    out = np.zeros((h, w))
    amp = 1.0
    for o in range(octaves):
        s = max(1, int(scale / (2 ** o)))
        g = rng.random((h // s + 2, w // s + 2))
        img = Image.fromarray((g * 255).astype(np.uint8)).resize((w + s * 2, h + s * 2), Image.BICUBIC)
        out += amp * (np.asarray(img)[:h, :w] / 255.0)
        amp *= 0.5
    return out / out.max()


def surface_to_array(surf):
    buf = np.frombuffer(surf.get_data(), np.uint8).reshape(surf.get_height(), surf.get_stride() // 4, 4)[:, :surf.get_width()]
    # cairo ARGB32 (BGRA, 미리 곱한 알파) → RGBA
    a = buf[..., 3:4].astype(float) / 255.0
    rgb = buf[..., [2, 1, 0]].astype(float)
    rgb = np.where(a > 0, rgb / np.maximum(a, 1e-6), 0)
    return np.concatenate([rgb, a * 255], axis=-1)


def rune_mask(w, h, seed, stroke=1.0, density=1.0):
    """각진 룬 문자 줄 (각 글자: 세로획 + 대각선·꺾쇠 몇 개). 0~1 마스크."""
    r = np.random.default_rng(seed)
    surf = cairo.ImageSurface(cairo.FORMAT_ARGB32, w * 4, h * 4)
    c = cairo.Context(surf)
    c.scale(4, 4)
    c.set_source_rgba(1, 1, 1, 1)
    c.set_line_width(stroke)
    c.set_line_cap(cairo.LINE_CAP_SQUARE)
    gw = h * 0.62
    n = max(1, int(w / (gw + 1.2) * density))
    x = (w - n * (gw + 1.2)) / 2 + 0.6
    for _ in range(n):
        top, bot = 0.8, h - 0.8
        mid = x + gw / 2
        c.move_to(mid, top); c.line_to(mid, bot); c.stroke()
        for _k in range(r.integers(1, 3)):
            kind = r.integers(0, 4)
            y0 = top + r.random() * (bot - top) * 0.5
            if kind == 0:
                c.move_to(mid, y0); c.line_to(mid + gw / 2, y0 + (bot - top) * 0.3)
            elif kind == 1:
                c.move_to(mid, y0); c.line_to(mid - gw / 2, y0 + (bot - top) * 0.3)
            elif kind == 2:
                c.move_to(mid - gw / 2, y0); c.line_to(mid, y0 + (bot - top) * 0.25); c.line_to(mid + gw / 2, y0)
            else:
                c.move_to(mid, y0); c.line_to(mid + gw / 2, y0 + (bot - top) * 0.18); c.line_to(mid, y0 + (bot - top) * 0.36)
            c.stroke()
        x += gw + 1.2
    arr = surface_to_array(surf)[..., 3] / 255.0
    return np.asarray(Image.fromarray((arr * 255).astype(np.uint8)).resize((w, h), Image.LANCZOS)) / 255.0


def textures():
    base = np.zeros((H, W, 3))
    glow = np.zeros((H, W))
    vb = head_v_bounds()

    # ── 머리 옆면 [0,64)x[0,32): 면마다 같은 문양 ──
    hn = noise(32, 64, 6)
    fine = rng.random((32, 64))
    for y in range(32):
        # 어느 단면 구간인지
        seg = 0
        for i in range(len(vb) - 1):
            if vb[i] <= y + 0.5 < vb[i + 1]:
                seg = i
        if seg in (0, 14):           # 끝 테 모따기: 밝은 강철
            col = np.array([150, 158, 170])
        elif seg in (1, 13):         # 테 바깥 (가장 넓은 곳)
            col = np.array([175, 182, 192])
        elif seg in (2, 3, 4, 10, 11, 12):  # 홈: 어둡게
            col = np.array([42, 46, 58])
        elif seg in (6, 7, 8):       # 가운데 띠: 은빛
            col = np.array([160, 168, 182])
        else:                        # 몸통: 짙은 청철 + 두드린 자국
            col = np.array([70, 78, 96])
        for x in range(64):
            k = 0.78 + 0.3 * hn[y, x] + 0.06 * (fine[y, x] - 0.5)
            base[y, x] = col * k
    # 몸통에 새긴 매듭 선 (어두운 홈)
    for (a, b) in ((vb[4], vb[6]), (vb[9], vb[11])):
        y0, y1 = int(a) + 1, int(b) - 1
        for x in range(64):
            yy = int(y0 + (y1 - y0) * (0.5 + 0.45 * math.sin(x / 64 * math.pi * 4)))
            if 0 <= yy < 32:
                base[yy, x] *= 0.55
    # 룬: 가운데 띠와 두 홈
    mid0, mid1 = int(vb[6]) + 1, int(vb[9]) - 1
    m = rune_mask(60, max(3, mid1 - mid0), 5, stroke=0.9)
    glow[mid0:mid0 + m.shape[0], 2:62] = np.maximum(glow[mid0:mid0 + m.shape[0], 2:62], m)
    base[mid0:mid0 + m.shape[0], 2:62] *= (1 - 0.6 * m)[..., None]
    for (a, b, sd) in ((vb[2], vb[5], 7), (vb[10], vb[13], 9)):
        g0, g1 = int(a) + 1, int(b)
        if g1 - g0 >= 2:
            line = np.zeros((g1 - g0, 64))
            line[(g1 - g0) // 2, :] = 0.7
            line[(g1 - g0) // 2, ::6] = 1.0
            glow[g0:g1, 0:64] = np.maximum(glow[g0:g1, 0:64], line)

    # ── 끝면 [64,96)x[0,32): 소용돌이 문장 ──
    yy, xx = np.mgrid[0:32, 0:32].astype(float)
    cx = cy = 15.5
    rr = np.hypot(xx - cx, yy - cy) / 16
    ang = np.arctan2(yy - cy, xx - cx)
    capn = noise(32, 32, 5)
    cap = np.stack([72 + 30 * capn, 80 + 30 * capn, 98 + 30 * capn], -1)
    cap[rr > 0.86] = [168, 176, 188]
    spiral = (np.abs(np.sin(ang * 3 + rr * 9.0)) < 0.18) & (rr < 0.7) & (rr > 0.12)
    ring = np.abs(rr - 0.78) < 0.04
    dot = rr < 0.1
    sig = spiral | ring | dot
    cap[sig] *= 0.5
    base[0:32, 64:96] = cap
    glow[0:32, 64:96] = np.maximum(glow[0:32, 64:96], sig.astype(float))

    # ── 결정 [96,128)x[0,32) ──
    gy, gx = np.mgrid[0:32, 0:32].astype(float)
    t = (gx + gy) / 64
    crystal = np.stack([150 + 80 * t, 220 + 30 * t, 255 + 0 * t], -1)
    base[0:32, 96:128] = np.clip(crystal, 0, 255)
    glow[0:32, 96:128] = 0.9

    # ── 자루 [0,64)x[32,64): 짙은 강철에 비스듬히 감은 띠 ──
    hy, hx = np.mgrid[0:32, 0:64].astype(float)
    hnz = noise(32, 64, 4)
    handle = np.stack([58 + 25 * hnz, 64 + 25 * hnz, 80 + 25 * hnz], -1)
    wrap = ((hx * 0.5 + hy * 1.0) % 6) < 1.2
    handle[wrap] = handle[wrap] * 1.55
    # 자루 v: y(-1.4..10.4) → 0..32. 목 깃(8.45~9.35)은 청동
    def vy(y):
        return (y + 1.4) / 11.8 * 32
    c0, c1 = int(vy(8.45)), int(math.ceil(vy(9.35)))
    handle[c0:c1, :] = [150, 128, 88]
    handle[c0:c1, ::8] = [60, 52, 40]
    base[32:64, 0:64] = handle
    glow[32 + (c0 + c1) // 2, 2::8] = 1.0

    # ── 자루끝 [64,96)x[32,64): 밝은 강철 + 홈 ──
    pn = noise(32, 32, 4)
    pom = np.stack([140 + 40 * pn, 146 + 40 * pn, 158 + 40 * pn], -1)
    pom[:, ::5] *= 0.6
    base[32:64, 64:96] = pom
    base[32:64, 96:128] = [60, 66, 80]

    base_img = np.dstack([np.clip(base, 0, 255), np.full((H, W), 255)]).astype(np.uint8)
    g = np.clip(glow, 0, 1)
    glow_img = np.dstack([np.full((H, W), 255), np.full((H, W), 255), np.full((H, W), 255), (g * 255)]).astype(np.uint8)
    # eyes 레이어는 알파를 곱하지 않으므로 RGB 자체를 어둡게 해서 발광 세기를 조절한다
    glow_img[..., 0] = (g * 255).astype(np.uint8)
    glow_img[..., 1] = (g * 255).astype(np.uint8)
    glow_img[..., 2] = (g * 255).astype(np.uint8)
    return base_img, glow_img


def icon(kind):
    """16x16 재료 아이콘."""
    img = np.zeros((16, 16, 4), np.uint8)
    yy, xx = np.mgrid[0:16, 0:16]
    if kind == "storm_dust":
        r = np.random.default_rng(3)
        pile = (yy > 7) & (np.abs(xx - 7.5) < (yy - 6) * 0.9)
        for y, x in zip(*np.where(pile)):
            v = r.random()
            img[y, x] = [int(70 + 90 * v), int(130 + 90 * v), int(200 + 55 * v), 255]
        for _ in range(6):
            y, x = r.integers(3, 14), r.integers(3, 13)
            img[y, x] = [220, 245, 255, 255]
        for y in range(3, 8):                       # 작은 번개
            x = 9 + (y % 2) * (1 if y < 6 else -1)
            img[y, x] = [180, 230, 255, 255]
    elif kind == "stormsteel_ingot":
        body = (yy >= 6) & (yy <= 11) & (xx >= 2 + (11 - yy) // 2) & (xx <= 13 - (11 - yy) // 2)
        top = (yy >= 5) & (yy <= 6) & (xx >= 5) & (xx <= 10)
        m = body | top
        img[m] = [78, 92, 120, 255]
        img[(yy == 6) & m] = [150, 168, 200, 255]
        img[(yy == 11) & m] = [40, 46, 62, 255]
        img[(yy == 8) & (xx >= 5) & (xx <= 10)] = [120, 210, 255, 255]
    else:  # stormsteel_plate
        m = (yy >= 3) & (yy <= 12) & (xx >= 2) & (xx <= 13)
        img[m] = [86, 98, 124, 255]
        img[(yy == 3) & m] = [160, 176, 205, 255]
        img[(xx == 2) & m] = [140, 156, 186, 255]
        img[(yy == 12) & m] = [44, 50, 66, 255]
        img[(xx == 13) & m] = [52, 58, 76, 255]
        for p in ((6, 5), (6, 10), (9, 5), (9, 10)):
            img[p] = [50, 56, 70, 255]
        img[(yy == 7) & (xx >= 5) & (xx <= 10)] = [110, 200, 255, 255]
        img[(yy == 8) & (xx >= 6) & (xx <= 9)] = [80, 160, 230, 255]
    return Image.fromarray(img, "RGBA")


# ─────────────────────────── 소리 ───────────────────────────
SR = 44100


def env(n, attack, decay):
    t = np.arange(n) / SR
    a = np.clip(t / max(attack, 1e-4), 0, 1)
    return a * np.exp(-t / max(decay, 1e-4))


def fit(x, dur):
    n = int(SR * dur)
    return np.pad(x, (0, max(0, n - len(x))))[:n]


def noise_burst(dur, decay, lp=0.0, hp=0.0, seed=0):
    r = np.random.default_rng(seed)
    n = int(SR * dur)
    x = r.standard_normal(n)
    if lp > 0:
        k = int(lp)
        x = np.convolve(x, np.ones(k) / k, mode="same")
    if hp > 0:
        x = x - np.convolve(x, np.ones(int(hp)) / int(hp), mode="same")
    return x * env(n, 0.002, decay)


def thump(dur, f0, f1, decay):
    n = int(SR * dur)
    t = np.arange(n) / SR
    f = f1 + (f0 - f1) * np.exp(-t * 18)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * env(n, 0.002, decay)


def sweep(dur, f0, f1, decay):
    n = int(SR * dur)
    f = np.linspace(f0, f1, n)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * env(n, 0.01, decay)


def whoosh(dur, rise, seed=1):
    n = int(SR * dur)
    x = noise_burst(dur, 10, lp=24, seed=seed)
    t = np.linspace(0, 1, n)
    e = np.sin(np.pi * (t ** (0.6 if rise else 1.4)))
    return x * e


def clang(dur, freqs, decay, seed=2):
    r = np.random.default_rng(seed)
    n = int(SR * dur)
    t = np.arange(n) / SR
    x = np.zeros(n)
    for i, f in enumerate(freqs):
        x += np.sin(2 * np.pi * f * (1 + r.uniform(-0.004, 0.004)) * t) * np.exp(-t / (decay * (1 - i * 0.12))) / (i + 1)
    return x


def crackle(dur, count, seed):
    r = np.random.default_rng(seed)
    x = np.zeros(int(SR * dur))
    for _ in range(count):
        st = int(r.uniform(0, 0.7) * len(x))
        b = noise_burst(r.uniform(0.01, 0.06), r.uniform(0.003, 0.01), hp=3, seed=int(r.integers(1 << 30))) * r.uniform(0.4, 1.0)
        x[st:st + len(b)] += b[:len(x) - st]
    return x


def make_sounds():
    s = {}
    s["maul_throw1"] = 1.2 * whoosh(0.55, True, 3) + 0.5 * fit(sweep(0.55, 300, 140, 0.3), 0.55) + 0.4 * crackle(0.55, 6, 1)
    s["maul_spin1"] = 1.0 * whoosh(0.35, False, 4) + 0.25 * crackle(0.35, 4, 2)
    s["maul_hit1"] = 1.4 * fit(thump(0.8, 140, 45, 0.18), 0.8) + 0.8 * fit(clang(0.8, [320, 742, 1180], 0.25), 0.8) \
        + 0.9 * fit(noise_burst(0.1, 0.012, hp=3, seed=5), 0.8) + 0.6 * crackle(0.8, 10, 3)
    s["maul_smash1"] = 1.6 * fit(thump(0.9, 120, 38, 0.22), 0.9) + 0.6 * fit(clang(0.9, [260, 610, 990], 0.3), 0.9) \
        + 0.8 * crackle(0.9, 14, 4) + 0.6 * fit(noise_burst(0.5, 0.12, lp=8, seed=6), 0.9)
    s["maul_return1"] = 1.0 * whoosh(0.7, True, 7) + 0.45 * fit(sweep(0.7, 160, 520, 0.5), 0.7) + 0.4 * crackle(0.7, 8, 5)
    s["maul_catch1"] = 1.5 * fit(thump(0.5, 110, 50, 0.08), 0.5) + 0.5 * fit(clang(0.5, [410, 930], 0.12), 0.5) \
        + 0.5 * crackle(0.5, 6, 6)
    s["maul_plant1"] = 1.7 * fit(thump(1.0, 90, 30, 0.25), 1.0) + 0.9 * fit(noise_burst(0.6, 0.15, lp=10, seed=8), 1.0) \
        + 0.5 * fit(clang(1.0, [220, 515], 0.35), 1.0) + 0.6 * crackle(1.0, 10, 7)
    s["maul_recall1"] = 0.8 * fit(noise_burst(0.3, 0.08, lp=6, seed=9), 0.9) + 0.6 * fit(sweep(0.9, 110, 440, 0.7), 0.9) \
        + 0.8 * crackle(0.9, 12, 8) + 0.6 * whoosh(0.9, True, 10)
    s["maul_thunder1"] = 1.4 * fit(noise_burst(0.12, 0.02, hp=2, seed=11), 2.2) + 1.2 * crackle(2.2, 30, 9) \
        + 1.6 * fit(noise_burst(2.2, 0.8, lp=40, seed=12), 2.2) + 1.2 * fit(thump(2.2, 70, 25, 0.7), 2.2)
    s["maul_chain1"] = 1.2 * crackle(0.45, 16, 10) + 0.4 * fit(sweep(0.45, 2400, 900, 0.2), 0.45)
    s["maul_fly_start1"] = 1.3 * whoosh(0.8, True, 13) + 0.9 * fit(thump(0.8, 150, 60, 0.12), 0.8) + 0.7 * crackle(0.8, 12, 11)
    s["maul_fly_loop1"] = 1.0 * whoosh(0.8, False, 14) + 0.3 * crackle(0.8, 6, 12)
    s["maul_slam1"] = 2.0 * fit(thump(1.8, 85, 22, 0.55), 1.8) + 1.3 * fit(noise_burst(1.5, 0.45, lp=14, seed=15), 1.8) \
        + 1.0 * crackle(1.8, 34, 13) + 0.5 * fit(clang(1.8, [180, 410, 655], 0.6), 1.8)
    s["maul_unworthy1"] = 0.8 * fit(clang(0.9, [190, 201, 397], 0.5), 0.9) + 0.9 * fit(thump(0.9, 80, 40, 0.3), 0.9) \
        + 0.6 * crackle(0.9, 10, 14) + 0.4 * fit(sweep(0.9, 300, 120, 0.6), 0.9)
    s["maul_imprint1"] = 0.7 * fit(clang(1.6, [523, 784, 1046, 1568], 0.8), 1.6) + 0.6 * fit(noise_burst(1.6, 0.6, lp=40, seed=16), 1.6) \
        + 0.5 * crackle(1.6, 10, 15)

    out_dir = os.path.join(ASSETS, "sounds")
    os.makedirs(out_dir, exist_ok=True)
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
                        os.path.join(out_dir, name + ".ogg")], check=True)
    return sorted(s)


# ─────────────────────────── 모션 ───────────────────────────
# 규칙: head 금지, 지속 자세(windup/fly)에 다리 금지, 동작 다리 ±0.12, torso pitch ±0.14 이하.
MIRROR = {"rightArm": "leftArm", "leftArm": "rightArm", "rightLeg": "leftLeg", "leftLeg": "rightLeg"}


def mirror(spec):
    out = []
    for tick, ease, parts in spec:
        np_ = {}
        for k, v in parts.items():
            np_[MIRROR.get(k, k)] = {ax: (-val if ax in ("yaw", "roll") else val) for ax, val in v.items()}
        out.append((tick, ease, np_))
    return out


def A(p, y=0.0, r=0.0):
    return {"pitch": p, "yaw": y, "roll": r}


N = {"rightArm": A(0), "leftArm": A(0), "torso": {"yaw": 0.0, "pitch": 0.0}}
NL = {**N, "rightLeg": {"pitch": 0.0}, "leftLeg": {"pitch": 0.0}}

ANIMS = {
    # 던지기: 머리 뒤로 젖힌 팔을 몸통을 틀며 앞으로 내던진다
    "throw": (14, False, [
        (0, "LINEAR", {"rightArm": A(-2.9, 0.2, 0.1), "leftArm": A(-0.8, -0.3), "torso": {"yaw": 0.35, "pitch": -0.06}}),
        (3, "EASEOUTEXPO", {"rightArm": A(-1.25, -0.2), "leftArm": A(-0.2, 0.25), "torso": {"yaw": -0.45, "pitch": 0.12},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.1}}),
        (6, "EASEINOUTQUAD", {"rightArm": A(-0.9, -0.25), "torso": {"yaw": -0.35, "pitch": 0.08}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    # 받기: 날아온 망치의 무게에 팔이 뒤로 밀렸다가 돌아온다
    "catch": (12, False, [
        (0, "LINEAR", {"rightArm": A(-1.5, 0.1), "torso": {"yaw": 0.0, "pitch": 0.0}}),
        (2, "EASEOUTQUAD", {"rightArm": A(-0.6, 0.35, 0.2), "torso": {"yaw": 0.22, "pitch": -0.1},
                            "rightLeg": {"pitch": 0.1}, "leftLeg": {"pitch": -0.08}}),
        (12, "EASEINOUTSINE", NL),
    ]),
    # 강타: 머리 위로 들어 내리찍기
    "smash": (14, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-2.95, 0.1, 0.1), "leftArm": A(-2.6, -0.3, -0.1), "torso": {"pitch": -0.1, "yaw": 0.1}}),
        (3, "EASEINEXPO", {"rightArm": A(-0.7, -0.1), "leftArm": A(-0.8, 0.25), "torso": {"pitch": 0.14, "yaw": -0.1},
                           "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
        (6, "EASEOUTQUAD", {"rightArm": A(-0.75, -0.1), "torso": {"pitch": 0.12}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    # 벼락 소환: 망치를 하늘로 곧게 치켜든다
    "summon": (22, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-1.4, 0.2), "leftArm": A(0.2, 0, -0.2), "torso": {"pitch": 0.0, "yaw": 0.0}}),
        (4, "EASEOUTBACK", {"rightArm": A(-3.1, -0.05, 0.05), "leftArm": A(0.35, 0, -0.35), "torso": {"pitch": -0.12}}),
        (14, "LINEAR", {"rightArm": A(-3.1, -0.05, 0.05), "leftArm": A(0.35, 0, -0.35), "torso": {"pitch": -0.12}}),
        (22, "EASEINOUTSINE", N),
    ]),
    # 슬램: 공중에서 두 손으로 머리 위 → 내리꽂는 자세 유지
    "slam": (24, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-2.95, 0.15, 0.1), "leftArm": A(-2.95, -0.15, -0.1), "torso": {"pitch": -0.1, "yaw": 0.0}}),
        (4, "EASEINCUBIC", {"rightArm": A(-0.55, 0.12), "leftArm": A(-0.55, -0.12), "torso": {"pitch": 0.14},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
        (24, "LINEAR", {"rightArm": A(-0.6, 0.12), "leftArm": A(-0.6, -0.12), "torso": {"pitch": 0.14},
                        "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
    ]),
    "slam_land": (14, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.35, 0.1, 0.25), "leftArm": A(-0.35, -0.1, -0.25), "torso": {"pitch": 0.14, "yaw": 0.0},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
        (6, "EASEOUTQUAD", {"rightArm": A(-0.2, 0, 0.5), "leftArm": A(-0.2, 0, -0.5), "torso": {"pitch": 0.08}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    # 원격 귀환: 빈손을 쭉 뻗어 부른다
    "recall": (16, False, [
        (0, "EASEOUTBACK", {"rightArm": A(-1.62, 0.05, 0.0), "torso": {"yaw": -0.12, "pitch": 0.0}}),
        (10, "LINEAR", {"rightArm": A(-1.66, 0.05, 0.0), "torso": {"yaw": -0.12}}),
        (16, "EASEINOUTSINE", N),
    ]),
    # 자격 없음: 감전된 듯 팔이 튕겨 나가고 몸이 젖혀진다
    "unworthy": (14, False, [
        (0, "LINEAR", {"rightArm": A(-0.8, 0.0), "leftArm": A(-0.3, 0.0), "torso": {"pitch": 0.0, "yaw": 0.0}}),
        (2, "EASEOUTQUAD", {"rightArm": A(0.6, 0.3, 0.4), "leftArm": A(0.5, -0.3, -0.4), "torso": {"pitch": -0.14},
                            "rightLeg": {"pitch": 0.12}, "leftLeg": {"pitch": -0.1}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    "fly_start": (10, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-1.0, 0.0), "leftArm": A(0.3, 0.0, -0.2), "torso": {"pitch": 0.08, "yaw": 0.0},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": -0.12}}),
        (3, "EASEOUTBACK", {"rightArm": A(-3.05, 0.0), "leftArm": A(0.45, 0.0, -0.3), "torso": {"pitch": -0.08},
                            "rightLeg": {"pitch": 0.1}, "leftLeg": {"pitch": 0.06}}),
        (10, "LINEAR", {"rightArm": A(-3.05, 0.0), "leftArm": A(0.45, 0.0, -0.3), "torso": {"pitch": -0.08},
                        "rightLeg": {"pitch": 0.0}, "leftLeg": {"pitch": 0.0}}),
    ]),
    # ── 지속 자세 (다리 없음) ──
    # 던지려고 당기기: 망치를 머리 뒤로 젖히고 반대 팔은 앞으로 겨눈다
    "windup": (20, True, [
        (0, "EASEINOUTSINE", {"rightArm": A(-2.75, 0.25, 0.15), "leftArm": A(-1.2, -0.35), "torso": {"yaw": 0.32, "pitch": -0.05}}),
        (10, "EASEINOUTSINE", {"rightArm": A(-2.85, 0.28, 0.15), "leftArm": A(-1.25, -0.35), "torso": {"yaw": 0.36, "pitch": -0.06}}),
        (20, "EASEINOUTSINE", {"rightArm": A(-2.75, 0.25, 0.15), "leftArm": A(-1.2, -0.35), "torso": {"yaw": 0.32, "pitch": -0.05}}),
    ]),
    # 비행: 망치를 든 팔을 머리 위 앞으로 곧게, 반대 팔은 몸 옆으로 붙여 바람을 가른다
    "fly": (24, True, [
        (0, "EASEINOUTSINE", {"rightArm": A(-3.0, 0.0, 0.0), "leftArm": A(0.35, 0.0, -0.18), "torso": {"pitch": -0.06}}),
        (12, "EASEINOUTSINE", {"rightArm": A(-3.05, 0.04, 0.0), "leftArm": A(0.42, 0.0, -0.22), "torso": {"pitch": -0.08}}),
        (24, "EASEINOUTSINE", {"rightArm": A(-3.0, 0.0, 0.0), "leftArm": A(0.35, 0.0, -0.18), "torso": {"pitch": -0.06}}),
    ]),
}


def make_animations():
    out_dir = os.path.join(ASSETS, "player_animation")
    os.makedirs(out_dir, exist_ok=True)
    for f in os.listdir(out_dir):
        if f.startswith("maul_") and f.endswith(".json"):   # 방패·고리 모션은 건드리지 않는다
            os.remove(os.path.join(out_dir, f))
    names = []
    for key, (end, loop, spec) in ANIMS.items():
        for suffix, sp in (("", spec), ("_l", mirror(spec))):
            moves = []
            for tick, ease, parts in sp:
                for part, axes in parts.items():
                    assert part != "head", key
                    if loop:
                        assert "Leg" not in part, key
                    moves.append({"tick": tick, "easing": ease, "turn": 0, part: axes})
            name = "maul_" + key + suffix
            data = {"name": name, "author": "tempest_maul", "description": "Tempest Maul motion",
                    "emote": {"beginTick": 0, "endTick": end, "stopTick": end if loop else end + 3, "isLoop": loop,
                              "returnTick": 0, "nsfw": False, "degrees": False, "moves": moves}}
            with open(os.path.join(out_dir, name + ".json"), "w") as f:
                json.dump(data, f, indent=2)
            names.append(name)
    return names


if __name__ == "__main__":
    if "--anims" in sys.argv:
        print(make_animations())
        raise SystemExit
    if "--sounds" in sys.argv:
        print(make_sounds())
        raise SystemExit
    base, glow = textures()
    tex = os.path.join(ASSETS, "textures/entity")
    os.makedirs(tex, exist_ok=True)
    Image.fromarray(base, "RGBA").save(os.path.join(tex, "maul_base.png"))
    Image.fromarray(glow, "RGBA").save(os.path.join(tex, "maul_glow.png"))
    os.makedirs(os.path.join(ASSETS, "textures/item"), exist_ok=True)
    for k in ("storm_dust", "stormsteel_ingot", "stormsteel_plate"):
        icon(k).save(os.path.join(ASSETS, "textures/item", k + ".png"))
    print("sounds:", make_sounds())
    print("animations:", len(make_animations()))
