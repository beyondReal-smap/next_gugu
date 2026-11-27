"""스토어 소개 이미지 합성 (2.10.0 재디자인 V1「구구의 모험 지도」) — 월드 스타일 배경 + 기능 칩 + 헤드라인 + 기기 목업.

사용: uv run --with pillow --with fonttools python3 compose.py [ko|en|ja ...] [--sets 세트,세트]   (기본: 세 언어 · 모든 세트)
원본: raw/<기기>-<언어>/<장면>.png (capture-ios.sh·capture-android.sh 실캡처)  →  <언어>/<세트>/NN-장면.png

스타일은 앱 V1 토큰(.claude/scratch/redesign/proto/v1/DESIGN.md)을 그대로 쓴다 — 남색 외곽선(line #2B2D5E)·아래 그림자,
하늘 그라데이션(sky1→sky3), 풀밭 언덕, 누르는 것만 sun 노랑. 그림은 앱 자산(Assets.xcassets) 그대로.
글꼴: 한국어·영어 SUITE, 일본어 M PLUS Rounded 1c(SUITE 에 일본어 글리프가 없다 — 앱 일본어 UI 와 같은 글꼴).
SUITE 에는 "—"(em dash) 글리프가 없고 PIL 은 대체 글꼴을 쓰지 않으므로 문구에 쓰지 않는다.
문구는 줄이지 않는다 — 폭을 넘으면 글자를 줄이지 않고 실패한다(문구를 고치거나 줄을 나눈다).
"""
import os
import random
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
RAW = os.path.join(HERE, "raw")
FONTS = os.path.join(ROOT, "native-ios/Gugu/Resources/Fonts")
JA_FONTS = os.path.join(ROOT, "store-assets/fonts/MPLUSRounded1c")
ASSETS = os.path.join(ROOT, "native-ios/Gugu/Resources/Assets.xcassets")
ICON = os.path.join(ROOT, "store-assets/icons/icon-1024.png")

LINE = "#2B2D5E"      # 앱 외곽선·본문
TEXT2 = "#5B6092"
SUN = "#FFD45C"
PAPER = "#FFFFFF"
APP_NAME = {"ko": "구구 어드벤처", "en": "Gugu Adventure", "ja": "九九アドベンチャー"}

# 배경 테마 — (위, 가운데, 아래) 그라데이션 + 언덕 두 색 + 하늘 장식
THEMES = {
    "sky":    dict(bg=("#79CBFF", "#BDE7FF", "#EDF9FF"), hill=("#93DE72", "#62C760"), deco="clouds"),
    "forest": dict(bg=("#7FD9A4", "#BFF0D2", "#E9FBF0"), hill=("#62C760", "#3E9A6C"), deco="clouds"),
    "cream":  dict(bg=("#FFE7A6", "#FFF1C9", "#FFF8E6"), hill=("#93DE72", "#62C760"), deco="stars"),
    "lav":    dict(bg=("#B3B1F7", "#D9D8FF", "#F3F2FF"), hill=("#93DE72", "#62C760"), deco="stars"),
}

# 장면 — 칩 그림(앱 자산 이름), 배경 테마. 문구는 COPY
SCENES = {
    "home":     dict(chip=None, theme="sky"),
    "map":      dict(chip="World/tab_map", theme="sky"),
    "stairs":   dict(chip="Games/icon_stairs", theme="sky"),
    "monster":  dict(chip="Games/monster_green", theme="forest"),
    "island":   dict(chip="Games/sky_island", theme="sky"),
    "table":    dict(chip="World/icon_book", theme="sky"),
    "wardrobe": dict(chip="Games/icon_hanger", theme="cream"),
    "treasure": dict(chip="World/tab_treasure", theme="cream"),
    "report":   dict(chip="World/icon_key", theme="lav"),
}

