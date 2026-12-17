#!/usr/bin/env python3
"""스피드스터 리소스: 고글 텍스처, 혈청·안정제 아이콘, 효과음, 3인칭 모션.
실행 (프로젝트 루트): python3 tools/gen_speedster_assets.py   /  모션만: --anims"""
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


def goggles_texture():
    W, H = 64, 32
    img = np.zeros((H, W, 4))
    yy, xx = np.mgrid[0:H, 0:W]
    n = noise(H, W, 3)
    # 프레임 [0,16): 무광 검정~짙은 회색 (위 모서리에 옅은 반사)
    t = yy / (H - 1)
    fr = 30 + 26 * (1 - t) + 10 * n
    img[:, 0:16, 0] = fr[:, 0:16]
    img[:, 0:16, 1] = fr[:, 0:16] * 1.02
    img[:, 0:16, 2] = fr[:, 0:16] * 1.08
    img[(yy <= 2) & (xx < 16), 0:3] = 92
    img[:, 0:16, 3] = 255
    # 렌즈 [16,32): 연한 스모크(반투명) + 사선 하이라이트 + 위쪽 따뜻한 반사
    for y in range(H):
        for x in range(16, 32):
            lx = x - 24
            d = abs(lx + (y - 16) * 0.55)
            col = np.array([70.0, 66.0, 62.0])
            a = 120
            if y < 10:
                col = col + np.array([40, 22, 0]) * (1 - y / 10)
            if d < 1.0:
                col = col + 150; a = 190
            elif d < 2.2:
                col = col + 55; a = 150
            img[y, x, 0:3] = np.minimum(255, col)
            img[y, x, 3] = a
    # 끈 [32,48): 검은 고무 끈 + 가로 결
    img[:, 32:48, 0:3] = (18 + 10 * n[:, 32:48])[..., None]
    img[(yy % 4 == 0) & (xx >= 32) & (xx < 48), 0:3] = 34
    img[:, 32:48, 3] = 255
    # 프레임 옆면 [48,64): 약간 밝은 회색 테 (윤곽이 보이게)
    img[:, 48:64, 0:3] = (58 + 14 * n[:, 48:64])[..., None]
    img[:, 48:64, 3] = 255
    return np.clip(img, 0, 255).astype(np.uint8)


def icons():
    yy, xx = np.mgrid[0:16, 0:16]
    serum = np.zeros((16, 16, 4), np.uint8)
    # 대각선 주사기: 몸통(유리+은빛 액체), 플런저, 바늘
    for k in range(16):
        x, y = 2 + k * 0.75, 13 - k * 0.75
        for dx in range(-2, 3):
            for dy in range(-2, 3):
                xi, yi = int(round(x + dx * 0.7)), int(round(y + dy * 0.7))
                if not (0 <= xi < 16 and 0 <= yi < 16):
                    continue
                if 3 <= k <= 10 and abs(dx) + abs(dy) <= 2:
                    edge = abs(dx) + abs(dy) == 2
                    serum[yi, xi] = [210, 220, 235, 255] if edge else ([150, 205, 255, 255] if k > 5 else [225, 235, 255, 255])
                elif k < 3 and abs(dx) + abs(dy) <= 1:
                    serum[yi, xi] = [120, 124, 132, 255]
    for k in range(4):
        serum[int(13 - (11 + k) * 0.75 + 0.5) if 13 - (11 + k) * 0.75 >= 0 else 0, min(15, int(2 + (11 + k) * 0.75 + 0.5))] = [200, 200, 210, 255]
    serum[1, 14] = [255, 255, 255, 255]
    vial = np.zeros((16, 16, 4), np.uint8)
    m = (np.abs(xx - 7.5) < 3.2) & (yy >= 4) & (yy <= 14)
    vial[m] = [200, 215, 235, 255]
    vial[m & (yy >= 8)] = [120, 190, 255, 255]
    vial[(np.abs(xx - 7.5) < 1.8) & (yy >= 1) & (yy <= 3)] = [160, 110, 70, 255]
    vial[m & (np.abs(xx - 7.5) > 2.4)] = [235, 240, 250, 255]
    return serum, vial


