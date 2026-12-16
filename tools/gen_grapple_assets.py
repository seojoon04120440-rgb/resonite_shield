#!/usr/bin/env python3
"""그래플 커프 리소스: 커프 텍스처(황동·강철·섬유 + 발광), 아이템 아이콘, 효과음, 3인칭 모션.
실행 (프로젝트 루트): python3 tools/gen_grapple_assets.py   /  모션만: --anims"""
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
    yy, xx = np.mgrid[0:32, 0:32].astype(int)
    n = noise(32, 32, 4)
    brass = np.stack([188 + 40 * n, 140 + 34 * n, 58 + 22 * n], -1)
    brass[yy % 8 == 0] *= 0.62                                       # 새긴 홈
    brass[yy % 8 == 1] = brass[yy % 8 == 1] * 1.12                    # 홈 아래 반짝임
    brass[(xx % 8 == 4) & (yy % 8 == 4)] = [236, 214, 150]            # 리벳
    brass[(xx % 8 == 4) & (yy % 8 == 5)] = [120, 86, 34]
    base[:, 0:32] = brass
    # 강철 [32,48): 결 무늬
    sn = noise(32, 16, 2)
    steel = np.stack([84 + 26 * sn, 90 + 26 * sn, 102 + 28 * sn], -1)
    steel[:, 1::3] *= 0.9
    steel[::8] *= 0.7
    base[:, 32:48] = steel
    # 섬유 [48,64): 감긴 흰 실 (사선 줄무늬)
    fy, fx = np.mgrid[0:32, 0:16]
    stripe = ((fx + fy) % 3 == 0)
    fiber = np.full((32, 16, 3), 236.0)
    fiber[stripe] = [196, 204, 214]
    fiber[:, 0] = fiber[:, 15] = [170, 176, 186]
    base[:, 48:64] = fiber
    glow[:, 48:64] = 0.0
    glow[8:24, 50:62] = 0.55                                          # 압력계 유리 (호박색은 발광 색에서)
    b = np.dstack([np.clip(base, 0, 255), np.full((H, W), 255)]).astype(np.uint8)
    g = np.clip(glow, 0, 1)
    gi = np.dstack([g * 255, g * 170, g * 60, g * 255]).astype(np.uint8)

    # 아이콘 16x16
    fiber_i = np.zeros((16, 16, 4), np.uint8)
    for k in range(5):
        cy = 4 + k * 2
        for x in range(3, 13):
            y = cy + (1 if (x + k) % 4 < 2 else 0)
            fiber_i[y, x] = [240, 244, 250, 255] if k % 2 == 0 else [200, 208, 220, 255]
    fiber_i[3:14, 2] = [180, 186, 196, 255]
    fiber_i[3:14, 13] = [180, 186, 196, 255]

    spool = np.zeros((16, 16, 4), np.uint8)
    for x in range(16):
        for y in range(16):
            if 2 <= x <= 3 or 12 <= x <= 13:
                if 2 <= y <= 13:
                    spool[y, x] = [214, 168, 72, 255] if (y % 3) else [150, 110, 40, 255]
            elif 4 <= x <= 11 and 4 <= y <= 11:
                spool[y, x] = [238, 242, 248, 255] if (x + y) % 3 else [190, 198, 210, 255]
    spool[7:9, 0:16] = np.where(spool[7:9, 0:16, 3:4] == 0, [92, 98, 110, 255], spool[7:9, 0:16])
    return b, gi, fiber_i, spool


def clicks(dur, rate, seed):
    n = int(SR * dur)
    x = np.zeros(n)
    rng = np.random.default_rng(seed)
    step = int(SR / rate)
    for i in range(0, n - 400, step):
        x[i:i + 400] += rng.standard_normal(400) * np.exp(-np.arange(400) / 60)
    return x