# 언어별 (칩, 제목, 부제) — 칩은 앱 화면의 이름 그대로(Localizable.xcstrings). 과장 표현 금지. 제목 줄바꿈은 \n
COPY = {
    "ko": {
        "home": ("", "매일 1분, 구구와 모험", "오늘의 섬과 미션 3개로 습관이 돼요"),
        "map": ("모험 지도", "섬을 건너며 2~19단까지", "단을 고르고 섬마다 별을 모아요"),
        "stairs": ("구구 계단", "정답 칸으로 폴짝!", "먹구름이 따라오기 전에 높이 올라가요"),
        "monster": ("구구 몬스터", "몬스터를 물리쳐요", "두 수를 골라 맞히고 도감을 채워요"),
        "island": ("배우기 · 풀기 · 놀기", "섬마다 골라서 해요", "표 보기 · 문제 4가지 · 게임 2가지"),
        "table": ("소리로 외우기", "선생님 목소리로 외워요", "한 줄씩 읽어 줘요 · 인터넷 없이도"),
        "wardrobe": ("구구 꾸미기", "모은 코인으로 꾸며요", "리본부터 왕관까지 골라 입혀요"),
        "treasure": ("보물", "모은 보물이 한눈에", "레벨 · 옷장 · 몬스터 도감 · 배지"),
        "report": ("보호자", "약한 단이 한눈에", "단별 실력과 자주 틀린 문제를 알려 줘요"),
    },
    "en": {
        "home": ("", "A daily adventure\nwith Gugu", "Today's island and 3 missions build the habit"),
        "map": ("Adventure Map", "Island hop, 2 to 19", "Pick a table and collect stars on each island"),
        "stairs": ("Gugu Stairs", "Jump to the answer!", "Climb high before the storm cloud catches up"),
        "monster": ("Gugu Monsters", "Beat the monsters", "Pick two numbers and fill your Monster Book"),
        "island": ("Learn · Solve · Play", "Choose how to play", "Look & learn · 4 quiz modes · 2 games"),
        "table": ("Listen & Learn", "Learn by ear", "Every line read aloud, even offline"),
        "wardrobe": ("Gugu Dress-up", "Dress up with coins", "From ribbons to crowns, pick a look"),
        "treasure": ("Treasures", "All your treasures", "Level · Closet · Monster Book · Badges"),
        "report": ("Grown-ups", "Spot the tricky tables", "Skill by table and the most-missed problems"),
    },
    "ja": {
        "home": ("", "毎日1分の ぼうけん", "きょうの しまと ミッション3つで 習慣に"),
        "map": ("ぼうけんの ちず", "2〜19の段を ぼうけん", "段を えらんで しまごとに 星を集めよう"),
        "stairs": ("九九かいだん", "正解に ジャンプ！", "くろくもに おいつかれる前に 上へ"),
        "monster": ("九九モンスター", "モンスターを たおそう", "2つの数を えらんで ずかんを うめよう"),
        "island": ("まなぶ・とく・あそぶ", "しまごとに えらべる", "表・クイズ4しゅるい・ゲーム2つ"),
        "table": ("声で おぼえる", "先生の声で おぼえる", "1行ずつ 読み上げ・オフラインでもOK"),
        "wardrobe": ("九九 きせかえ", "コインで きせかえ", "リボンから かんむりまで えらべる"),
        "treasure": ("おたから", "おたからが ひと目で", "レベル・クローゼット・ずかん・バッジ"),
        "report": ("おうちの人", "にがてな段が ひと目で", "段ごとの力と よく間違える問題が わかる"),
    },
}

NINE = ["home", "map", "stairs", "monster", "island", "table", "wardrobe", "treasure", "report"]
EIGHT = [s for s in NINE if s != "treasure"]          # Play 폰은 최대 8장 — 보물은 홈·꾸미기와 겹쳐 뺀다
SETS_ALL = {   # 세트: (캔버스, 원본 기기, 장면, 기기 종류)
    "ios-phone": ((1320, 2868), "ios", NINE, "phone"),
    # iPad 13형은 몬스터(답 타일이 몬스터를 덮음)·꾸미기(구구 그림이 제목을 덮음) 화면 배치 결함이 있어 앱을 고칠 때까지 뺀다
    "ios-ipad": ((2064, 2752), "ipad", [s for s in NINE if s not in ("monster", "wardrobe")], "tablet"),
    "play-phone": ((1080, 2400), "android", EIGHT, "android"),
    "play-tablet-7": ((1600, 2560), "android-tablet", EIGHT, "tablet"),
    "play-tablet-10": ((1600, 2560), "android-tablet", EIGHT, "tablet"),
}