def make_sounds():
    s = {}
    s["speedster_inject1"] = 0.7 * fit(noise_burst(0.15, 0.03, hp=3, seed=120), 0.5) + 0.5 * fit(sweep(0.4, 900, 600, 0.3), 0.5)
    s["speedster_heartbeat1"] = 1.3 * fit(thump(0.12, 70, 45, 0.04), 0.45) + 1.0 * np.concatenate([np.zeros(int(SR * 0.16)), fit(thump(0.12, 62, 40, 0.04), 0.29)])
    s["speedster_awaken1"] = 1.0 * fit(sweep(1.6, 60, 1400, 1.4), 1.6) + 0.8 * crackle(1.6, 50, 121) + 0.9 * fit(noise_burst(1.0, 0.5, hp=1.5, seed=122), 1.6)
    s["speedster_blitz_on1"] = 1.2 * fit(sweep(1.2, 900, 45, 0.9), 1.2) + 0.7 * whoosh(1.2, False, 123) + 0.4 * crackle(1.2, 12, 124)
    s["speedster_blitz_off1"] = 1.0 * fit(sweep(0.9, 50, 700, 0.6), 0.9) + 1.2 * fit(thump(0.6, 140, 40, 0.15), 0.9) + 0.6 * whoosh(0.9, True, 125)
    s["speedster_wind1"] = 1.0 * fit(noise_burst(0.8, 0.5, lp=3, seed=126), 0.8) + 0.4 * whoosh(0.8, False, 127)
    s["speedster_hit_mark1"] = 0.8 * fit(clang(0.25, [1800, 2600], 0.05), 0.25) + 0.5 * fit(noise_burst(0.05, 0.01, hp=3, seed=128), 0.25)
    s["speedster_impact_burst1"] = 1.8 * fit(thump(0.7, 150, 40, 0.12), 0.7) + 1.0 * fit(noise_burst(0.5, 0.1, lp=8, seed=129), 0.7) + 0.5 * whoosh(0.7, False, 130)
    s["speedster_deflect1"] = 0.9 * fit(clang(0.4, [1200, 2400], 0.08), 0.4) + 0.6 * whoosh(0.4, True, 131)
    s["speedster_catch1"] = 0.8 * fit(noise_burst(0.1, 0.02, lp=4, seed=132), 0.3) + 0.5 * fit(sweep(0.3, 300, 700, 0.1), 0.3)
    s["speedster_whoosh1"] = 1.0 * whoosh(0.35, False, 133)
    s["speedster_goggles1"] = 0.8 * fit(clang(0.3, [900, 2100], 0.05), 0.3) + 0.4 * fit(noise_burst(0.12, 0.03, lp=5, seed=134), 0.3)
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
    # 주사: 오른손으로 왼팔뚝에 주사기를 꽂음 (지속)
    "inject": (20, True, [
        (0, "EASEINOUTSINE", {"leftArm": A(-1.2, 0.55, 0.0), "rightArm": A(-1.1, -0.65, 0.0), "torso": {"pitch": 0.08, "yaw": 0.0}}),
        (10, "EASEINOUTSINE", {"leftArm": A(-1.22, 0.55, 0.0), "rightArm": A(-1.05, -0.62, 0.0), "torso": {"pitch": 0.1}}),
        (20, "EASEINOUTSINE", {"leftArm": A(-1.2, 0.55, 0.0), "rightArm": A(-1.1, -0.65, 0.0), "torso": {"pitch": 0.08, "yaw": 0.0}}),
    ]),
    # 고글 쓰기: 오른손을 얼굴로 올려 고글을 누름
    "goggles": (14, False, [
        (0, "EASEOUTQUAD", {"rightArm": A(-2.4, -0.3, 0.0), "torso": {"pitch": -0.04, "yaw": 0.0}}),
        (5, "EASEINOUTSINE", {"rightArm": A(-2.55, -0.45, 0.0), "torso": {"pitch": -0.05}}),
        (14, "EASEINOUTSINE", NL),
    ]),
    # 투사체 튕기기: 손등으로 빠르게 쳐냄
    "deflect": (8, False, [
        (0, "EASEOUTEXPO", {"rightArm": A(-1.6, 0.6, 0.2), "torso": {"yaw": 0.2, "pitch": 0.0}}),
        (3, "EASEOUTQUAD", {"rightArm": A(-1.5, -0.5, -0.1), "torso": {"yaw": -0.25}}),
        (8, "EASEINOUTSINE", NL),
    ]),
    # 낚아채기: 손을 뻗어 움켜쥠
    "catch": (8, False, [
        (0, "EASEOUTEXPO", {"rightArm": A(-1.55, 0.05), "torso": {"pitch": 0.05, "yaw": 0.0}}),
        (8, "EASEINOUTSINE", NL),
    ]),
    # 안고 달리기: 두 팔로 앞에 안음 (지속)
    "carry": (20, True, [
        (0, "EASEINOUTSINE", {"rightArm": A(-1.25, -0.3, 0.0), "leftArm": A(-1.25, 0.3, 0.0), "torso": {"pitch": 0.06, "yaw": 0.0}}),
        (10, "EASEINOUTSINE", {"rightArm": A(-1.3, -0.3, 0.0), "leftArm": A(-1.2, 0.3, 0.0), "torso": {"pitch": 0.07}}),
        (20, "EASEINOUTSINE", {"rightArm": A(-1.25, -0.3, 0.0), "leftArm": A(-1.25, 0.3, 0.0), "torso": {"pitch": 0.06, "yaw": 0.0}}),
    ]),
    # 초고속 달리기: 몸을 앞으로 숙이고 팔을 뒤로 젖힘 (지속, 다리는 바닐라 걸음 그대로)
    "run": (8, True, [
        (0, "LINEAR", {"rightArm": A(0.55, 0, 0.12), "leftArm": A(-0.55, 0, -0.12), "torso": {"pitch": 0.13, "yaw": 0.0}}),
        (4, "LINEAR", {"rightArm": A(-0.55, 0, 0.12), "leftArm": A(0.55, 0, -0.12), "torso": {"pitch": 0.13}}),
        (8, "LINEAR", {"rightArm": A(0.55, 0, 0.12), "leftArm": A(-0.55, 0, -0.12), "torso": {"pitch": 0.13, "yaw": 0.0}}),
    ]),
}