def make_sounds():
    s = {}
    s["cuffs_fire1"] = 0.9 * fit(noise_burst(0.18, 0.04, hp=2.5, seed=60), 0.35) + 0.8 * fit(sweep(0.25, 1400, 300, 0.07), 0.35)
    s["cuffs_attach1"] = 1.2 * fit(thump(0.3, 240, 110, 0.05), 0.3) + 0.4 * crackle(0.3, 5, 61)
    s["cuffs_reel1"] = 0.8 * fit(clicks(0.6, 28, 62), 0.6) + 0.3 * fit(sweep(0.6, 300, 360, 0.6), 0.6)
    s["cuffs_release1"] = 0.9 * whoosh(0.5, True, 63) + 0.3 * fit(sweep(0.3, 500, 900, 0.1), 0.5)
    s["cuffs_sling_charge1"] = 0.6 * fit(sweep(0.4, 140, 260, 0.4), 0.4) + 0.5 * crackle(0.4, 6, 64)
    s["cuffs_sling_launch1"] = 1.1 * fit(sweep(0.7, 260, 110, 0.25), 0.8) + 0.6 * fit(clang(0.8, [180, 410], 0.25), 0.8) + 0.9 * whoosh(0.8, False, 65)
    s["cuffs_zip1"] = 0.8 * fit(sweep(0.5, 300, 1300, 0.35), 0.5) + 0.5 * fit(noise_burst(0.5, 0.3, hp=1.5, seed=66), 0.5)
    s["cuffs_bind1"] = 0.8 * fit(noise_burst(0.12, 0.03, hp=2.5, seed=67), 0.5) + 0.7 * fit(noise_burst(0.45, 0.2, lp=6, seed=68), 0.5) + 0.3 * fit(clicks(0.5, 18, 69), 0.5)
    s["cuffs_yank1"] = 1.2 * fit(noise_burst(0.08, 0.015, hp=3, seed=70), 0.4) + 1.0 * fit(thump(0.4, 190, 70, 0.08), 0.4) + 0.5 * whoosh(0.4, False, 71)
    s["cuffs_finisher1"] = 2.0 * fit(thump(1.0, 120, 35, 0.3), 1.0) + 0.8 * fit(clang(1.0, [220, 530, 880], 0.35), 1.0) + 0.8 * fit(noise_burst(0.8, 0.2, lp=10, seed=72), 1.0)
    s["cuffs_combo1"] = 0.8 * whoosh(0.45, True, 73) + 0.35 * fit(clang(0.45, [1320, 1980], 0.15), 0.45)
    s["cuffs_miss1"] = 0.7 * fit(noise_burst(0.5, 0.18, hp=3, seed=74), 0.5) + 0.5 * fit(sweep(0.5, 900, 200, 0.2), 0.5)
    s["cuffs_mode_switch1"] = 0.9 * fit(clicks(0.25, 22, 76), 0.35) + 0.6 * fit(clang(0.35, [1800, 2600], 0.06), 0.35) + 0.4 * fit(sweep(0.2, 600, 900, 0.08), 0.35)
    s["cuffs_taser1"] = 0.9 * crackle(0.6, 40, 77) + 0.7 * fit(sweep(0.6, 120, 140, 0.4), 0.6) + 0.5 * fit(noise_burst(0.6, 0.15, hp=3, seed=78), 0.6)
    s["cuffs_grenade_burst1"] = 1.6 * fit(thump(0.9, 140, 40, 0.25), 0.9) + 1.0 * fit(noise_burst(0.8, 0.3, lp=7, seed=79), 0.9) + 0.5 * fit(clicks(0.9, 30, 80), 0.9)
    s["cuffs_kick1"] = 1.6 * fit(thump(0.4, 170, 55, 0.07), 0.4) + 0.5 * fit(noise_burst(0.1, 0.02, hp=2, seed=75), 0.4)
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


