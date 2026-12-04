"""黑金高级感 App 图标 + 通知栏小图标。

主推 A「细金线描」：近纯黑底、细金环、线描叠卡、克制留白。
候选 B「实心金徽章」：纯黑底、一枚实心金属金圆牌 + 深色线描。
另生成 ic_notif.png（通知栏 small icon，必须是纯白 alpha 单色）。
"""
from PIL import Image, ImageDraw, ImageFilter
import numpy as np
import os

A = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(A, 'res')
OUT = os.path.join(A, 'out')
DP = [('mdpi', 1), ('hdpi', 1.5), ('xhdpi', 2), ('xxhdpi', 3), ('xxxhdpi', 4)]
S = 1080

BLACK = (10, 10, 12, 255)          # #0A0A0C 近纯黑


def metal_gold(size=S):
    """斜向金属金渐变：暗金 -> 亮金 -> 暗金，带一条高光带。"""
    y, x = np.mgrid[0:size, 0:size].astype(np.float32)
    t = np.clip((x * 0.62 + y * 0.38) / (size - 1), 0, 1)
    stops = [(0.00, (104, 78, 34)), (0.24, (186, 146, 68)),
             (0.46, (248, 231, 178)), (0.56, (255, 244, 210)),
             (0.74, (196, 152, 66)), (1.00, (98, 72, 30))]
    ts = [s[0] for s in stops]
    ch = [np.interp(t, ts, [s[1][i] for s in stops]) for i in range(3)]
    arr = np.dstack([np.clip(c, 0, 255) for c in ch] +
                    [np.full((size, size), 255)]).astype(np.uint8)
    return Image.fromarray(arr, 'RGBA')


def rounded(w, h, r, fill):
    im = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    ImageDraw.Draw(im).rounded_rectangle((0, 0, w - 1, h - 1), radius=r, fill=fill)
    return im