def make_animations():
    out = os.path.join(ASSETS, "player_animation")
    for f in os.listdir(out):
        if f.startswith("speedster_") and f.endswith(".json"):
            os.remove(os.path.join(out, f))
    for key, (end, loop, spec) in ANIMS.items():
        moves = []
        for tick, ease, parts in spec:
            for part, axes in parts.items():
                assert part != "head"
                if loop:
                    assert "Leg" not in part
                if part == "torso":
                    assert abs(axes.get("pitch", 0)) <= 0.14
                moves.append({"tick": tick, "easing": ease, "turn": 0, part: axes})
        name = "speedster_" + key
        data = {"name": name, "author": "speedster", "description": "Speedster motion",
                "emote": {"beginTick": 0, "endTick": end, "stopTick": end if loop else end + 3, "isLoop": loop, "returnTick": 0,
                          "nsfw": False, "degrees": False, "moves": moves}}
        with open(os.path.join(out, name + ".json"), "w") as f:
            json.dump(data, f, indent=2)
    return len(ANIMS)


if __name__ == "__main__":
    if "--anims" in sys.argv:
        print(make_animations())
        raise SystemExit
    Image.fromarray(goggles_texture(), "RGBA").save(os.path.join(ASSETS, "textures/entity/speedster_goggles.png"))
    serum, vial = icons()
    Image.fromarray(serum, "RGBA").save(os.path.join(ASSETS, "textures/item/speedster_serum.png"))
    Image.fromarray(vial, "RGBA").save(os.path.join(ASSETS, "textures/item/serum_stabilizer.png"))
    print(make_sounds(), make_animations())