LANG = "ko"


def font(weight, size):
    if LANG == "ja":
        # 앱에 든 M PLUS 는 앱 문구 글자만 남긴 서브셋이라(星·集 등 없음) 전체 글꼴(store-assets/fonts)을 쓴다 — Black 이 없어 제목도 ExtraBold
        ja = {"Heavy": "ExtraBold", "ExtraBold": "ExtraBold", "Bold": "Bold"}.get(weight, "Medium")
        return ImageFont.truetype(os.path.join(JA_FONTS, f"MPLUSRounded1c-{ja}.ttf"), size)
    return ImageFont.truetype(os.path.join(FONTS, f"SUITE-{weight}.ttf"), size)


_CMAPS = {}


def check_glyphs(f, text):
    """글꼴에 없는 글자가 있으면 실패한다 — PIL 은 대체 글꼴 없이 빈칸(두부)이나 아무것도 안 그린다"""
    from fontTools.ttLib import TTFont
    path = f.path
    if path not in _CMAPS:
        _CMAPS[path] = set(TTFont(path)["cmap"].getBestCmap())
    missing = sorted({ch for ch in text if not ch.isspace() and ord(ch) not in _CMAPS[path]})
    if missing:
        raise SystemExit(f"[{LANG}] {os.path.basename(path)} 에 없는 글자 {missing}: {text!r}")


def asset(name):
    folder = os.path.join(ASSETS, os.path.dirname(name), os.path.basename(name) + ".imageset")
    png = sorted(f for f in os.listdir(folder) if f.endswith(".png"))[-1]
    return Image.open(os.path.join(folder, png)).convert("RGBA")


def fit(im, h):
    return im.resize((max(1, round(im.width * h / im.height)), round(h)), Image.LANCZOS)


def hex_rgb(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def gradient(w, h, stops):
    cols = [hex_rgb(c) for c in stops]
    col = Image.new("RGB", (1, h))
    for y in range(h):
        t = y / (h - 1) * (len(cols) - 1)
        i = min(int(t), len(cols) - 2)
        f = t - i
        col.putpixel((0, y), tuple(round(cols[i][k] + (cols[i + 1][k] - cols[i][k]) * f) for k in range(3)))
    return col.resize((w, h)).convert("RGBA")


def rounded(im, radius):
    mask = Image.new("L", im.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, im.width - 1, im.height - 1), radius=radius, fill=255)
    out = Image.new("RGBA", im.size, (0, 0, 0, 0))
    out.paste(im, (0, 0), mask)
    return out


