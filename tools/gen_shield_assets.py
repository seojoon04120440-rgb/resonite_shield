#!/usr/bin/env python3
"""
레조나이트 방패 리소스 생성기.
  - 방패 텍스처 3장 (앞면 / 뒷면 / 발광) 256x256, 재료 아이템 16x16, 모드 아이콘
  - 효과음 ogg (numpy 합성 → ffmpeg)
  - playerAnimator 모션 JSON (오른팔용 + 좌우 반전 왼팔용)
실행: python3 tools/gen_assets.py   (프로젝트 루트에서, ffmpeg 필요)
"""
import json
import math
import os
import subprocess
import tempfile
import wave

import cairocffi as cairo
import numpy as np
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/hero_arsenal")
TEX = os.path.join(ASSETS, "textures")
S = 256
C = S / 2
K = 128 / 8.45  # 모델 px → 텍스처 px (ShieldMesh.TEX_R = 8.45)


def rr(model_px):
    return model_px * K


def surface():
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, S, S)
    return s, cairo.Context(s)


def to_np(surf):
    surf.flush()
    buf = np.frombuffer(surf.get_data(), np.uint8).reshape(S, S, 4).copy()
    # cairo BGRA premultiplied → RGBA straight
    b, g, r, a = buf[..., 0].astype(float), buf[..., 1].astype(float), buf[..., 2].astype(float), buf[..., 3].astype(float)
    with np.errstate(divide="ignore", invalid="ignore"):
        m = np.where(a > 0, 255.0 / a, 0)
    return np.stack([r * m, g * m, b * m, a], -1).clip(0, 255)