# 오른팔이 줄을 쏘는 기준 (_l 은 좌우 반전). 규칙: head 없음, 지속 자세에 다리 없음, 다리 ±0.12, 몸통 pitch ±0.14.
# 줄을 잡은 팔은 게임에서 TetherArmLayer 가 앵커 방향으로 덮어쓰므로, 지속 자세는 반대팔·몸통 위주로 잡는다.
ANIMS = {
    # 스윙: 반대팔을 옆으로 벌려 균형, 몸통이 진자처럼 살짝 흔들림
    "swing": (24, True, [
        (0, "EASEINOUTSINE", {"rightArm": A(-2.6, 0.0), "leftArm": A(-0.45, 0.2, -1.05), "torso": {"yaw": 0.12, "pitch": 0.04}}),
        (12, "EASEINOUTSINE", {"rightArm": A(-2.6, 0.0), "leftArm": A(-0.7, 0.3, -1.25), "torso": {"yaw": -0.06, "pitch": -0.05}}),
        (24, "EASEINOUTSINE", {"rightArm": A(-2.6, 0.0), "leftArm": A(-0.45, 0.2, -1.05), "torso": {"yaw": 0.12, "pitch": 0.04}}),
    ]),
    # 슬링샷 버팀: 몸을 뒤로 젖혀 두 팔로 줄을 당김 (부르르 떨림)
    "sling": (6, True, [
        (0, "LINEAR", {"rightArm": A(-1.0, 0.2), "leftArm": A(-1.0, -0.2), "torso": {"pitch": -0.12, "yaw": 0.0}}),
        (2, "LINEAR", {"rightArm": A(-1.03, 0.21), "leftArm": A(-0.98, -0.19), "torso": {"pitch": -0.13}}),
        (4, "LINEAR", {"rightArm": A(-0.98, 0.19), "leftArm": A(-1.03, -0.21), "torso": {"pitch": -0.11}}),
        (6, "LINEAR", {"rightArm": A(-1.0, 0.2), "leftArm": A(-1.0, -0.2), "torso": {"pitch": -0.12, "yaw": 0.0}}),
    ]),
    # 지퍼: 앞으로 숙여 끌려감
    "zip": (10, True, [
        (0, "LINEAR", {"rightArm": A(-1.6, 0.0), "leftArm": A(-0.3, 0.1, -0.5), "torso": {"pitch": 0.12, "yaw": -0.1}}),
        (5, "EASEINOUTSINE", {"rightArm": A(-1.6, 0.0), "leftArm": A(-0.4, 0.1, -0.6), "torso": {"pitch": 0.13, "yaw": -0.08}}),
        (10, "LINEAR", {"rightArm": A(-1.6, 0.0), "leftArm": A(-0.3, 0.1, -0.5), "torso": {"pitch": 0.12, "yaw": -0.1}}),
    ]),
    # 쏘기: 손목을 꺾어 노즐을 앞으로 (튕기듯)
    "fire": (9, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-1.1, 0.25, 0.2), "leftArm": A(-0.2, 0, -0.25), "torso": {"yaw": 0.12, "pitch": 0.0}}),
        (2, "EASEOUTEXPO", {"rightArm": A(-1.75, -0.05, -0.15), "torso": {"yaw": -0.22, "pitch": 0.04}, "rightLeg": {"pitch": -0.06}, "leftLeg": {"pitch": 0.06}}),
        (4, "EASEOUTQUAD", {"rightArm": A(-1.6, 0.0, 0.0), "torso": {"yaw": -0.14}}),
        (9, "EASEINOUTSINE", NL),
    ]),
    "strand": (9, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.9, 0.4, 0.3), "torso": {"yaw": 0.25, "pitch": 0.0}}),
        (2, "EASEOUTEXPO", {"rightArm": A(-1.7, -0.15, -0.2), "leftArm": A(-0.35, 0, -0.35), "torso": {"yaw": -0.28, "pitch": 0.06},
                            "rightLeg": {"pitch": -0.1}, "leftLeg": {"pitch": 0.1}}),
        (9, "EASEINOUTSINE", NL),
    ]),
    # 당기기: 앞으로 뻗은 팔을 확 잡아당김
    "yank": (12, False, [
        (0, "LINEAR", {"rightArm": A(-1.6, 0.0), "leftArm": A(-1.4, 0.3), "torso": {"yaw": -0.15, "pitch": 0.06}}),
        (3, "EASEOUTEXPO", {"rightArm": A(-0.25, 0.45, 0.35), "leftArm": A(-0.5, 0.2, -0.3), "torso": {"yaw": 0.38, "pitch": -0.1},
                            "rightLeg": {"pitch": 0.12}, "leftLeg": {"pitch": -0.12}}),
        (12, "EASEINOUTSINE", NL),
    ]),
    # 놓기: 두 팔을 활짝, 다리를 살짝 모음
    "release": (12, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-2.5, 0, 0.7), "leftArm": A(-2.5, 0, -0.7), "torso": {"pitch": -0.1, "yaw": 0.0},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": -0.1}}),
        (5, "EASEOUTQUAD", {"rightArm": A(-1.0, 0, 1.0), "leftArm": A(-1.0, 0, -1.0), "torso": {"pitch": 0.05},
                            "rightLeg": {"pitch": 0.06}, "leftLeg": {"pitch": 0.1}}),
        (12, "EASEINOUTSINE", NL),
    ]),
    # 슬링샷 발사: 팔을 뒤로 젖히고 앞으로 쏘아짐
    "sling_launch": (16, False, [
        (0, "EASEOUTEXPO", {"rightArm": A(0.55, 0, 0.3), "leftArm": A(0.55, 0, -0.3), "torso": {"pitch": 0.14, "yaw": 0.0},
                            "rightLeg": {"pitch": 0.12}, "leftLeg": {"pitch": 0.1}}),
        (8, "EASEINOUTSINE", {"rightArm": A(0.4, 0, 0.4), "leftArm": A(0.4, 0, -0.4), "torso": {"pitch": 0.12},
                              "rightLeg": {"pitch": 0.1}, "leftLeg": {"pitch": 0.12}}),
        (16, "EASEINOUTSINE", NL),
    ]),
    # 파쿠르 콤보: 달리듯 팔을 크게 엇갈림
    "combo": (10, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-1.0, 0.1), "leftArm": A(0.7, -0.1), "torso": {"yaw": 0.15, "pitch": 0.06},
                            "rightLeg": {"pitch": 0.12}, "leftLeg": {"pitch": -0.12}}),
        (10, "EASEINOUTSINE", NL),
    ]),
    "combo_perfect": (14, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.4, 0, 1.35), "leftArm": A(-0.4, 0, -1.35), "torso": {"pitch": -0.1, "yaw": 0.0},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": -0.12}}),
        (6, "EASEOUTQUAD", {"rightArm": A(-0.9, 0, 1.0), "leftArm": A(-0.9, 0, -1.0), "torso": {"pitch": 0.04}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    # 피니셔: 당겨 온 적에게 어퍼컷
    "finisher": (14, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(0.35, 0.3, 0.2), "leftArm": A(-0.6, -0.2, -0.3), "torso": {"yaw": 0.35, "pitch": 0.1},
                            "rightLeg": {"pitch": 0.1}, "leftLeg": {"pitch": -0.1}}),
        (3, "EASEOUTEXPO", {"rightArm": A(-2.5, -0.2, -0.1), "leftArm": A(-0.2, 0, -0.5), "torso": {"yaw": -0.35, "pitch": -0.12},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": 0.12}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    # 스윙 킥: 몸을 앞으로 접고 팔을 뒤로
    "kick": (10, False, [
        (0, "EASEOUTEXPO", {"rightArm": A(0.5, 0, 0.3), "leftArm": A(0.5, 0, -0.3), "torso": {"pitch": 0.13, "yaw": 0.0},
                            "rightLeg": {"pitch": -0.12}, "leftLeg": {"pitch": -0.12}}),
        (10, "EASEINOUTSINE", NL),
    ]),
    # 그레네이드: 아래에서 위로 던지듯 손목을 튕김
    "lob": (12, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(0.45, 0.1, 0.1), "leftArm": A(-0.4, 0, -0.3), "torso": {"yaw": 0.2, "pitch": 0.08},
                            "rightLeg": {"pitch": 0.1}, "leftLeg": {"pitch": -0.1}}),
        (4, "EASEOUTEXPO", {"rightArm": A(-2.2, -0.1, -0.1), "leftArm": A(-0.2, 0, -0.4), "torso": {"yaw": -0.2, "pitch": -0.08},
                            "rightLeg": {"pitch": -0.08}, "leftLeg": {"pitch": 0.08}}),
        (12, "EASEINOUTSINE", NL),
    ]),
    # 모드 전환: 손목을 들어 노즐 다이얼을 돌린다
    "mode": (14, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-1.3, 0.55, 0.0), "leftArm": A(-1.0, -0.6, 0.0), "torso": {"yaw": 0.0, "pitch": 0.05}}),
        (5, "EASEINOUTSINE", {"rightArm": A(-1.3, 0.55, 0.35), "leftArm": A(-1.05, -0.55, 0.0), "torso": {"pitch": 0.06}}),
        (9, "EASEINOUTSINE", {"rightArm": A(-1.3, 0.55, -0.1), "leftArm": A(-1.0, -0.6, 0.0), "torso": {"pitch": 0.05}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    "bound_hit": (8, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-0.6, 0.45), "torso": {"yaw": 0.3, "pitch": 0.0}}),
        (2, "EASEOUTEXPO", {"rightArm": A(-1.65, -0.15), "torso": {"yaw": -0.38, "pitch": 0.06}, "rightLeg": {"pitch": -0.08}, "leftLeg": {"pitch": 0.08}}),
        (8, "EASEINOUTSINE", NL),
    ]),
}