def soft_shadow(im, blur, alpha):
    sh = Image.new("RGBA", (im.width + 4 * blur, im.height + 4 * blur), (0, 0, 0, 0))
    a = im.split()[3].point(lambda v: v * alpha // 255)
    sh.paste(hex_rgb(LINE) + (255,), (2 * blur, 2 * blur), a)
    return sh.filter(ImageFilter.GaussianBlur(blur))


def device(shot, screen_w, kind, u):
    """스크린샷을 비율 그대로 남색 기기 틀에 넣는다(앱 카드처럼 외곽선 색 = line). 왜곡 없음"""
    shot = shot.convert("RGB")
    screen_h = round(screen_w * shot.height / shot.width)
    screen = shot.resize((screen_w, screen_h), Image.LANCZOS)
    bezel = round(screen_w * (0.032 if kind != "tablet" else 0.024))
    r_screen = round(screen_w * (0.12 if kind == "phone" else 0.09 if kind == "android" else 0.035))
    body = Image.new("RGBA", (screen_w + 2 * bezel, screen_h + 2 * bezel), (0, 0, 0, 0))
    ImageDraw.Draw(body).rounded_rectangle((0, 0, body.width - 1, body.height - 1),
                                           radius=r_screen + bezel, fill=hex_rgb(LINE) + (255,))
    body.alpha_composite(rounded(screen.convert("RGBA"), r_screen), (bezel, bezel))
    return body


def hill(img, top, color, outline, u, phase):
    """풀밭 언덕 — 위가 둥근 땅 띠(앱 홈 언덕처럼 남색 외곽선)"""
    W, H = img.size
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    rx, ry = W * 0.75, W * 0.28
    cx = W * phase
    d.ellipse((cx - rx, top, cx + rx, top + 2 * ry), fill=hex_rgb(color) + (255,),
              outline=hex_rgb(LINE) + (255,), width=max(3, round(6 * u)))
    if top + ry < H:   # 타원 아래 절반은 땅으로 채운다(캔버스 바닥까지)
        d.rectangle((0, top + ry, W, H), fill=hex_rgb(color) + (255,))
    img.alpha_composite(layer)


def decorate(img, theme, u, seed, header_bottom):
    """하늘 장식 — 구름(앱 sky_cloud_puff) 또는 별·반짝이. 헤드라인 글자 위는 피해서 가장자리에만"""
    W, H = img.size
    rnd = random.Random(seed)
    if theme["deco"] == "clouds":
        cloud = asset("Games/sky_cloud_puff")
        spots = [(-0.06, 0.035, 150), (0.84, 0.004, 110), (-0.08, 0.45, 170), (0.88, 0.58, 140)]
        for fx, fy, h in spots:
            c = fit(cloud, h * u * rnd.uniform(0.9, 1.15))
            img.alpha_composite(c, (round(fx * W), round(fy * H)))
    else:
        star, sparkle = asset("Games/star"), asset("Games/sparkle")
        spots = [(0.06, 0.06, 70, star), (0.88, 0.10, 56, sparkle), (0.04, 0.36, 60, sparkle),
                 (0.90, 0.40, 72, star), (0.10, 0.62, 48, star), (0.88, 0.70, 54, sparkle)]
        for fx, fy, h, im in spots:
            s = fit(im, h * u * rnd.uniform(0.85, 1.15)).rotate(rnd.uniform(-15, 15), expand=True, resample=Image.BICUBIC)
            img.alpha_composite(s, (round(fx * W - s.width / 2), round(fy * H)))


def chip(text, icon_name, u):
    """앱 알약 단추 모양 — sun 바탕, 남색 외곽선, 아래 그림자, 왼쪽에 앱 그림"""
    f = font("ExtraBold", round(46 * u))
    icon = fit(asset(icon_name), round(70 * u)) if icon_name else None
    pad_x, gap, h = round(34 * u), round(14 * u), round(92 * u)
    check_glyphs(f, text)
    w = round(pad_x * 2 + f.getlength(text) + (icon.width + gap if icon else 0))
    drop = round(7 * u)
    out = Image.new("RGBA", (w + 2, h + drop + 2), (0, 0, 0, 0))
    d = ImageDraw.Draw(out)
    lw = max(3, round(5 * u))
    d.rounded_rectangle((0, drop, w, h + drop), radius=h // 2, fill=hex_rgb(LINE) + (255,))
    d.rounded_rectangle((0, 0, w, h), radius=h // 2, fill=hex_rgb(SUN) + (255,), outline=hex_rgb(LINE) + (255,), width=lw)
    x = pad_x
    if icon:
        out.alpha_composite(icon, (x, (h - icon.height) // 2))
        x += icon.width + gap
    d.text((x, h / 2 + round(2 * u)), text, font=f, fill=hex_rgb(LINE), anchor="lm")
    return out


def text_block(d, x_mid, y, text, f, fill, max_w, spacing):
    """여러 줄 가운데 맞춤. 폭을 넘으면 글자를 줄이지 않고 실패한다"""
    for line in text.split("\n"):
        check_glyphs(f, line)
        width = f.getlength(line)
        if width > max_w:
            raise SystemExit(f"[{LANG}] 폭 넘침 {width:.0f}>{max_w:.0f}: {line!r} — 문구를 고치거나 줄을 나눈다")
        d.text((x_mid, y), line, font=f, fill=fill, anchor="ma")
        y += round(f.size * spacing)
    return y


def headline(img, scene, u, y, kind):
    """칩(또는 홈 로고) + 제목 + 부제를 그리고 다음 y 를 돌려준다"""
    W = img.width
    chip_text, title, sub = COPY[LANG][scene]
    if scene == "home":
        icon = rounded(Image.open(ICON).convert("RGBA").resize((round(100 * u),) * 2, Image.LANCZOS), round(24 * u))
        name_f = font("ExtraBold", round(52 * u))
        check_glyphs(name_f, APP_NAME[LANG])
        total = icon.width + round(22 * u) + name_f.getlength(APP_NAME[LANG])
        x0 = round((W - total) / 2)
        img.alpha_composite(icon, (x0, y))
        ImageDraw.Draw(img).text((x0 + icon.width + round(22 * u), y + icon.height / 2), APP_NAME[LANG],
                                 font=name_f, fill=hex_rgb(LINE), anchor="lm")
        y += icon.height + round(40 * u)
    else:
        c = chip(chip_text, SCENES[scene]["chip"], u)
        img.alpha_composite(c, (round((W - c.width) / 2), y))
        y += c.height + round(34 * u)
    d = ImageDraw.Draw(img)
    margin = round(70 * u)
    y = text_block(d, W / 2, y, title, font("Heavy", round(112 * u)), hex_rgb(LINE), W - 2 * margin, 1.22)
    y += round(6 * u)
    y = text_block(d, W / 2, y, sub, font("Bold", round(50 * u)), hex_rgb(TEXT2), W - 2 * margin, 1.3)
    return y + round(54 * u)


def compose(canvas, shot_path, scene, kind, seed=0):
    W, H = canvas
    theme = THEMES[SCENES[scene]["theme"]]
    u = W / 1320 if kind != "tablet" else W / 2064 * 1.25
    img = gradient(W, H, theme["bg"])
    decorate(img, theme, u, seed, 0)
    y = round(140 * u) if kind != "tablet" else round(110 * u)
    y = headline(img, scene, u, y, kind)

    # 언덕 두 겹 — 기기 뒤, 아래쪽 양옆으로 보인다
    hill(img, H * 0.80, theme["hill"][0], LINE, u, 0.20 + 0.6 * (seed % 2))
    hill(img, H * 0.86, theme["hill"][1], LINE, u, 0.80 - 0.6 * (seed % 2))

    # 기기 — 아래로 조금 흘러내리게
    shot = Image.open(shot_path)
    over = round(0.09 * H) if kind != "tablet" else round(0.05 * H)
    avail_h = H - y + over
    screen_w = round(min(W * (0.80 if kind != "tablet" else 0.82), avail_h / (shot.height / shot.width) / 1.065))
    dev = device(shot, screen_w, kind, u)
    dx = round((W - dev.width) / 2)
    blur = round(36 * u)
    img.alpha_composite(soft_shadow(dev, blur, 70), (dx - 2 * blur, y - 2 * blur + round(26 * u)))
    jelly = Image.new("RGBA", dev.size, (0, 0, 0, 0))   # 앱 카드처럼 아래로 깔리는 남색 그림자
    jelly.paste(hex_rgb(LINE) + (255,), (0, 0), dev.split()[3])
    img.alpha_composite(jelly, (dx, y + round(14 * u)))
    img.alpha_composite(dev, (dx, y))
    return img.convert("RGB")


if __name__ == "__main__":
    args = sys.argv[1:]
    sets = list(SETS_ALL)
    if "--sets" in args:
        i = args.index("--sets")
        sets = args[i + 1].split(",")
        args = args[:i] + args[i + 2:]
    out_root = HERE
    for LANG in args or ["ko", "en", "ja"]:
        for set_name in sets:
            canvas, src, scenes, kind = SETS_ALL[set_name]
            out_dir = os.path.join(out_root, LANG, set_name)
            os.makedirs(out_dir, exist_ok=True)
            for n, scene in enumerate(scenes, 1):
                im = compose(canvas, os.path.join(RAW, f"{src}-{LANG}", scene + ".png"), scene, kind, seed=n)
                path = os.path.join(out_dir, f"{n:02d}-{scene}.png")
                im.save(path, optimize=True)
                print(LANG, set_name, f"{n:02d}-{scene}", im.size)
