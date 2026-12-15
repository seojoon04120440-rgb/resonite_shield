#!/usr/bin/env python3
"""
궤도 고리 리소스 생성기: 고리 텍스처(몸체·발광), 재료 아이콘, 모드 아이콘, 효과음 ogg, playerAnimator 모션 JSON.
실행: python3 tools/gen_assets.py   (프로젝트 루트에서, ffmpeg 필요)   /  모션만: --anims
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
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/hero_arsenal")
rng = np.random.default_rng(17)

# RingMesh.PROFILE 와 같은 단면 → 텍스처 v 좌표의 어느 구간이 어느 면인지 계산
PROFILE = [(-0.07, -0.15), (0.03, -0.15), (0.07, -0.11), (0.07, -0.045), (0.105, 0.0),
           (0.07, 0.045), (0.07, 0.11), (0.03, 0.15), (-0.07, 0.15), (-0.095, 0.08), (-0.095, -0.08)]


def segment_v():
    lens = []
    for i in range(len(PROFILE)):
        a, b = PROFILE[i], PROFILE[(i + 1) % len(PROFILE)]
        lens.append(math.hypot(b[0] - a[0], b[1] - a[1]))
    total = sum(lens)
    out, acc = [], 0
    for l in lens:
        out.append((acc / total, (acc + l) / total))
        acc += l
    return out


SEG_V = segment_v()
W, H = 256, 64


def vpx(v):
    return v * H


def band_textures():
    """몸체: 어두운 청동빛 금속 + 바깥 능선에 새긴 문양. 발광: 그 문양 홈만 흰색 (게임에서 금빛/푸른빛으로 물든다)."""
    base = np.zeros((H, W, 3))
    glow = np.zeros((H, W))
    yy, xx = np.mgrid[0:H, 0:W].astype(float)
    # 면별 기본색
    face_col = {
        0: (88, 74, 58), 7: (88, 74, 58),               # 옆면 (위/아래)
        1: (120, 98, 70), 6: (120, 98, 70),             # 바깥 모서리 모따기
        2: (96, 82, 64), 5: (96, 82, 64),               # 바깥면 홈 쪽
        3: (140, 116, 82), 4: (140, 116, 82),           # 능선 (가장 밝음)
        8: (52, 46, 40), 9: (46, 41, 36), 10: (52, 46, 40),  # 안쪽 면
    }
    for i, (v0, v1) in enumerate(SEG_V):
        m = (yy >= vpx(v0)) & (yy < vpx(v1) + 0.999)
        base[m] = face_col[i]
    # 금속 결: 둘레 방향 긁힘 + 잡티
    streak = rng.normal(0, 1, (H, 1)) * 6 + rng.normal(0, 1, (H, W)) * 4
    base += streak[..., None] if streak.ndim == 2 else streak
    # 능선 양쪽(구간 2,5) 에 새긴 문양: 한 칸 16px 마다 꺾쇠/세로줄/점 조합 (원작과 무관한 추상 문양)
    surf = cairo.ImageSurface(cairo.FORMAT_A8, W, H)
    ctx = cairo.Context(surf)
    ctx.set_source_rgba(1, 1, 1, 1)
    ctx.set_line_width(1.6)
    ctx.set_line_cap(cairo.LINE_CAP_ROUND)
    bands = [SEG_V[2], SEG_V[5]]
    for k, (v0, v1) in enumerate(bands):
        y0, y1 = vpx(v0) + 0.8, vpx(v1) - 0.8
        ym = (y0 + y1) / 2
        for cell in range(W // 16):
            x = cell * 16 + 2
            kind = (cell * 7 + k * 3) % 4
            if kind == 0:      # 꺾쇠 >
                ctx.move_to(x + 2, y0); ctx.line_to(x + 9, ym); ctx.line_to(x + 2, y1); ctx.stroke()
            elif kind == 1:    # 이중 세로줄
                for dx in (3, 7):
                    ctx.move_to(x + dx, y0); ctx.line_to(x + dx, y1); ctx.stroke()
            elif kind == 2:    # 마름모
                ctx.move_to(x + 6, y0); ctx.line_to(x + 10, ym); ctx.line_to(x + 6, y1); ctx.line_to(x + 2, ym); ctx.close_path(); ctx.stroke()
            else:              # 점 세 개
                for dx in (2, 6, 10):
                    ctx.arc(x + dx, ym, 1.1, 0, 2 * math.pi); ctx.fill()
    # 능선 가운데 이음선 (가늘게 빛남)
    vr = SEG_V[3][1]
    ctx.set_line_width(0.9)
    ctx.move_to(0, vpx(vr)); ctx.line_to(W, vpx(vr)); ctx.stroke()
    surf.flush()
    a8 = np.frombuffer(surf.get_data(), np.uint8).reshape(H, surf.get_stride())[:, :W].astype(float) / 255
    glow = np.maximum(glow, a8)
    # 몸체에는 문양을 어둡게 판 홈 + 금 상감 테두리로
    # 문양: 금 상감 (몸체에서도 또렷하게 보이도록 홈 자리를 금빛으로 채운다)
    inlay = np.array([222, 170, 72])
    base = base * (1 - 0.9 * a8[..., None]) + inlay * (0.9 * a8[..., None])
    # 모서리에 밝은 하이라이트 줄
    for i in (1, 6):
        v0, _ = SEG_V[i]
        r = int(vpx(v0))
        base[r:r + 1] += 40
    base = base.clip(0, 255)
    rgba = np.dstack([base, np.full((H, W), 255)]).astype(np.uint8)
    g = (glow.clip(0, 1) * 255).astype(np.uint8)
    glow_rgba = np.dstack([g, g, g, np.full((H, W), 255, np.uint8)])
    return rgba, glow_rgba


def item_icons():
    icons = {}
    # 불씨 가루: 주황·금빛 알갱이 무더기 + 푸른 반짝임 몇 개
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); px = img.load()
    r2 = np.random.default_rng(5)
    for y in range(7, 15):
        half = int(1 + (y - 7) * 0.9)
        for x in range(8 - half, 8 + half + 1):
            if 0 <= x < 16:
                t = r2.uniform()
                col = (232, 132, 40) if t < 0.4 else (250, 190, 70) if t < 0.75 else (170, 80, 30)
                px[x, y] = (*col, 255)
    for p in [(6, 9), (10, 11), (8, 8)]:
        px[p] = (130, 220, 255, 255)
    for p in [(7, 10), (9, 12)]:
        px[p] = (255, 240, 190, 255)
    icons["emberite_dust"] = img
    # 주괴: 따뜻한 청동 + 주황 하이라이트
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); d = ImageDraw.Draw(img)
    d.polygon([(2, 8), (8, 5), (14, 8), (8, 11)], fill=(214, 150, 70))
    d.polygon([(2, 8), (8, 11), (8, 13), (2, 10)], fill=(150, 92, 40))
    d.polygon([(8, 11), (14, 8), (14, 10), (8, 13)], fill=(112, 66, 30))
    d.line([(2, 8), (8, 5), (14, 8)], fill=(255, 220, 140))
    d.line([(2, 10), (8, 13), (14, 10)], fill=(50, 28, 14))
    for p in [(5, 8), (6, 7), (7, 7)]:
        img.putpixel(p, (255, 245, 200, 255))
    icons["emberite_ingot"] = img
    # 고리 띠: 비스듬한 고리 하나
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); d = ImageDraw.Draw(img)
    d.ellipse([2, 4, 13, 12], outline=(120, 92, 60), width=2)
    d.ellipse([3, 4, 13, 11], outline=(214, 160, 80), width=1)
    for p in [(4, 6), (11, 9), (7, 4)]:
        img.putpixel(p, (255, 200, 90, 255))
    icons["emberite_band"] = img
    return icons


def mod_icon(base_rgba):
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, 128, 128)
    ctx = cairo.Context(s)
    for i, (col, rot) in enumerate([((1.0, 0.62, 0.18), -0.5), ((0.3, 0.78, 1.0), 0.5), ((1.0, 0.85, 0.35), 0.0)]):
        ctx.save()
        ctx.translate(64, 64)
        ctx.rotate(rot)
        ctx.scale(1.0, 0.42)
        ctx.arc(0, 0, 44 - i * 3, 0, 2 * math.pi)
        ctx.restore()
        ctx.set_line_width(9)
        ctx.set_source_rgba(0.28, 0.22, 0.16, 1); ctx.stroke_preserve()
        ctx.set_line_width(3)
        ctx.set_source_rgba(*col, 1); ctx.stroke()
    s.flush()
    buf = np.frombuffer(s.get_data(), np.uint8).reshape(128, 128, 4)
    b, g, r, a = [buf[..., k].astype(float) for k in range(4)]
    with np.errstate(divide="ignore", invalid="ignore"):
        m = np.where(a > 0, 255.0 / a, 0)
    return Image.fromarray(np.stack([r * m, g * m, b * m, a], -1).clip(0, 255).astype(np.uint8), "RGBA")


# ─────────────────────────── 효과음 ───────────────────────────
SR = 44100


def env(n, attack, decay):
    t = np.arange(n) / SR
    a = np.clip(t / max(attack, 1e-4), 0, 1)
    return a * np.exp(-t / decay)


def partials(dur, freqs, decays, amps, detune=0.0, rng_=None):
    n = int(SR * dur)
    t = np.arange(n) / SR
    out = np.zeros(n)
    for f, d, a in zip(freqs, decays, amps):
        f2 = f * (1 + (rng_.uniform(-detune, detune) if rng_ is not None else 0))
        out += a * np.sin(2 * np.pi * f2 * t + rng.uniform(0, 6.28)) * np.exp(-t / d)
    return out


def noise_burst(dur, decay, lp=0.0, hp=0.0):
    n = int(SR * dur)
    x = rng.normal(0, 1, n)
    if lp > 0:
        x = np.convolve(x, np.ones(int(lp)) / int(lp), "same")
    if hp > 0:
        x = x - np.convolve(x, np.ones(int(hp)) / int(hp), "same")
    return x * env(n, 0.001, decay)


def fit(x, dur):
    n = int(SR * dur)
    return np.pad(x, (0, max(0, n - len(x))))[:n]


def thump(dur, f0, f1, decay):
    n = int(SR * dur)
    t = np.arange(n) / SR
    f = f1 + (f0 - f1) * np.exp(-t / 0.04)
    ph = 2 * np.pi * np.cumsum(f) / SR
    return np.sin(ph) * env(n, 0.002, decay)


def sweep_tone(dur, f0, f1, decay):
    n = int(SR * dur)
    t = np.arange(n) / SR
    f = f0 * (f1 / f0) ** (t / dur)
    ph = 2 * np.pi * np.cumsum(f) / SR
    return np.sin(ph) * env(n, 0.003, decay)


def whoosh(dur, rise):
    n = int(SR * dur)
    t = np.arange(n) / SR
    x = rng.normal(0, 1, n)
    out = np.zeros(n)
    # 시간에 따라 바뀌는 간단한 밴드패스 (이동 평균 두 개의 차)
    for i, w in enumerate(np.linspace(40, 8, 6) if rise else np.linspace(10, 30, 6)):
        seg = slice(i * n // 6, (i + 1) * n // 6 + 200)
        lp = np.convolve(x, np.ones(int(w)) / int(w), "same")
        hp = lp - np.convolve(lp, np.ones(int(w * 4)) / int(w * 4), "same")
        out[seg] += hp[seg]
    e = np.sin(np.pi * np.clip(t / dur, 0, 1)) ** 1.5
    return out * e


def chime(dur, freqs, decay):
    return partials(dur, freqs, [decay * (1 - i * 0.15) for i in range(len(freqs))], [1 / (i + 1) for i in range(len(freqs))])


def make_sounds():
    r = np.random.default_rng(23)
    s = {}
    s["ring_fire1"] = 0.6 * fit(sweep_tone(0.35, 900, 2400, 0.18), 0.35) + 1.2 * whoosh(0.35, True)
    s["ring_fire2"] = 0.6 * fit(sweep_tone(0.33, 1000, 2600, 0.18), 0.35) + 1.2 * whoosh(0.35, True)
    s["ring_hit1"] = fit(partials(0.5, [880, 1870, 3110, 4420], [0.22, 0.15, 0.1, 0.07], [1, 0.7, 0.5, 0.3], 0.03, r), 0.5) \
        + 0.8 * fit(thump(0.25, 220, 80, 0.05), 0.5) + 0.5 * fit(noise_burst(0.06, 0.008, hp=4), 0.5)
    s["ring_hit2"] = fit(partials(0.5, [940, 1990, 3320], [0.22, 0.14, 0.09], [1, 0.7, 0.45], 0.03, r), 0.5) \
        + 0.8 * fit(thump(0.25, 240, 80, 0.05), 0.5) + 0.5 * fit(noise_burst(0.06, 0.008, hp=4), 0.5)
    s["ring_fly1"] = 0.8 * whoosh(0.28, False) + 0.15 * fit(sweep_tone(0.28, 600, 560, 0.2), 0.28)
    s["ring_return1"] = 0.6 * fit(chime(0.4, [1320, 1980, 2640], 0.18), 0.4) + 0.4 * fit(thump(0.15, 300, 120, 0.03), 0.4)
    s["whip_crack1"] = 1.4 * fit(noise_burst(0.12, 0.012, hp=3), 0.45) + 0.6 * fit(sweep_tone(0.45, 2600, 700, 0.15), 0.45) \
        + 0.5 * whoosh(0.45, True)
    s["whip_latch1"] = fit(partials(0.45, [520, 1210, 2300], [0.2, 0.14, 0.08], [1, 0.6, 0.35], 0.02, r), 0.45) \
        + 0.9 * fit(thump(0.3, 160, 60, 0.06), 0.45)
    s["grapple_zip1"] = 0.7 * fit(sweep_tone(0.3, 400, 1400, 0.2), 0.3) + 0.9 * whoosh(0.3, True)
    s["air_step1"] = 0.8 * fit(chime(0.45, [660, 990, 1320, 1980], 0.25), 0.45) + 0.7 * fit(thump(0.2, 200, 90, 0.04), 0.45)
    s["guard_hum1"] = 0.6 * fit(sweep_tone(0.5, 180, 200, 0.4), 0.5) + 0.3 * fit(sweep_tone(0.5, 360, 400, 0.3), 0.5) + 0.5 * whoosh(0.5, False)
    s["guard_deflect1"] = fit(partials(0.5, [1400, 2900, 4300], [0.2, 0.12, 0.08], [1, 0.6, 0.4], 0.04, r), 0.5) \
        + 0.6 * fit(noise_burst(0.05, 0.006, hp=3), 0.5) + 0.4 * fit(sweep_tone(0.4, 3000, 1500, 0.15), 0.5)
    s["guard_block1"] = fit(partials(0.6, [600, 1450, 2480], [0.3, 0.2, 0.12], [1, 0.7, 0.4], 0.03, r), 0.6) \
        + 1.0 * fit(thump(0.3, 180, 70, 0.07), 0.6)
    s["form_switch1"] = 0.6 * fit(chime(0.7, [440, 660, 880, 1320], 0.35), 0.7) + 0.8 * whoosh(0.7, True) \
        + 0.5 * fit(noise_burst(0.3, 0.05, lp=6), 0.7)
    s["tint_switch1"] = 0.5 * fit(sweep_tone(0.8, 220, 880, 0.5), 0.8) + 0.4 * fit(sweep_tone(0.8, 330, 1320, 0.45), 0.8) \
        + 0.6 * fit(chime(0.8, [880, 1320, 1760], 0.4), 0.8)
    s["volley_charge1"] = 0.5 * fit(sweep_tone(1.1, 160, 900, 0.9), 1.1) + 0.35 * fit(sweep_tone(1.1, 240, 1350, 0.8), 1.1) \
        + 0.8 * whoosh(1.1, True)
    s["volley_fire1"] = 1.2 * fit(noise_burst(0.4, 0.06, lp=3), 0.8) + 0.8 * fit(sweep_tone(0.8, 1800, 500, 0.3), 0.8) \
        + 0.7 * fit(chime(0.8, [990, 1480, 2220], 0.3), 0.8)
    s["shockwave1"] = 1.6 * fit(thump(1.0, 110, 35, 0.25), 1.1) + 0.9 * fit(noise_burst(0.7, 0.15, lp=10), 1.1) \
        + 0.4 * fit(partials(1.1, [220, 440, 880], [0.6, 0.4, 0.25], [1, 0.5, 0.3]), 1.1)
    # 푸른빛 (뇌광): 번개 소리 — 짧은 잡음 터짐 여러 번 + 낮은 우르릉
    def crackle(dur, n, seed):
        rr = np.random.default_rng(seed)
        x = np.zeros(int(SR * dur))
        for _ in range(n):
            st = int(rr.uniform(0, 0.6) * len(x))
            b = noise_burst(rr.uniform(0.02, 0.07), rr.uniform(0.004, 0.012), hp=4) * rr.uniform(0.4, 1.0)
            x[st:st + len(b)] += b[:len(x) - st]
        return x
    s["lash1"] = 1.2 * crackle(0.7, 14, 5) + 0.9 * fit(noise_burst(0.15, 0.02, hp=2), 0.7) \
        + 0.7 * fit(thump(0.7, 90, 40, 0.25), 0.7) + 0.6 * whoosh(0.7, False)
    s["dome1"] = 0.6 * fit(sweep_tone(0.9, 120, 420, 0.6), 0.9) + 0.4 * fit(sweep_tone(0.9, 180, 630, 0.5), 0.9) \
        + 0.8 * crackle(0.9, 10, 9) + 0.5 * whoosh(0.9, True)
    s["slam1"] = 1.8 * fit(thump(1.4, 95, 28, 0.4), 1.4) + 1.0 * fit(noise_burst(1.2, 0.3, lp=8), 1.4) \
        + 1.1 * crackle(1.4, 22, 13) + 0.4 * fit(partials(1.4, [110, 165, 220], [0.8, 0.6, 0.4], [1, 0.5, 0.3]), 1.4)
    s["punch1"] = 1.4 * fit(thump(0.5, 160, 50, 0.08), 0.5) + 0.9 * fit(noise_burst(0.08, 0.01, hp=3), 0.5) \
        + 0.8 * crackle(0.5, 7, 17) + 0.4 * fit(partials(0.5, [700, 1500, 2600], [0.12, 0.08, 0.05], [1, 0.6, 0.3]), 0.5)
    only = os.environ.get("ONLY_SOUNDS")
    if only:
        s = {k: v for k, v in s.items() if k in only.split(",")}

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
# 규칙 (레조나이트 방패에서 배운 것):
#  - head 금지, 지속 자세(guard/charge/grapple)에 다리 금지, 동작 모션의 다리는 ±0.12 이하, torso pitch ±0.14 이하
#  - 웅크리기는 클라이언트가 모션을 끄므로 웅크리기용 파일은 만들지 않는다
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


NEUTRAL = {"rightArm": A(0), "leftArm": A(0), "torso": {"yaw": 0.0, "pitch": 0.0}}

FIRE_R = [
    (0, "EASEOUTQUAD", {"rightArm": A(-0.7, 0.25), "leftArm": A(-0.9, 0.35), "torso": {"yaw": 0.15, "pitch": 0.0}}),
    (2, "EASEOUTCUBIC", {"rightArm": A(-1.6, -0.05), "leftArm": A(-0.55, 0.25), "torso": {"yaw": -0.3, "pitch": 0.05},
                         "rightLeg": {"pitch": -0.08}, "leftLeg": {"pitch": 0.08}}),
    (4, "EASEINOUTQUAD", {"rightArm": A(-1.5, -0.05), "torso": {"yaw": -0.25, "pitch": 0.04}}),
    (9, "EASEINOUTSINE", {**NEUTRAL, "rightLeg": {"pitch": 0.0}, "leftLeg": {"pitch": 0.0}}),
]

LASH = [
    # 번개 사슬 휩쓸기: 2틱 뻗고 7틱 동안 왼쪽 끝 → 오른쪽 끝으로 크게 휩쓴다
    (0, "EASEOUTQUAD", {"rightArm": A(-1.45, 0.95, 0.1), "leftArm": A(-0.5, 0.3), "torso": {"yaw": 0.35, "pitch": 0.0}}),
    (2, "EASEINOUTQUAD", {"rightArm": A(-1.55, 0.85, 0.1), "torso": {"yaw": 0.32, "pitch": 0.03},
                          "rightLeg": {"pitch": -0.06}, "leftLeg": {"pitch": 0.06}}),
    (9, "EASEINOUTSINE", {"rightArm": A(-1.5, -1.05, -0.1), "leftArm": A(-0.3, 0.1), "torso": {"yaw": -0.42, "pitch": 0.06},
                          "rightLeg": {"pitch": 0.08}, "leftLeg": {"pitch": -0.08}}),
    (15, "EASEINOUTSINE", {**NEUTRAL, "rightLeg": {"pitch": 0.0}, "leftLeg": {"pitch": 0.0}}),
]
LASH_BACK = [
    (0, "EASEOUTQUAD", {"rightArm": A(-1.45, -1.05, -0.1), "leftArm": A(-0.5, 0.3), "torso": {"yaw": -0.4, "pitch": 0.0}}),
    (2, "EASEINOUTQUAD", {"rightArm": A(-1.55, -0.95, -0.1), "torso": {"yaw": -0.36, "pitch": 0.03},
                          "rightLeg": {"pitch": 0.06}, "leftLeg": {"pitch": -0.06}}),
    (9, "EASEINOUTSINE", {"rightArm": A(-1.5, 0.95, 0.15), "leftArm": A(-0.3, 0.1), "torso": {"yaw": 0.38, "pitch": 0.06},
                          "rightLeg": {"pitch": -0.08}, "leftLeg": {"pitch": 0.08}}),
    (15, "EASEINOUTSINE", {**NEUTRAL, "rightLeg": {"pitch": 0.0}, "leftLeg": {"pitch": 0.0}}),
]
PUNCH_R = [
    # 고리 주먹: 뒤로 당겼다가 몸통을 틀며 곧게 내지른다 (사출보다 크고 무겁게)
    (0, "EASEOUTQUAD", {"rightArm": A(-0.45, 0.45, 0.1), "leftArm": A(-1.2, 0.45), "torso": {"yaw": 0.32, "pitch": -0.02}}),
    (2, "EASEOUTEXPO", {"rightArm": A(-1.66, -0.12), "leftArm": A(-0.4, 0.3), "torso": {"yaw": -0.45, "pitch": 0.1},
                        "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.1}}),
    (5, "EASEINOUTQUAD", {"rightArm": A(-1.6, -0.1), "torso": {"yaw": -0.4, "pitch": 0.08}}),
    (12, "EASEINOUTSINE", {**NEUTRAL, "rightLeg": {"pitch": 0.0}, "leftLeg": {"pitch": 0.0}}),
]

ANIMS = {
    # 동작 (endTick, loop, spec)
    "lash": (15, False, LASH),
    "lash_back": (15, False, LASH_BACK),
    "punch_r": (12, False, PUNCH_R),
    "punch_l": (12, False, mirror(PUNCH_R)),
    "leap": (12, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(0.45, 0, 0.25), "leftArm": A(0.45, 0, -0.25), "torso": {"pitch": 0.1, "yaw": 0.0},
                            "rightLeg": {"pitch": -0.1}, "leftLeg": {"pitch": -0.1}}),
        (4, "EASEOUTBACK", {"rightArm": A(-2.85, 0.1, 0.25), "leftArm": A(-2.85, -0.1, -0.25), "torso": {"pitch": -0.08},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.1}}),
        (12, "LINEAR", {"rightArm": A(-2.9, 0.1, 0.2), "leftArm": A(-2.9, -0.1, -0.2), "torso": {"pitch": -0.08},
                        "rightLeg": {"pitch": -0.1}, "leftLeg": {"pitch": 0.08}}),
    ]),
    "slam": (18, False, [
        (0, "LINEAR", {"rightArm": A(-2.9, 0.1, 0.2), "leftArm": A(-2.9, -0.1, -0.2), "torso": {"pitch": -0.08, "yaw": 0.0}}),
        (3, "EASEINCUBIC", {"rightArm": A(-0.75, 0.12, 0.1), "leftArm": A(-0.75, -0.12, -0.1), "torso": {"pitch": 0.14},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
        (18, "LINEAR", {"rightArm": A(-0.8, 0.12, 0.1), "leftArm": A(-0.8, -0.12, -0.1), "torso": {"pitch": 0.14},
                        "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
    ]),
    "slam_land": (12, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.55, 0.1, 0.35), "leftArm": A(-0.55, -0.1, -0.35), "torso": {"pitch": 0.14, "yaw": 0.0},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
        (4, "EASEOUTQUAD", {"rightArm": A(-0.35, 0, 0.6), "leftArm": A(-0.35, 0, -0.6), "torso": {"pitch": 0.1}}),
        (12, "EASEINOUTSINE", {**NEUTRAL, "rightLeg": {"pitch": 0.0}, "leftLeg": {"pitch": 0.0}}),
    ]),
    "fire_r": (9, False, FIRE_R),
    "fire_l": (9, False, mirror(FIRE_R)),
    "whip": (12, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-2.5, 0.35, 0.2), "leftArm": A(-0.4, 0.2), "torso": {"yaw": 0.25, "pitch": -0.04}}),
        (3, "EASEOUTCUBIC", {"rightArm": A(-1.35, -0.25), "leftArm": A(-0.2, 0.1), "torso": {"yaw": -0.3, "pitch": 0.1},
                             "rightLeg": {"pitch": -0.1}, "leftLeg": {"pitch": 0.08}}),
        (6, "EASEINOUTQUAD", {"rightArm": A(-1.45, -0.15), "torso": {"yaw": -0.2, "pitch": 0.06}}),
        (12, "EASEINOUTSINE", {**NEUTRAL, "rightLeg": {"pitch": 0.0}, "leftLeg": {"pitch": 0.0}}),
    ]),
    "air_step": (10, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(0.35, 0, 0.1), "leftArm": A(0.35, 0, -0.1)}),
        (3, "EASEOUTBACK", {"rightArm": A(-0.9, 0, 0.55), "leftArm": A(-0.9, 0, -0.55),
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.1}}),
        (10, "EASEINOUTSINE", {"rightArm": A(0), "leftArm": A(0), "rightLeg": {"pitch": 0.0}, "leftLeg": {"pitch": 0.0}}),
    ]),
    "volley": (14, False, [
        (0, "LINEAR", {"rightArm": A(-1.2, 0.6, 0.1), "leftArm": A(-1.2, -0.6, -0.1), "torso": {"pitch": -0.04, "yaw": 0.0}}),
        (2, "EASEOUTCUBIC", {"rightArm": A(-1.62, 0.08), "leftArm": A(-1.62, -0.08), "torso": {"pitch": 0.12, "yaw": 0.0},
                             "rightLeg": {"pitch": -0.1}, "leftLeg": {"pitch": 0.1}}),
        (6, "EASEINOUTQUAD", {"rightArm": A(-1.55, 0.1), "leftArm": A(-1.55, -0.1), "torso": {"pitch": 0.1}}),
        (14, "EASEINOUTSINE", {**NEUTRAL, "rightLeg": {"pitch": 0.0}, "leftLeg": {"pitch": 0.0}}),
    ]),
    "form": (14, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-1.2, -0.9), "leftArm": A(-1.2, 0.9)}),
        (4, "EASEOUTBACK", {"rightArm": A(-0.45, 0.2, 0.95), "leftArm": A(-0.45, -0.2, -0.95), "torso": {"pitch": -0.05, "yaw": 0.0}}),
        (8, "EASEINOUTQUAD", {"rightArm": A(-0.4, 0.2, 0.9), "leftArm": A(-0.4, -0.2, -0.9)}),
        (14, "EASEINOUTSINE", NEUTRAL),
    ]),
    "tint": (14, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-1.1, -0.4), "leftArm": A(-0.5, 0.2)}),
        (4, "EASEOUTBACK", {"rightArm": A(-2.0, -0.25, 0.1), "leftArm": A(-0.7, 0.35), "torso": {"yaw": -0.12, "pitch": -0.04}}),
        (9, "EASEINOUTQUAD", {"rightArm": A(-1.95, -0.25, 0.1)}),
        (14, "EASEINOUTSINE", NEUTRAL),
    ]),
    # 지속 자세 (다리 없음)
    "dome": (24, True, [
        # 번개 돔: 두 팔을 옆으로 벌려 막을 떠받친다
        (0, "EASEINOUTSINE", {"rightArm": A(-0.75, 0.1, 0.8), "leftArm": A(-0.75, -0.1, -0.8), "torso": {"pitch": -0.03}}),
        (12, "EASEINOUTSINE", {"rightArm": A(-0.82, 0.1, 0.86), "leftArm": A(-0.82, -0.1, -0.86), "torso": {"pitch": -0.05}}),
        (24, "EASEINOUTSINE", {"rightArm": A(-0.75, 0.1, 0.8), "leftArm": A(-0.75, -0.1, -0.8), "torso": {"pitch": -0.03}}),
    ]),
    "guard": (20, True, [
        (0, "EASEINOUTSINE", {"rightArm": A(-1.4, -0.12), "leftArm": A(-1.15, 0.4), "torso": {"yaw": -0.08}}),
        (10, "EASEINOUTSINE", {"rightArm": A(-1.45, -0.12), "leftArm": A(-1.2, 0.4), "torso": {"yaw": -0.1}}),
        (20, "EASEINOUTSINE", {"rightArm": A(-1.4, -0.12), "leftArm": A(-1.15, 0.4), "torso": {"yaw": -0.08}}),
    ]),
    "charge": (16, True, [
        (0, "EASEINOUTSINE", {"rightArm": A(-1.45, 0.5, 0.15), "leftArm": A(-1.45, -0.5, -0.15)}),
        (8, "EASEINOUTSINE", {"rightArm": A(-1.5, 0.42, 0.12), "leftArm": A(-1.5, -0.42, -0.12)}),
        (16, "EASEINOUTSINE", {"rightArm": A(-1.45, 0.5, 0.15), "leftArm": A(-1.45, -0.5, -0.15)}),
    ]),
    "grapple": (20, True, [
        (0, "EASEINOUTSINE", {"rightArm": A(-2.15, -0.05), "leftArm": A(-0.5, 0.25, -0.2)}),
        (10, "EASEINOUTSINE", {"rightArm": A(-2.2, -0.05), "leftArm": A(-0.55, 0.25, -0.25)}),
        (20, "EASEINOUTSINE", {"rightArm": A(-2.15, -0.05), "leftArm": A(-0.5, 0.25, -0.2)}),
    ]),
}


def make_animations():
    out_dir = os.path.join(ASSETS, "player_animation")
    os.makedirs(out_dir, exist_ok=True)
    for f in os.listdir(out_dir):
        if f.startswith("orbit_") and f.endswith(".json"):   # 방패 모션(resonite_*)은 건드리지 않는다
            os.remove(os.path.join(out_dir, f))
    names = []
    for key, (end, loop, spec) in ANIMS.items():
        moves = []
        for tick, ease, parts in spec:
            for part, axes in parts.items():
                assert part != "head", key
                moves.append({"tick": tick, "easing": ease, "turn": 0, part: axes})
        name = "orbit_" + key
        data = {"name": name, "author": "orbit_bands", "description": "Orbit Bands motion",
                "emote": {"beginTick": 0, "endTick": end, "stopTick": end if loop else end + 3, "isLoop": loop,
                          "returnTick": 0, "nsfw": False, "degrees": False, "moves": moves}}
        with open(os.path.join(out_dir, name + ".json"), "w") as f:
            json.dump(data, f, indent=2)
        names.append(name)
    return names


if __name__ == "__main__":
    if "--sounds" in sys.argv:
        print(make_sounds())
        raise SystemExit
    if "--anims" in sys.argv:
        print(make_animations())
        raise SystemExit
    base, glow = band_textures()
    tex = os.path.join(ASSETS, "textures/entity")
    os.makedirs(tex, exist_ok=True)
    Image.fromarray(base, "RGBA").save(os.path.join(tex, "band_base.png"))
    Image.fromarray(glow, "RGBA").save(os.path.join(tex, "band_glow.png"))
    os.makedirs(os.path.join(ASSETS, "textures/item"), exist_ok=True)
    for name, img in item_icons().items():
        img.save(os.path.join(ASSETS, "textures/item", name + ".png"))
    mod_icon(base).save(os.path.join(ASSETS, "icon_bands.png"))
    print("sounds:", make_sounds())
    print("animations:", make_animations())