def save(arr, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray(arr.clip(0, 255).astype(np.uint8), "RGBA").save(path)


def hexc(h, a=1.0):
    h = h.lstrip("#")
    return (int(h[0:2], 16) / 255, int(h[2:4], 16) / 255, int(h[4:6], 16) / 255, a)


def circle(ctx, r):
    ctx.arc(C, C, r, 0, 2 * math.pi)


def ring(ctx, r0, r1):
    ctx.new_path()
    ctx.arc(C, C, r1, 0, 2 * math.pi)
    ctx.arc_negative(C, C, r0, 2 * math.pi, 0)


# ─────────────────────────── 공통 노이즈 (원형 브러시 결) ───────────────────────────
yy, xx = np.mgrid[0:S, 0:S].astype(float) + 0.5
DX, DY = xx - C, yy - C
RAD = np.hypot(DX, DY)
ANG = np.arctan2(DY, DX)
rng = np.random.default_rng(7)
_streak = rng.normal(0, 1, 4096)
_streak = np.convolve(_streak, np.ones(3) / 3, "same")
BRUSH = _streak[(RAD * 12).astype(int) % 4096]          # 동심원 결
GRAIN = rng.normal(0, 1, (S, S))


def shade(arr, mask, amount):
    arr[..., :3] += (mask * amount)[..., None]


# ─────────────────────────── 앞면 ───────────────────────────
def vane_path(ctx, angle, r_in, r_out, sweep, thick):
    """중심에서 바깥으로 휘어 나가는 날개 (세 갈래 공명 날개 중 하나)."""
    def p(r, a):
        return C + math.cos(a) * r, C + math.sin(a) * r
    a0 = angle
    ctx.new_path()
    x, y = p(r_in, a0 - thick)
    ctx.move_to(x, y)
    c1 = p(r_in + (r_out - r_in) * 0.45, a0 - thick * 0.6 + sweep * 0.35)
    c2 = p(r_in + (r_out - r_in) * 0.80, a0 + sweep * 0.75 - thick * 0.25)
    e = p(r_out, a0 + sweep)
    ctx.curve_to(*c1, *c2, *e)
    c3 = p(r_in + (r_out - r_in) * 0.70, a0 + sweep * 0.55 + thick * 0.9)
    c4 = p(r_in + (r_out - r_in) * 0.30, a0 + thick * 1.1)
    x, y = p(r_in, a0 + thick)
    ctx.curve_to(*c3, *c4, x, y)
    ctx.close_path()


VANE_ANGLES = [math.radians(-90 + 120 * i) for i in range(3)]


def front_texture():
    s, ctx = surface()
    # 테두리 립 (광택 티타늄)
    g = cairo.LinearGradient(0, 0, S, S)
    for t, col in [(0, "#e6ecf4"), (0.35, "#9aa6b6"), (0.55, "#d3dbe6"), (0.8, "#7d889a"), (1, "#c5cfdb")]:
        g.add_color_stop_rgba(t, *hexc(col))
    circle(ctx, 128); ctx.set_source(g); ctx.fill()
    # 턱
    ring(ctx, rr(7.5), rr(7.72)); ctx.set_source_rgba(*hexc("#1a1e28")); ctx.fill()
    # 외곽 띠 (건메탈)
    g = cairo.RadialGradient(C, C, rr(6.2), C, C, rr(7.5))
    g.add_color_stop_rgba(0, *hexc("#3a4256")); g.add_color_stop_rgba(1, *hexc("#262c3a"))
    ring(ctx, rr(6.2), rr(7.5)); ctx.set_source(g); ctx.fill()
    # 띠의 12 마디 홈
    ctx.set_line_width(1.6); ctx.set_source_rgba(*hexc("#141820"))
    for i in range(12):
        a = math.radians(i * 30 + 15)
        ctx.move_to(C + math.cos(a) * rr(6.25), C + math.sin(a) * rr(6.25))
        ctx.line_to(C + math.cos(a) * rr(7.45), C + math.sin(a) * rr(7.45))
        ctx.stroke()
    # 링 턱 (밝은 모서리)
    ring(ctx, rr(5.98), rr(6.22)); ctx.set_source_rgba(*hexc("#aab4c4")); ctx.fill()
    # 내부 면 (짙은 인디고 그래파이트)
    g = cairo.RadialGradient(C - 20, C - 25, 10, C, C, rr(6.0))
    g.add_color_stop_rgba(0, *hexc("#2d3550")); g.add_color_stop_rgba(1, *hexc("#171b2b"))
    circle(ctx, rr(6.0)); ctx.set_source(g); ctx.fill()
    # 육각 판 무늬 (은은하게)
    ctx.save(); circle(ctx, rr(5.95)); ctx.clip()
    ctx.set_line_width(0.9); ctx.set_source_rgba(0.55, 0.65, 0.95, 0.16)
    hexr = 11.0
    for row in range(-14, 15):
        for col in range(-14, 15):
            cx = C + col * hexr * 1.5
            cy = C + row * hexr * math.sqrt(3) + (col % 2) * hexr * math.sqrt(3) / 2
            ctx.new_path()
            for k in range(6):
                a = math.radians(60 * k)
                (ctx.move_to if k == 0 else ctx.line_to)(cx + math.cos(a) * hexr * 0.92, cy + math.sin(a) * hexr * 0.92)
            ctx.close_path(); ctx.stroke()
    ctx.restore()
    # 세 갈래 공명 날개 (브러시드 스틸)
    for a in VANE_ANGLES:
        vane_path(ctx, a, rr(2.3), rr(5.9), math.radians(58), math.radians(17))
        g = cairo.LinearGradient(C - 60, C - 60, C + 60, C + 60)
        g.add_color_stop_rgba(0, *hexc("#d6dde8")); g.add_color_stop_rgba(0.5, *hexc("#8e9aae")); g.add_color_stop_rgba(1, *hexc("#c3ccd9"))
        ctx.set_source(g); ctx.fill_preserve()
        ctx.set_line_width(1.4); ctx.set_source_rgba(*hexc("#0e1118")); ctx.stroke()
    # 렌즈 받침 (검은 링) + 렌즈
    circle(ctx, rr(2.5)); ctx.set_source_rgba(*hexc("#0d0f17")); ctx.fill()
    ring(ctx, rr(2.18), rr(2.32)); ctx.set_source_rgba(*hexc("#7c879a")); ctx.fill()
    g = cairo.RadialGradient(C - 6, C - 8, 1, C, C, rr(2.2))
    for t, col in [(0, "#f2fbff"), (0.25, "#7fe0ff"), (0.6, "#3a7bea"), (1, "#5a2aa8")]:
        g.add_color_stop_rgba(t, *hexc(col))
    circle(ctx, rr(2.18)); ctx.set_source(g); ctx.fill()
    # 렌즈 반사광
    ctx.save(); ctx.translate(C - 10, C - 12); ctx.scale(1.0, 0.55)
    ctx.arc(0, 0, 8, 0, 2 * math.pi); ctx.restore()
    ctx.set_source_rgba(1, 1, 1, 0.55); ctx.fill()

    arr = to_np(s)
    inside = (RAD <= 128).astype(float)
    # 원형 브러시 결 + 미세 입자
    metal = ((RAD > rr(7.72)) * 1.0 + (RAD < rr(6.0)) * (RAD > rr(2.5)) * 0.6) * inside
    shade(arr, metal * BRUSH, 9)
    shade(arr, inside * GRAIN, 3)
    # 테두리 쪽 각도에 따른 이방성 하이라이트
    aniso = np.clip(np.cos(2 * (ANG + 0.8)), 0, 1) ** 6
    shade(arr, (RAD > rr(7.72)) * aniso, 40)
    arr[..., 3] = np.where(RAD <= 128, 255, 0)
    return arr


def glow_texture():
    s, ctx = surface()
    ctx.set_source_rgb(0, 0, 0); ctx.paint()
    ctx.set_operator(cairo.OPERATOR_ADD)
    # 렌즈 코어
    g = cairo.RadialGradient(C, C, 0, C, C, rr(2.25))
    g.add_color_stop_rgba(0, 0.95, 1.0, 1.0, 1); g.add_color_stop_rgba(0.45, 0.35, 0.85, 1.0, 1)
    g.add_color_stop_rgba(0.85, 0.45, 0.25, 0.95, 0.9); g.add_color_stop_rgba(1, 0.2, 0.05, 0.4, 0)
    circle(ctx, rr(2.25)); ctx.set_source(g); ctx.fill()
    # 날개 가장자리의 청록 회로선
    for a in VANE_ANGLES:
        vane_path(ctx, a, rr(2.3), rr(5.9), math.radians(58), math.radians(17))
        ctx.set_line_width(1.2); ctx.set_source_rgba(0.25, 0.8, 1.0, 0.85); ctx.stroke()
        # 날개 사이의 보라 에너지 결
        b = a + math.radians(60)
        ctx.new_path()
        ctx.arc(C, C, rr(4.4), b - 0.35, b + 0.35)
        ctx.set_line_width(1.0); ctx.set_source_rgba(0.6, 0.3, 1.0, 0.7); ctx.stroke()
    # 링 턱 위 보라 실선
    ctx.new_path(); circle(ctx, rr(6.1)); ctx.set_line_width(1.3); ctx.set_source_rgba(0.55, 0.3, 1.0, 0.9); ctx.stroke()
    # 외곽 띠의 마디 사이 청록 점등
    for i in range(12):
        a = math.radians(i * 30)
        ctx.new_path()
        ctx.arc(C + math.cos(a) * rr(6.85), C + math.sin(a) * rr(6.85), 2.4, 0, 2 * math.pi)
        ctx.set_source_rgba(0.3, 0.9, 1.0, 1); ctx.fill()
    arr = to_np(s)
    arr[..., 3] = 255
    return arr


def back_texture():
    s, ctx = surface()
    g = cairo.RadialGradient(C, C, 0, C, C, 128)
    g.add_color_stop_rgba(0, *hexc("#4a525f")); g.add_color_stop_rgba(0.85, *hexc("#323843")); g.add_color_stop_rgba(1, *hexc("#8c96a4"))
    circle(ctx, 128); ctx.set_source(g); ctx.fill()
    # 기계 가공 홈
    ctx.set_line_width(1.0)
    for r, a in [(rr(2.0), 0.5), (rr(3.6), 0.35), (rr(5.2), 0.35), (rr(6.6), 0.4), (rr(7.7), 0.6)]:
        ctx.new_path(); circle(ctx, r); ctx.set_source_rgba(0.08, 0.09, 0.12, a); ctx.stroke()
        ctx.new_path(); circle(ctx, r + 1.2); ctx.set_source_rgba(0.75, 0.8, 0.88, a * 0.5); ctx.stroke()
    # 리벳
    for i in range(12):
        a = math.radians(i * 30 + 15)
        x, y = C + math.cos(a) * rr(7.1), C + math.sin(a) * rr(7.1)
        ctx.new_path(); ctx.arc(x, y, 2.6, 0, 2 * math.pi); ctx.set_source_rgba(*hexc("#c3cad4")); ctx.fill()
        ctx.new_path(); ctx.arc(x + 0.6, y + 0.6, 2.6, 0, 2 * math.pi); ctx.set_source_rgba(0, 0, 0, 0.35); ctx.fill()
    # 각인: 가운데 작은 공명 문양 (오목하게)
    for a in VANE_ANGLES:
        vane_path(ctx, a, rr(0.6), rr(1.8), math.radians(50), math.radians(20))
        ctx.set_source_rgba(0.1, 0.12, 0.16, 0.6); ctx.fill()
    arr = to_np(s)
    inside = (RAD <= 128).astype(float)
    shade(arr, inside * BRUSH, 12)
    shade(arr, inside * GRAIN, 4)
    arr[..., 3] = np.where(RAD <= 128, 255, 0)
    # 모서리 단색 영역: 가죽(좌상) / 금속(우상) – ShieldMesh 의 끈·손잡이가 쓴다
    leather = np.array([110, 70, 44], float)
    for yv in range(0, 24):
        for xv in range(0, 24):
            n = rng.normal(0, 6)
            stitch = (yv in (4, 19)) and xv % 3 == 0
            col = np.array([190, 160, 120]) if stitch else leather + n
            arr[yv, xv] = [*col, 255]
            mv = 150 + (yv - 12) * 1.5 + rng.normal(0, 4)
            arr[yv, 232 + xv] = [mv * 0.92, mv * 0.96, mv * 1.05, 255]
    return arr


# ─────────────────────────── 16x16 재료 아이템 ───────────────────────────
def pixel_item(kind):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    from PIL import ImageDraw
    d = ImageDraw.Draw(img)
    if kind == "ingot":
        top, left, right, line = (150, 162, 198), (92, 96, 150), (60, 64, 112), (24, 24, 44)
        d.polygon([(2, 8), (8, 5), (14, 8), (8, 11)], fill=top)
        d.polygon([(2, 8), (8, 11), (8, 13), (2, 10)], fill=left)
        d.polygon([(8, 11), (14, 8), (14, 10), (8, 13)], fill=right)
        for p in [(4, 8), (5, 8), (6, 7), (7, 7)]:
            px[p] = (120, 230, 255, 255)
        d.line([(2, 8), (8, 5), (14, 8)], fill=(205, 214, 240))
        d.line([(2, 10), (8, 13), (14, 10)], fill=line)
        d.line([(2, 8), (2, 10)], fill=line); d.line([(14, 8), (14, 10)], fill=line)
    elif kind == "sheet":
        top, edge, line = (138, 150, 188), (70, 74, 120), (22, 22, 40)
        d.polygon([(1, 8), (8, 4), (15, 8), (8, 12)], fill=top)
        d.polygon([(1, 8), (8, 12), (8, 13), (1, 9)], fill=edge)
        d.polygon([(8, 12), (15, 8), (15, 9), (8, 13)], fill=(52, 56, 96))
        d.line([(1, 8), (8, 4), (15, 8)], fill=(210, 218, 244))
        d.line([(1, 9), (8, 13), (15, 9)], fill=line)
        for i in range(4):
            px[(5 + i, 7 - i // 2)] = (130, 225, 255, 255)
        for p in [(9, 9), (10, 9), (11, 8)]:
            px[p] = (170, 120, 255, 255)
    else:  # raw
        rng2 = np.random.default_rng(3)
        pts = []
        for i in range(9):
            a = 2 * math.pi * i / 9
            r = 5.6 + rng2.uniform(-1.2, 1.0)
            pts.append((8 + math.cos(a) * r, 8.5 + math.sin(a) * r * 0.85))
        d.polygon(pts, fill=(58, 46, 104), outline=(22, 16, 40))
        for yv in range(16):
            for xv in range(16):
                if px[xv, yv][3] == 0:
                    continue
                if px[xv, yv][:3] == (22, 16, 40):
                    continue
                t = (xv - yv) / 16
                base = np.array([70, 56, 124]) + t * np.array([30, 26, 40]) + rng2.normal(0, 7)
                px[xv, yv] = (*[int(max(0, min(255, c))) for c in base], 255)
        for p in [(6, 6), (7, 6), (6, 7), (10, 9), (11, 9), (9, 11), (5, 10)]:
            px[p] = (110, 225, 255, 255)
        for p in [(7, 5), (11, 8), (4, 9)]:
            px[p] = (225, 250, 255, 255)
    return img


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


def make_sounds():
    r = np.random.default_rng(11)
    snd = {}
    for v in (1, 2):
        d = 0.05 * v
        snd[f"block{v}"] = fit(partials(0.9, [523, 1307, 2231, 3467, 4871], [0.45, 0.32, 0.22, 0.14, 0.09],
                                         [1, 0.7, 0.55, 0.4, 0.25], detune=0.03, rng_=r), 0.9) \
            + 0.8 * fit(noise_burst(0.1, 0.012, hp=6), 0.9) + 0.9 * fit(thump(0.3, 180 + 20 * v, 70, 0.07), 0.9)
        snd[f"ricochet{v}"] = fit(sweep_tone(0.55, 3100 + 200 * v, 1700, 0.22), 0.6) * 0.9 \
            + fit(partials(0.6, [2400, 3720, 5100], [0.25, 0.16, 0.1], [0.6, 0.4, 0.3], 0.04, r), 0.6) \
            + 0.6 * fit(noise_burst(0.05, 0.006, hp=4), 0.6)
        snd[f"impact{v}"] = fit(partials(0.7, [196, 441, 977, 1650], [0.3, 0.2, 0.14, 0.08], [1, 0.8, 0.5, 0.3], 0.04, r), 0.7) \
            + 1.1 * fit(thump(0.35, 140, 50, 0.09), 0.7) + 0.7 * fit(noise_burst(0.12, 0.02 + d * 0.1, lp=3), 0.7)
    snd["throw1"] = 1.4 * whoosh(0.45, True) + 0.25 * fit(sweep_tone(0.45, 220, 520, 0.3), 0.45)
    snd["throw2"] = 1.4 * whoosh(0.42, True) + 0.25 * fit(sweep_tone(0.42, 240, 560, 0.3), 0.42)
    snd["fly1"] = 0.9 * whoosh(0.3, False) + 0.12 * fit(sweep_tone(0.3, 330, 300, 0.2), 0.3)
    snd["recall1"] = 0.35 * fit(sweep_tone(0.6, 260, 880, 0.5), 0.6) + 0.25 * fit(sweep_tone(0.6, 390, 1320, 0.45), 0.6) \
        + 0.7 * whoosh(0.6, True)
    snd["catch1"] = 1.0 * fit(thump(0.35, 160, 60, 0.06), 0.45) \
        + 0.5 * fit(partials(0.45, [740, 1630, 2890], [0.2, 0.14, 0.08], [1, 0.6, 0.4], 0.02, r), 0.45)
    snd["perfect_catch1"] = 1.0 * fit(thump(0.4, 170, 60, 0.07), 0.9) \
        + fit(partials(0.9, [587, 880, 1318, 1975, 2637], [0.5, 0.42, 0.3, 0.2, 0.12], [0.8, 0.7, 0.5, 0.4, 0.25], 0.01, r), 0.9) \
        + 0.4 * fit(sweep_tone(0.6, 880, 1760, 0.35), 0.9)
    snd["bash1"] = 1.4 * fit(thump(0.45, 120, 45, 0.1), 0.55) + 0.6 * fit(noise_burst(0.2, 0.03, lp=4), 0.55) \
        + 0.45 * fit(partials(0.55, [330, 790, 1470], [0.22, 0.15, 0.09], [1, 0.6, 0.4], 0.03, r), 0.55)
    snd["land1"] = 1.6 * fit(thump(1.0, 95, 35, 0.22), 1.1) + 0.8 * fit(noise_burst(0.6, 0.12, lp=8), 1.1) \
        + 0.4 * fit(partials(1.1, [262, 523, 1046, 1568], [0.6, 0.45, 0.3, 0.2], [1, 0.6, 0.4, 0.3], 0.01, r), 1.1)

    out_dir = os.path.join(ASSETS, "sounds/shield")
    os.makedirs(out_dir, exist_ok=True)
    tmp = tempfile.mkdtemp()
    for name, x in snd.items():
        x = x / (np.max(np.abs(x)) + 1e-9) * 0.89
        fade = int(SR * 0.01)
        x[-fade:] *= np.linspace(1, 0, fade)
        wav = os.path.join(tmp, name + ".wav")
        with wave.open(wav, "wb") as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
            w.writeframes((x * 32767).astype(np.int16).tobytes())
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-c:a", "libvorbis", "-q:a", "5",
                        os.path.join(out_dir, name + ".ogg")], check=True)
    return sorted(snd)


# ─────────────────────────── 모션 ───────────────────────────
MIRROR_PART = {"rightArm": "leftArm", "leftArm": "rightArm", "rightLeg": "leftLeg", "leftLeg": "rightLeg"}


def mirror_move(m):
    out = {}
    for k, v in m.items():
        if isinstance(v, dict):
            nv = {}
            for axis, val in v.items():
                nv[axis] = -val if axis in ("yaw", "roll", "x") else val
            out[MIRROR_PART.get(k, k)] = nv
        else:
            out[k] = v
    return out


def emote(name, end, moves, loop=False, ret=0, stop=None):
    return {
        "name": name,
        "author": "resonite_shield",
        "description": "Resonite Shield motion",
        "emote": {
            "beginTick": 0,
            "endTick": end,
            "stopTick": stop if stop is not None else end + 3,
            "isLoop": loop,
            "returnTick": ret,
            "nsfw": False,
            "degrees": False,
            "moves": moves,
        },
    }


def kf(tick, ease="EASEINOUTQUAD", **parts):
    out = []
    for part, axes in parts.items():
        out.append({"tick": tick, "easing": ease, "turn": 0, part: axes})
    return out


def frames(spec):
    moves = []
    for tick, ease, parts in spec:
        moves += kf(tick, ease, **parts)
    return moves


# 방패 팔: 바닐라 방어 자세(팔 pitch -0.94, yaw -0.52)에 맞춰야 방패 표시 변환과 어긋나지 않는다.
GUARD_ARM = {"pitch": -0.94, "yaw": -0.52, "roll": 0.0}
SUPPORT_ARM = {"pitch": -0.35, "yaw": 0.22, "roll": 0.05}

# 1.1.4 모션 규칙 (사용자 피드백 · 분석 결과)
#  - head 는 절대 건드리지 않는다: 머리가 시선을 따라가지 않게 되고, 웅크리기에서 몸과 분리된다.
#  - torso 는 yaw(비틀기)만, pitch 는 동작 모션에서 ±0.14(8도) 이하. 방어 루프는 pitch 0.
#  - 다리는 방어 루프에서 쓰지 않는다: 걷는 동안 다리가 굳어 미끄러지듯 보였다. 동작 모션에서만 ±0.12 이하.
#  - 웅크리기용(_c)은 팔만 남긴 판을 자동으로 만든다 (바닐라 웅크리기 자세를 그대로 살림).
#  - 서버가 이미 방패를 날린 뒤에 모션이 도착하므로, 투척은 감은 자세에서 바로 시작해 2틱 만에 놓는다.
ANIMS = {
    "guard": (20, True, 0, [
        (0, "EASEINOUTSINE", {"rightArm": GUARD_ARM, "leftArm": SUPPORT_ARM, "torso": {"yaw": -0.12}}),
        (10, "EASEINOUTSINE", {"rightArm": {"pitch": -0.98, "yaw": -0.52, "roll": 0.0},
                               "leftArm": {"pitch": -0.38, "yaw": 0.22, "roll": 0.05}, "torso": {"yaw": -0.14}}),
        (20, "EASEINOUTSINE", {"rightArm": GUARD_ARM, "leftArm": SUPPORT_ARM, "torso": {"yaw": -0.12}}),
    ]),
    # 원반 던지기 백핸드: 감은 자세에서 시작 → 2틱 만에 팔을 뻗어 놓음 → 천천히 돌아옴
    "throw": (12, False, 0, [
        (0, "LINEAR", {"rightArm": {"pitch": -1.2, "yaw": -1.15, "roll": -0.2}, "torso": {"yaw": -0.35, "pitch": 0.06},
                       "leftArm": {"pitch": -0.45, "yaw": 0.3, "roll": 0.0}}),
        (2, "EASEOUTCUBIC", {"rightArm": {"pitch": -1.55, "yaw": 0.7, "roll": 0.15}, "torso": {"yaw": 0.3, "pitch": 0.08},
                             "leftArm": {"pitch": 0.2, "yaw": -0.2, "roll": 0.0},
                             "rightLeg": {"pitch": -0.1}, "leftLeg": {"pitch": 0.1}}),
        (5, "EASEINOUTQUAD", {"rightArm": {"pitch": -1.4, "yaw": 0.6, "roll": 0.1}, "torso": {"yaw": 0.25, "pitch": 0.06}}),
        (12, "EASEINOUTSINE", {"rightArm": {"pitch": -0.15, "yaw": 0.05, "roll": 0.0}, "torso": {"yaw": 0.0, "pitch": 0.0},
                               "leftArm": {"pitch": 0.0, "yaw": 0.0, "roll": 0.0},
                               "rightLeg": {"pitch": 0.0}, "leftLeg": {"pitch": 0.0}}),
    ]),
    # 쉴드 배시: 방어 자세에서 어깨를 넣어 짧게 밀어 찍기
    "bash": (10, False, 0, [
        (0, "EASEINQUAD", {"rightArm": GUARD_ARM, "leftArm": SUPPORT_ARM, "torso": {"yaw": -0.12, "pitch": 0.0}}),
        (2, "EASEOUTBACK", {"rightArm": {"pitch": -1.3, "yaw": -0.28, "roll": 0.0}, "torso": {"pitch": 0.14, "yaw": -0.3},
                            "leftArm": {"pitch": 0.3, "yaw": 0.1, "roll": 0.0},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.1}}),
        (4, "EASEINOUTQUAD", {"rightArm": {"pitch": -1.25, "yaw": -0.3, "roll": 0.0}, "torso": {"pitch": 0.12, "yaw": -0.28}}),
        (10, "EASEINOUTSINE", {"rightArm": GUARD_ARM, "leftArm": SUPPORT_ARM, "torso": {"pitch": 0.0, "yaw": -0.12},
                               "rightLeg": {"pitch": 0.0}, "leftLeg": {"pitch": 0.0}}),
    ]),
    # 일반 캐치: 팔을 뻗어 받고 충격에 살짝 밀림
    "catch": (12, False, 0, [
        (0, "EASEOUTQUAD", {"rightArm": {"pitch": -1.5, "yaw": 0.1, "roll": 0.0}, "torso": {"pitch": 0.0, "yaw": 0.0}}),
        (2, "EASEOUTCUBIC", {"rightArm": {"pitch": -1.05, "yaw": -0.35, "roll": 0.0}, "torso": {"pitch": -0.08, "yaw": 0.12}}),
        (12, "EASEINOUTSINE", {"rightArm": {"pitch": 0.0, "yaw": 0.0, "roll": 0.0}, "torso": {"pitch": 0.0, "yaw": 0.0}}),
    ]),
    # 노딜레이 방어 캐치: 받자마자 방어 자세로 꽂힘
    "perfect_catch": (10, False, 0, [
        (0, "EASEOUTQUAD", {"rightArm": {"pitch": -1.3, "yaw": -0.2, "roll": 0.0}, "torso": {"pitch": 0.0, "yaw": 0.0}}),
        (2, "EASEOUTBACK", {"rightArm": {"pitch": -0.85, "yaw": -0.58, "roll": 0.0}, "torso": {"pitch": 0.1, "yaw": -0.18},
                            "rightLeg": {"pitch": -0.1}, "leftLeg": {"pitch": 0.08}}),
        (10, "EASEINOUTSINE", {"rightArm": GUARD_ARM, "leftArm": SUPPORT_ARM, "torso": {"pitch": 0.0, "yaw": -0.12},
                               "rightLeg": {"pitch": 0.0}, "leftLeg": {"pitch": 0.0}}),
    ]),
    # 귀환 호출: 방패를 받을 (빈) 손을 앞으로 뻗어 부름
    "recall": (12, False, 0, [
        (0, "EASEOUTQUAD", {"rightArm": {"pitch": -0.4, "yaw": 0.0, "roll": 0.0}}),
        (3, "EASEOUTBACK", {"rightArm": {"pitch": -1.6, "yaw": 0.05, "roll": 0.0}, "torso": {"yaw": -0.12}}),
        (8, "EASEINOUTQUAD", {"rightArm": {"pitch": -1.5, "yaw": 0.05, "roll": 0.0}}),
        (12, "EASEINOUTSINE", {"rightArm": {"pitch": 0.0, "yaw": 0.0, "roll": 0.0}, "torso": {"yaw": 0.0}}),
    ]),
}

