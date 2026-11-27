"""스토어 크리에이티브 (2.10.0 재디자인 V1) — Play 피처 그래픽 · App Store 헤더(21:9) · 검색 결과(3:2), 한국어·영어·일본어.

사용: uv run --with pillow --with fonttools python3 creative.py [ko|en|ja ...]
규격:
  Play 피처 그래픽 1024x500 — PNG/JPEG, 알파 금지. 작은 글씨·가장자리 핵심 요소 피하기(기기마다 잘림).
  App Store 헤더 21:9 3840x1646, 검색 결과 3:2 3840x2560 — 알파 금지. 실제 UI, 초점은 가운데, 짧은 문구, 가격·URL·수상 표기 금지.
화면은 screenshots-2.10.0/raw/ios-<언어>(iPhone 17 Pro Max 실캡처), 배경·기기 틀·글꼴은 screenshots-2.10.0/compose.py 를 그대로 쓴다.
"""
import os
import sys

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
SHOTS = os.path.join(HERE, "..", "screenshots-2.10.0")
sys.path.insert(0, SHOTS)
import compose as c  # noqa: E402

LANGS = sys.argv[1:] or ["ko", "en", "ja"]
COPY = {   # (제목, 부제) — 스크린샷 1장과 같은 약속. 과장 표현 금지
    "ko": ("매일 1분, 구구와 모험", "모험 지도 · 구구 계단 · 구구 몬스터"),
    "en": ("A daily adventure with Gugu", "Adventure Map · Gugu Stairs · Gugu Monsters"),
    "ja": ("毎日1分、九九のぼうけん", "ぼうけんの ちず・九九かいだん・九九モンスター"),
}
FEATURE_TITLE = {"ko": "매일 1분,\n구구와 모험", "en": "A daily\nadventure\nwith Gugu", "ja": "毎日1分、\n九九のぼうけん"}


def phone(lang, scene, screen_w, u):
    shot = Image.open(os.path.join(SHOTS, "raw", f"ios-{lang}", scene + ".png"))
    return c.device(shot, screen_w, "phone", u)


def place(img, dev, cx, top, u, angle=0):
    """기기 + 흐린 그림자 + 앱 카드처럼 아래로 깔리는 남색 그림자"""
    jelly = Image.new("RGBA", dev.size, (0, 0, 0, 0))
    jelly.paste(c.hex_rgb(c.LINE) + (255,), (0, 0), dev.split()[3])
    if angle:
        dev = dev.rotate(angle, resample=Image.BICUBIC, expand=True)
        jelly = jelly.rotate(angle, resample=Image.BICUBIC, expand=True)
    blur = round(34 * u)
    x = round(cx - dev.width / 2)
    img.alpha_composite(c.soft_shadow(dev, blur, 70), (x - 2 * blur, top - 2 * blur + round(26 * u)))
    img.alpha_composite(jelly, (x, top + round(14 * u)))
    img.alpha_composite(dev, (x, top))


def clouds(img, u, spots):
    cloud = c.asset("Games/sky_cloud_puff")
    W, H = img.size
    for fx, fy, h in spots:
        cl = c.fit(cloud, h * u)
        img.alpha_composite(cl, (round(fx * W - cl.width / 2), round(fy * H)))


def logo_row(img, lang, cx, y, u, anchor_left=False):
    icon = c.rounded(Image.open(c.ICON).convert("RGBA").resize((round(96 * u),) * 2, Image.LANCZOS), round(22 * u))
    name_f = c.font("ExtraBold", round(50 * u))
    c.check_glyphs(name_f, c.APP_NAME[lang])
    total = icon.width + round(20 * u) + name_f.getlength(c.APP_NAME[lang])
    x0 = round(cx if anchor_left else cx - total / 2)
    img.alpha_composite(icon, (x0, y))
    ImageDraw.Draw(img).text((x0 + icon.width + round(20 * u), y + icon.height / 2), c.APP_NAME[lang],
                             font=name_f, fill=c.hex_rgb(c.LINE), anchor="lm")
    return y + icon.height


def headline(img, lang, y, u, title_size, sub_size):
    W = img.width
    title, sub = COPY[lang]
    y = logo_row(img, lang, W / 2, y, u) + round(30 * u)
    d = ImageDraw.Draw(img)
    y = c.text_block(d, W / 2, y, title, c.font("Heavy", round(title_size * u)), c.hex_rgb(c.LINE), W * 0.8, 1.2)
    y = c.text_block(d, W / 2, y + round(4 * u), sub, c.font("Bold", round(sub_size * u)), c.hex_rgb(c.TEXT2), W * 0.8, 1.3)
    return y + round(40 * u)