def make_animations():
    out = os.path.join(ASSETS, "player_animation")
    for f in os.listdir(out):
        if f.startswith("grapple_") and f.endswith(".json"):
            os.remove(os.path.join(out, f))
    for key, (end, loop, spec) in ANIMS.items():
        for suffix, sp in (("", spec), ("_l", mirror(spec))):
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
            name = "grapple_" + key + suffix
            data = {"name": name, "author": "grapple", "description": "Grapple Cuffs motion",
                    "emote": {"beginTick": 0, "endTick": end, "stopTick": end if loop else end + 3, "isLoop": loop, "returnTick": 0,
                              "nsfw": False, "degrees": False, "moves": moves}}
            with open(os.path.join(out, name + ".json"), "w") as f:
                json.dump(data, f, indent=2)
    return len(ANIMS) * 2


if __name__ == "__main__":
    if "--anims" in sys.argv:
        print(make_animations())
        raise SystemExit
    b, g, fi, sp = textures()
    Image.fromarray(b, "RGBA").save(os.path.join(ASSETS, "textures/entity/grapple_cuffs_base.png"))
    Image.fromarray(g, "RGBA").save(os.path.join(ASSETS, "textures/entity/grapple_cuffs_glow.png"))
    Image.fromarray(fi, "RGBA").save(os.path.join(ASSETS, "textures/item/nano_fiber.png"))
    Image.fromarray(sp, "RGBA").save(os.path.join(ASSETS, "textures/item/tension_spool.png"))
    os.makedirs(os.path.join(ASSETS, "textures/mob_effect"), exist_ok=True)
    for name, rgb in (("webbed", (236, 240, 248)), ("shocked", (80, 168, 255))):
        ic = np.zeros((18, 18, 4), np.uint8)
        for k in range(8):
            ang = np.pi * 2 * k / 8
            for t in np.linspace(0, 8, 24):
                x, y = int(round(9 + np.cos(ang) * t)), int(round(9 + np.sin(ang) * t))
                if 0 <= x < 18 and 0 <= y < 18:
                    ic[y, x] = (*rgb, 255)
        for r in (3, 6):
            for a in np.linspace(0, np.pi * 2, 60):
                x, y = int(round(9 + np.cos(a) * r)), int(round(9 + np.sin(a) * r))
                ic[y, x] = (*rgb, 255)
        Image.fromarray(ic, "RGBA").save(os.path.join(ASSETS, "textures/mob_effect/" + name + ".png"))
    print(make_sounds(), make_animations())
