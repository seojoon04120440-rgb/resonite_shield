#!/usr/bin/env python3
"""ShieldMesh.java 와 같은 단면으로 방패를 그려 보는 미리보기 (게임 화면이 아닌 자체 렌더러)."""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TEX = os.path.join(ROOT, "src/main/resources/assets/resonite_shield/textures/entity/shield")
FRONT = np.asarray(Image.open(os.path.join(TEX, "resonite_front.png")).convert("RGBA"), float)
BACK = np.asarray(Image.open(os.path.join(TEX, "resonite_back.png")).convert("RGBA"), float)
GLOW = np.asarray(Image.open(os.path.join(TEX, "resonite_glow.png")).convert("RGB"), float)
TEX_R = 8.45
SEG = 200   # 게임은 64. 미리보기는 텍스처가 보이도록 잘게 나눈다
SUB = 4


def dish(r):
    return 2.6 - 1.5 * (r / 8) ** 2


def profile():
    P = []
    for i in range(6):
        r = 2.2 * i / 5
        P.append((r, 3.0 - 0.25 * (r / 2.2) ** 2, 0))
    P.append((2.5, dish(2.5), 0))
    for i in range(1, 8):
        r = 2.5 + 3.5 * i / 7
        P.append((r, dish(r), 0))
    P.append((6.2, dish(6.2) + 0.24, 0))
    for i in range(1, 5):
        r = 6.2 + 1.3 * i / 4
        P.append((r, dish(r) + 0.24, 0))
    P.append((7.7, dish(7.7) + 0.10, 0))
    P += [(8.0, dish(8.0) + 0.16, 1), (8.25, 1.05, 1), (8.42, 0.78, 1), (8.45, 0.45, 1), (8.30, 0.15, 1), (8.0, 0.0, 2)]
    for i in range(1, 9):
        r = 8.0 * (1 - i / 8)
        P.append((r, 1.9 - 1.9 * (r / 8) ** 2, 2))
    return P


def back_z(r):
    return 1.9 - 1.9 * (r / 8) ** 2


def boxes():
    zb = back_z(3.2)
    out = [(-0.8, 2.4, -2.4, 0.8, 3.4, zb + 0.1, "m"), (-0.8, -3.4, -2.4, 0.8, -2.4, zb + 0.1, "m"),
           (-0.7, -3.4, -2.6, 0.7, 3.4, -1.6, "m")]
    zs = back_z(4.8)
    for y in (4.6, -5.6):
        out += [(-3.6, y, zs - 1.4, 3.6, y + 1.0, zs - 0.8, "l"),
                (-4.6, y - 0.2, zs - 1.4, -3.4, y + 1.2, zs + 0.2, "m"),
                (3.4, y - 0.2, zs - 1.4, 4.6, y + 1.2, zs + 0.2, "m")]
    return out


def sample(tex, u, v):
    h, w = tex.shape[:2]
    x = min(w - 1, max(0, int(u * w)))
    y = min(h - 1, max(0, int(v * h)))
    return tex[y, x]


def build_quads():
    P = profile()
    quads = []  # (verts[4][3], normal, color)
    sub = []
    for i in range(len(P) - 1):
        r0, z0, _ = P[i]
        r1, z1, mat = P[i + 1]
        for k in range(SUB):
            t0, t1 = k / SUB, (k + 1) / SUB
            sub.append((r0 + (r1 - r0) * t0, z0 + (z1 - z0) * t0, r0 + (r1 - r0) * t1, z0 + (z1 - z0) * t1, mat))
    for r0, z0, r1, z1, mat in sub:
        dr, dz = r1 - r0, z1 - z0
        L = math.hypot(dr, dz) or 1
        nr, nz = -dz / L, dr / L
        for j in range(SEG):
            a0, a1 = 2 * math.pi * j / SEG, 2 * math.pi * (j + 1) / SEG
            vs = [(r0 * math.cos(a0), r0 * math.sin(a0), z0), (r1 * math.cos(a0), r1 * math.sin(a0), z1),
                  (r1 * math.cos(a1), r1 * math.sin(a1), z1), (r0 * math.cos(a1), r0 * math.sin(a1), z0)]
            am = (a0 + a1) / 2
            n = (nr * math.cos(am), nr * math.sin(am), nz)
            cx = sum(v[0] for v in vs) / 4
            cy = sum(v[1] for v in vs) / 4
            back = mat == 2
            u = 0.5 + (-cx if back else cx) / (2 * TEX_R)
            v = 0.5 - cy / (2 * TEX_R)
            col = sample(BACK if back else FRONT, u, v)[:3].copy()
            if mat == 0:
                col = np.minimum(255, col + sample(GLOW, u, v) * 0.9)
            quads.append((vs, n, col, back))
    for x0, y0, z0, x1, y1, z1, kind in boxes():
        col = np.array([110, 70, 44.0]) if kind == "l" else np.array([150, 156, 168.0])
        faces = [
            ([(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)], (0, 0, 1)),
            ([(x1, y0, z0), (x0, y0, z0), (x0, y1, z0), (x1, y1, z0)], (0, 0, -1)),
            ([(x1, y0, z1), (x1, y0, z0), (x1, y1, z0), (x1, y1, z1)], (1, 0, 0)),
            ([(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)], (-1, 0, 0)),
            ([(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)], (0, 1, 0)),
            ([(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)], (0, -1, 0)),
        ]
        for vs, n in faces:
            quads.append((vs, n, col, True))
    return quads


def rot(yaw, pitch):
    cy, sy, cp, sp = math.cos(yaw), math.sin(yaw), math.cos(pitch), math.sin(pitch)
    Ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    Rx = np.array([[1, 0, 0], [0, cp, -sp], [0, sp, cp]])
    return Rx @ Ry


def render(quads, yaw, pitch, size=420, scale=22):
    R = rot(yaw, pitch)
    light = np.array([-0.4, 0.6, 0.7])
    light /= np.linalg.norm(light)
    img = Image.new("RGB", (size, size), (34, 36, 44))
    d = ImageDraw.Draw(img)
    items = []
    for vs, n, col, _ in quads:
        tv = [R @ np.array(v) for v in vs]
        tn = R @ np.array(n)
        depth = sum(v[2] for v in tv) / 4
        items.append((depth, tv, tn, col))
    items.sort(key=lambda t: t[0])
    for depth, tv, tn, col in items:
        lam = 0.35 + 0.65 * max(0.0, float(np.dot(tn, light))) if tn[2] >= 0 else 0.35 + 0.65 * max(0.0, float(np.dot(-tn, light)))
        c = tuple(int(min(255, x * lam)) for x in col)
        pts = [(size / 2 + v[0] * scale, size / 2 - v[1] * scale) for v in tv]
        d.polygon(pts, fill=c)
    return img


if __name__ == "__main__":
    q = build_quads()
    views = [render(q, math.radians(-25), math.radians(15)),
             render(q, math.radians(90), math.radians(5)),
             render(q, math.radians(205), math.radians(15))]
    out = Image.new("RGB", (420 * 3, 420), (34, 36, 44))
    for i, v in enumerate(views):
        out.paste(v, (i * 420, 0))
    path = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "preview.png")
    out.save(path)
    print(path)
