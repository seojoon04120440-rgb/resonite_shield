#!/usr/bin/env python3
"""RingMesh.java 와 같은 단면으로 고리를 그려 보는 미리보기 (게임 화면이 아닌 자체 렌더러)."""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
T = os.path.join(ROOT, "src/main/resources/assets/hero_arsenal/textures/entity")
BASE = np.asarray(Image.open(os.path.join(T, "band_base.png")).convert("RGB"), float)
GLOW = np.asarray(Image.open(os.path.join(T, "band_glow.png")).convert("L"), float) / 255
PROFILE = [(-0.07, -0.15), (0.03, -0.15), (0.07, -0.11), (0.07, -0.045), (0.105, 0.0),
           (0.07, 0.045), (0.07, 0.11), (0.03, 0.15), (-0.07, 0.15), (-0.095, 0.08), (-0.095, -0.08)]
TINTS = [(1.0, 0.62, 0.18), (0.3, 0.78, 1.0)]


def seg_v():
    lens = [math.dist(PROFILE[i], PROFILE[(i + 1) % len(PROFILE)]) for i in range(len(PROFILE))]
    tot, acc, out = sum(lens), 0, []
    for l in lens:
        out.append((acc / tot, (acc + l) / tot)); acc += l
    return out


SV = seg_v()


def ring_quads(R, center, rot, tint, seg=96, sub=3):
    quads = []
    cr = sum(p[0] for p in PROFILE) / len(PROFILE); cz = sum(p[1] for p in PROFILE) / len(PROFILE)
    for i in range(len(PROFILE)):
        a, b = PROFILE[i], PROFILE[(i + 1) % len(PROFILE)]
        dr, dz = b[0] - a[0], b[1] - a[1]
        l = math.hypot(dr, dz); nr, nz = -dz / l, dr / l
        if nr * ((a[0] + b[0]) / 2 - cr) + nz * ((a[1] + b[1]) / 2 - cz) < 0: nr, nz = -nr, -nz
        for k in range(sub):
            t0, t1 = k / sub, (k + 1) / sub
            pa = (a[0] + dr * t0, a[1] + dz * t0); pb = (a[0] + dr * t1, a[1] + dz * t1)
            v = SV[i][0] + (SV[i][1] - SV[i][0]) * (t0 + t1) / 2
            for j in range(seg):
                th0, th1 = 2 * math.pi * j / seg, 2 * math.pi * (j + 1) / seg
                pts = []
                for (r_, z_), th in [(pa, th0), (pb, th0), (pb, th1), (pa, th1)]:
                    rr = (1 + r_) * R
                    pts.append(rot @ np.array([rr * math.cos(th), rr * math.sin(th), z_ * R]) + center)
                thm = (th0 + th1) / 2
                n = rot @ np.array([nr * math.cos(thm), nr * math.sin(thm), nz])
                u = (j + 0.5) / seg * 4 % 1
                x = min(255, int(u * 256)); y = min(63, int(v * 64))
                col = BASE[y, x] / 255
                gl = GLOW[y, x]
                quads.append((pts, n, col, gl, tint))
    return quads


def rot_xyz(ax, ay, az):
    cx, sx, cy, sy, cz, sz = math.cos(ax), math.sin(ax), math.cos(ay), math.sin(ay), math.cos(az), math.sin(az)
    Rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    Ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    Rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return Rx @ Ry @ Rz


def draw(quads, size=520, scale=180, cam=(0.0, 0.0)):
    img = Image.new("RGB", (size, size), (22, 22, 28))
    d = ImageDraw.Draw(img)
    light = np.array([-0.4, 0.6, 0.7]); light /= np.linalg.norm(light)
    quads.sort(key=lambda q: sum(p[2] for p in q[0]))
    for pts, n, col, gl, tint in quads:
        lam = 0.3 + 0.7 * abs(float(np.dot(n, light)))
        spec = max(0.0, float(np.dot(n, np.array([0, 0, 1])))) ** 12 * 0.5
        c = col * lam + spec + np.array(tint) * gl * 1.1
        c = tuple(int(min(1, x) * 255) for x in c)
        d.polygon([(size / 2 + p[0] * scale, size / 2 - p[1] * scale) for p in pts], fill=c)
    return img


if __name__ == "__main__":
    a = ring_quads(1.0, np.array([0, 0, 0]), rot_xyz(1.0, 0.35, 0.2), TINTS[0])
    a += ring_quads(0.82, np.array([0, 0, 0.05]), rot_xyz(-0.7, -0.45, 0.6), TINTS[0])
    left = draw(a)
    b = []
    for i in range(10):
        ang = i * 2 * math.pi / 10
        c = np.array([math.cos(ang) * 1.6, math.sin(ang) * 1.6, 0])
        b += ring_quads(0.33, c, rot_xyz(0.5, 0.6 * math.cos(ang), ang), TINTS[1], seg=48, sub=2)
    right = draw(b, scale=110)
    out = Image.new("RGB", (1040, 520)); out.paste(left, (0, 0)); out.paste(right, (520, 0))
    out.save(sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "preview.png"))