ARM_PARTS = {"rightArm", "leftArm"}


# 바닐라는 웅크리면 몸통을 0.5 숙이고 두 팔 pitch 에 +0.4 를 더한다 (BipedEntityModel.setAngles).
# 모션이 팔 pitch 를 덮어쓰면 이 +0.4 가 사라져 몸에 비해 팔이 0.4(23도) 들려 "어깨가 올라가" 보인다 (1.1.5 사용자 보고).
SNEAK_ARM_PITCH = 0.4


def arms_only(moves):
    """웅크리기용: 팔 키프레임만 남기고, 바닐라 웅크리기 보정(+0.4)을 팔 pitch 에 더한다."""
    out = []
    for m in moves:
        if not any(k in ARM_PARTS for k in m):
            continue
        nm = {}
        for k, v in m.items():
            if k in ARM_PARTS and isinstance(v, dict):
                v = dict(v)
                if "pitch" in v:
                    v["pitch"] = round(v["pitch"] + SNEAK_ARM_PITCH, 4)
            nm[k] = v
        out.append(nm)
    return out


def make_animations():
    out_dir = os.path.join(ASSETS, "player_animation")
    os.makedirs(out_dir, exist_ok=True)
    for f in os.listdir(out_dir):
        if f.endswith(".json"):
            os.remove(os.path.join(out_dir, f))
    names = []
    for key, (end, loop, ret, spec) in ANIMS.items():
        moves = frames(spec)
        # 1.1.6: 웅크리기용(_c)은 만들지 않는다. playerAnimator 는 한 부위의 축 하나만 움직여도 그 부위의 위치까지
        # 서 있는 자세 기본값으로 덮어써서, 웅크릴 때 팔 어깨 높이가 3.2px 올라갔다. 웅크리면 모션을 끄고 바닐라 자세를 쓴다.
        for crouch in (False,):
            base = moves
            suffix = ""
            stop = end if loop else None
            right = emote(f"resonite_{key}{suffix}", end, base, loop=loop, ret=ret, stop=stop)
            left = emote(f"resonite_{key}{suffix}_l", end, [mirror_move(m) for m in base], loop=loop, ret=ret, stop=stop)
            for data in (right, left):
                with open(os.path.join(out_dir, data["name"] + ".json"), "w") as f:
                    json.dump(data, f, indent=2)
                names.append(data["name"])
    return names


if __name__ == "__main__":
    import sys
    if "--anims" in sys.argv:
        print("animations:", make_animations())
        raise SystemExit
    front = front_texture()
    save(front, os.path.join(TEX, "entity/shield/resonite_front.png"))
    save(back_texture(), os.path.join(TEX, "entity/shield/resonite_back.png"))
    save(glow_texture(), os.path.join(TEX, "entity/shield/resonite_glow.png"))
    for kind, name in [("raw", "raw_resonite"), ("ingot", "resonite_ingot"), ("sheet", "resonite_sheet")]:
        p = os.path.join(TEX, "item", name + ".png")
        os.makedirs(os.path.dirname(p), exist_ok=True)
        pixel_item(kind).save(p)
    icon = Image.fromarray(front.clip(0, 255).astype(np.uint8), "RGBA").resize((128, 128), Image.LANCZOS)
    icon.save(os.path.join(ASSETS, "icon_shield.png"))  # 모드 아이콘(icon.png)은 방패+고리를 합친 그림
    print("sounds:", make_sounds())
    print("animations:", make_animations())