def line_round_rect(w, h, r, lw, alpha=255):
    """白色描边圆角矩形（L 图，作为金色 mask）。"""
    m = Image.new('L', (w, h), 0)
    ImageDraw.Draw(m).rounded_rectangle((lw // 2, lw // 2, w - 1 - lw // 2, h - 1 - lw // 2),
                                        radius=r, outline=alpha, width=lw)
    return m


def compose_mark(kind, fg_only):
    """kind: 'A' 细金线描 / 'B' 实心金徽章；fg_only=True 时透明底且图形收进安全区。"""
    im = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    if not fg_only:
        im.alpha_composite(rounded(S, S, int(S * .22), BLACK), (0, 0))
        # 极淡的中心提亮，避免死黑
        glow = Image.new('RGBA', (S, S), (0, 0, 0, 0))
        m = int(S * .12)
        ImageDraw.Draw(glow).ellipse((m, m, S - m, S - m), fill=(70, 60, 42, 26))
        glow = glow.filter(ImageFilter.GaussianBlur(int(S * .10)))
        im = Image.alpha_composite(im, glow)

    k = .62 if fg_only else 1.0       # adaptive 前景收进安全区
    gold = metal_gold(S)

    def to_canvas(mask):
        """把任意尺寸的 mask 居中铺到 S×S 画布上，便于统一旋转/位移。"""
        if mask.size == (S, S):
            return mask
        c = Image.new('L', (S, S), 0)
        c.paste(mask, ((S - mask.width) // 2, (S - mask.height) // 2))
        return c

    def galpha(mask, extra=1.0):
        g = gold.copy()
        if extra != 1.0:
            mask = mask.point(lambda v: int(v * extra))
        g.putalpha(mask)
        return g

    def place(mask, angle, dx, dy, extra=1.0):
        layer = galpha(to_canvas(mask), extra)
        if angle:
            layer = layer.rotate(angle, Image.BICUBIC, expand=False)
        x = (S - layer.width) // 2 + int(S * dx * k)
        y = (S - layer.height) // 2 + int(S * dy * k)
        holder = Image.new('RGBA', (S, S), (0, 0, 0, 0))
        holder.alpha_composite(layer, (x, y))
        return holder

    # --- 外圈细金环 ---
    ring = Image.new('L', (S, S), 0)
    r = int(S * .335 * k)
    lw = max(5, int(S * .0135 * k))
    ImageDraw.Draw(ring).ellipse((S // 2 - r, S // 2 - r, S // 2 + r, S // 2 + r),
                                 outline=190, width=lw)
    halo = ring.filter(ImageFilter.GaussianBlur(int(S * .014))).point(lambda v: int(v * .55))
    im = Image.alpha_composite(im, place(halo, 0, 0, 0))
    im = Image.alpha_composite(im, place(ring, 0, 0, 0))

    cw, ch = int(S * .40 * k), int(S * .27 * k)
    rr = int(ch * .17)
    lw2 = max(5, int(S * .0125 * k))

    if kind == 'A':
        # 两张细金线描卡片，轻微错落，只描边不填充
        back = line_round_rect(cw, ch, rr, lw2, 255)
        front = line_round_rect(cw, ch, rr, lw2, 255)
        im = Image.alpha_composite(im, place(back, -11, -.045, .035, extra=.50))
        im = Image.alpha_composite(im, place(front, 7, .038, -.012))

        # 前卡内部：两条文字线 + 一个实心金点
        inner = Image.new('L', (cw, ch), 0)
        d = ImageDraw.Draw(inner)
        th = max(4, int(ch * .068))
        d.rounded_rectangle((int(cw * .16), int(ch * .34),
                             int(cw * .62), int(ch * .34) + th),
                            radius=th // 2, fill=215)
        d.rounded_rectangle((int(cw * .16), int(ch * .56),
                             int(cw * .46), int(ch * .56) + max(2, int(th * .8))),
                            radius=max(2, th // 3), fill=150)
        pr = int(ch * .075)
        d.ellipse((int(cw * .76) - pr, int(ch * .34) - pr,
                   int(cw * .76) + pr, int(ch * .34) + pr), fill=255)
        im = Image.alpha_composite(im, place(inner, 7, .038, -.012))
    else:
        # 实心金属金圆牌
        plate = rounded(int(S * .46 * k), int(S * .46 * k),
                        int(S * .105 * k), (255, 255, 255, 255))
        im = Image.alpha_composite(im, place(plate.getchannel('A'), 0, 0, 0))
        # 深色线描负形
        cut = Image.new('L', (cw, ch), 0)
        d = ImageDraw.Draw(cut)
        th = max(4, int(ch * .062))
        d.rounded_rectangle((int(cw * .16), int(ch * .32),
                             int(cw * .70), int(ch * .32) + th), radius=th // 2, fill=255)
        d.rounded_rectangle((int(cw * .16), int(ch * .55),
                             int(cw * .50), int(ch * .55) + th), radius=th // 2, fill=255)
        pr = int(ch * .085)
        d.ellipse((int(cw * .76) - pr, int(ch * .32) - pr,
                   int(cw * .76) + pr, int(ch * .32) + pr), fill=255)
        dark = Image.new('RGBA', (cw, ch), (26, 20, 12, 0))
        dark.putalpha(cut)
        holder = Image.new('RGBA', (S, S), (0, 0, 0, 0))
        holder.alpha_composite(dark, ((S - cw) // 2, (S - ch) // 2))
        im = Image.alpha_composite(im, holder)

    # 底部一条极细金线（落款感）
    if not fg_only:
        foot = Image.new('L', (S, S), 0)
        ImageDraw.Draw(foot).rounded_rectangle(
            (int(S * .385), int(S * .845), int(S * .615), int(S * .845) + max(5, int(S * .0095))),
            radius=3, fill=170)
        im = Image.alpha_composite(im, galpha(foot))
    return im


def make_notif_icon(px):
    """通知栏 small icon：纯白 alpha 单色，光环 + 中心卡片。"""
    Q = px * 6
    im = Image.new('L', (Q, Q), 0)
    d = ImageDraw.Draw(im)
    d.ellipse((int(Q * .10), int(Q * .10), int(Q * .90), int(Q * .90)),
              outline=255, width=max(2, int(Q * .085)))
    d.rounded_rectangle((int(Q * .34), int(Q * .36), int(Q * .66), int(Q * .64)),
                        radius=int(Q * .06), fill=255)
    im = im.resize((px, px), Image.LANCZOS)
    out = Image.new('RGBA', (px, px), (255, 255, 255, 0))
    out.putalpha(im)
    return out


def main():
    marks = {}
    for kind in ('A', 'B'):
        marks[kind] = {'legacy': compose_mark(kind, False),
                       'fore': compose_mark(kind, True)}

    for name, scale in DP:
        d = os.path.join(RES, 'mipmap-' + name)
        os.makedirs(d, exist_ok=True)
        px = int(48 * scale)
        marks['A']['legacy'].resize((px, px), Image.LANCZOS).save(
            os.path.join(d, 'ic_launcher.png'))

        dv = os.path.join(RES, 'mipmap-' + name + '-v26')
        os.makedirs(dv, exist_ok=True)
        pv = int(108 * scale)
        marks['A']['fore'].resize((pv, pv), Image.LANCZOS).save(
            os.path.join(dv, 'ic_launcher_foreground.png'))

        dn = os.path.join(RES, 'drawable-' + name)
        os.makedirs(dn, exist_ok=True)
        make_notif_icon(int(24 * scale)).save(os.path.join(dn, 'ic_notif.png'))
        print('  %-8s launcher %dpx / foreground %dpx / notif %dpx'
              % (name, px, pv, int(24 * scale)))

    os.makedirs(OUT, exist_ok=True)
    marks['A']['legacy'].resize((240, 240), Image.LANCZOS).save(os.path.join(OUT, 'icon_A.png'))
    marks['B']['legacy'].resize((240, 240), Image.LANCZOS).save(os.path.join(OUT, 'icon_B.png'))
    print('黑金图标生成完成（APK 使用主推 A）')


if __name__ == '__main__':
    main()