def ground(img, u):
    H = img.height
    c.hill(img, H * 0.74, "#93DE72", c.LINE, u, 0.18)
    c.hill(img, H * 0.80, "#62C760", c.LINE, u, 0.85)


def header(lang):
    """21:9 — 기기마다 좌우가 잘리므로 문구와 홈 화면을 가운데에, 게임·지도는 양옆에"""
    W, H = 3840, 1646
    u = 1.0
    img = c.gradient(W, H, c.THEMES["sky"]["bg"])
    clouds(img, u, [(0.05, 0.06, 170), (0.95, 0.04, 150), (0.22, 0.30, 120), (0.80, 0.26, 130)])
    ground(img, u)
    y = headline(img, lang, round(60 * u), u, 108, 46)
    for scene, dx, dy, ang, w in (("map", -1300, 170, 6, 440), ("monster", 1300, 170, -6, 440),
                                  ("stairs", -680, 70, 3, 480), ("table", 680, 70, -3, 480),
                                  ("home", 0, -10, 0, 540)):
        place(img, phone(lang, scene, w, u), W / 2 + dx, y + dy, u, ang)
    gugu = c.fit(c.asset("Games/gugu_jump"), 300 * u)
    img.alpha_composite(gugu, (round(W / 2 - 1720 * u), round(H - gugu.height - 40 * u)))
    mon = c.fit(c.asset("Games/monster_green"), 280 * u)
    img.alpha_composite(mon, (round(W / 2 + 1720 * u - mon.width), round(H - mon.height - 40 * u)))
    return img.convert("RGB")


def search(lang):
    """3:2 — 검색 결과 카드: 문구 + 기기 3대(구구 계단 · 홈 · 구구 몬스터)"""
    W, H = 3840, 2560
    u = 1.3
    img = c.gradient(W, H, c.THEMES["sky"]["bg"])
    clouds(img, u, [(0.06, 0.05, 160), (0.94, 0.04, 140), (0.10, 0.45, 130), (0.90, 0.42, 120)])
    ground(img, u)
    y = headline(img, lang, round(100 * u), u, 118, 50)
    for scene, dx, dy, ang, w in (("stairs", -1000, 130, 4, 760), ("monster", 1000, 130, -4, 760),
                                  ("home", 0, 0, 0, 860)):
        place(img, phone(lang, scene, w, u), W / 2 + dx, y + dy, u, ang)
    return img.convert("RGB")


def feature(lang):
    """Play 피처 그래픽 1024x500 — 왼쪽 문구, 오른쪽 홈 화면 + 구구"""
    W, H = 1024, 500
    u = 0.42
    img = c.gradient(W, H, c.THEMES["sky"]["bg"])
    clouds(img, u, [(0.05, 0.04, 150), (0.50, 0.02, 120), (0.96, 0.10, 130)])
    c.hill(img, H * 0.70, "#93DE72", c.LINE, u, 0.25)
    c.hill(img, H * 0.80, "#62C760", c.LINE, u, 0.90)
    x0 = 56
    y = logo_row(img, lang, x0, 56, u, anchor_left=True) + 22
    d = ImageDraw.Draw(img)
    tf = c.font("Heavy", 60 if lang != "en" else 54)
    for line in FEATURE_TITLE[lang].split("\n"):
        c.check_glyphs(tf, line)
        if tf.getlength(line) > W * 0.56:
            raise SystemExit(f"[{lang}] 피처 그래픽 제목 폭 넘침: {line!r}")
        d.text((x0, y), line, font=tf, fill=c.hex_rgb(c.LINE))
        y += round(tf.size * 1.18)
    # 오른쪽 — 홈 화면 폰(아래로 잘림)과 그 앞의 구구
    place(img, phone(lang, "home", 300, u), 790, 70, u, -4)
    gugu = c.fit(c.asset("Games/gugu_jump"), 170)   # 문구와 폰 사이 언덕 위 — 화면 내용을 가리지 않게
    img.alpha_composite(gugu, (420, H - gugu.height - 24))
    return img.convert("RGB")


if __name__ == "__main__":
    for lang in LANGS:
        c.LANG = lang
        for name, im in ((f"feature-graphic-1024x500-{lang}.png", feature(lang)),
                         (f"header-21x9-3840x1646-{lang}.png", header(lang)),
                         (f"search-3x2-3840x2560-{lang}.png", search(lang))):
            path = os.path.join(HERE, name)
            im.save(path, optimize=True)
            print(name, im.size, im.mode, os.path.getsize(path) // 1024, "KB")
