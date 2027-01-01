# «Лінія»: a theme drawn by code. One thin line on calm ground, white and red. Output: Liniya.mtz (Xiaomi's format)
import io, math, struct, sys, zlib, zipfile
import cairosvg, numpy as np
from PIL import Image
OUT = sys.argv[1] if len(sys.argv) > 1 else 'Liniya.mtz'
RED, WHITE, INK, PAPER = '#E5342B', '#F3F1EE', '#0C0C0E', '#F1EFEB'

def png(im): o = io.BytesIO(); im.save(o, 'PNG'); return o.getvalue()
def svg(body, w, h, vw, vh=None, x=0, y=0):
    s = f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="{x} {y} {vw} {vh or vw}">{body}</svg>'
    return Image.open(io.BytesIO(cairosvg.svg2png(s.encode()))).convert('RGBA')
def pen(d, c=WHITE, w=1.5, extra=''): return f'<path d="{d}" fill="none" stroke="{c}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round" {extra}/>'
def dot(x, y, r, c=RED): return f'<circle cx="{x}" cy="{y}" r="{r}" fill="{c}"/>'

# ---- a compiled nine-patch: what stretches is written in a chunk of the png
def nine(im, x0, x1, y0, y1):
    b = png(im); n = 9
    c = b'npTc' + bytes([0, 2, 2, n]) + struct.pack('>7i', *[0] * 7) + struct.pack('>4i', x0, x1, y0, y1) + struct.pack(f'>{n}i', *[1] * n)
    return b[:33] + struct.pack('>I', len(c) - 4) + c + struct.pack('>I', zlib.crc32(c)) + b[33:]

# ---- the picture: a large disc hardly lighter than the ground, and one line that goes around it
def scene(w, h, night, cx, cy, r, line_a, disc, y=None):
    g = np.zeros((h, w, 3), np.float32)
    base = np.array([12, 12, 14] if night else [241, 239, 235], np.float32)
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    g[:] = base
    g += ((1 - yy / h) * (5 if night else 5))[..., None]
    d = np.sqrt((xx - cx * w) ** 2 + (yy - cy * h) ** 2)
    inside = np.clip(r * w - d + .5, 0, 1)
    fall = np.clip(1 - (yy - (cy * h - r * w)) / (2 * r * w), 0, 1)          # brighter at its top, melts away below
    g += (inside * fall * disc)[..., None] * (np.array([1.0, .93, .92]) if night else np.array([-1, -1.02, -1.04]))
    g += np.random.default_rng(7).normal(0, .55, (h, w, 1))                    # no bands in the soft tones
    im = Image.fromarray(np.clip(g, 0, 255).astype(np.uint8)).convert('RGBA')
    # from the left edge along the horizon, over the disc and away to the right
    X, Y, R = cx * w, cy * h, r * w
    t = max(2.0, w / 420)
    f = .05 * w; dx = R - math.sqrt(R * R - f * f)                            # soft where the line leaves the horizon
    path = f'M-10 {Y} H{X - R - f} Q{X - R} {Y} {X - R + dx} {Y - f} A{R} {R} 0 0 1 {X + R - dx} {Y - f} Q{X + R} {Y} {X + R + f} {Y} H{w + 10}'
    im.alpha_composite(svg(pen(path, RED, t, f'stroke-opacity="{line_a}"'), w, h, w, h))
    return im

# ---- numerals of one stroke, on a field of 100 by 150
NUM = ['M50 10 C75 10 90 26 90 50 V100 C90 124 75 140 50 140 C25 140 10 124 10 100 V50 C10 26 25 10 50 10 Z',
       'M34 30 L60 10 V140', 'M12 46 C13 24 28 10 50 10 C73 10 88 24 88 45 C88 72 12 104 12 140 H90',
       'M14 38 C18 21 32 10 51 10 C73 10 87 22 87 41 C87 60 72 71 48 71 C74 71 90 84 90 105 C90 127 74 140 50 140 C29 140 14 129 10 111',
       'M69 140 V10 L10 102 H92', 'M85 10 H27 L19 69 C27 60 38 55 51 55 C74 55 90 72 90 97 C90 123 73 140 49 140 C30 140 15 130 10 114',
       'M64 10 L19 76 M90 100 C90 123 73 140 50 140 C27 140 10 123 10 100 C10 77 27 60 50 60 C73 60 90 77 90 100 Z', 'M10 10 H90 L38 140',
       'M50 10 C70 10 84 22 84 40 C84 58 70 70 50 70 C30 70 16 58 16 40 C16 22 30 10 50 10 Z M50 70 C74 70 90 84 90 105 C90 126 74 140 50 140 C26 140 10 126 10 105 C10 84 26 70 50 70 Z',
       'M36 140 L81 74 M10 50 C10 27 27 10 50 10 C73 10 90 27 90 50 C90 73 73 90 50 90 C27 90 10 73 10 50 Z']
def number(i, w, stroke, c=WHITE): return svg(pen(NUM[i], c, stroke), w, round(w * 1.5), 100, 150)

# ---- signs on a field of 24; {R} is the red detail
G = {
 'phone': 'M7 4 H9.6 L11 8 L9 9.7 C10 11.9 12.1 14 14.3 15 L16 13 L20 14.4 V17 C20 18.7 18.7 20 17 20 C10.4 19.7 4.3 13.6 4 7 C4 5.3 5.3 4 7 4 Z|M14.5 4.5 C17 5 19 7 19.5 9.5',
 'people': 'M4 19 C4 15.5 7 13.5 12 13.5 C17 13.5 20 15.5 20 19|M12 4 C14.2 4 15.8 5.6 15.8 7.7 C15.8 9.8 14.2 11.4 12 11.4 C9.8 11.4 8.2 9.8 8.2 7.7 C8.2 5.6 9.8 4 12 4 Z',
 'chat': 'M6 5 H18 C19.7 5 21 6.3 21 8 V14 C21 15.7 19.7 17 18 17 H11 L7 20 V17 H6 C4.3 17 3 15.7 3 14 V8 C3 6.3 4.3 5 6 5 Z|M8 11 H14',
 'clock': 'M12 3.5 C16.7 3.5 20.5 7.3 20.5 12 C20.5 16.7 16.7 20.5 12 20.5 C7.3 20.5 3.5 16.7 3.5 12 C3.5 7.3 7.3 3.5 12 3.5 Z M12 12 V7.2|M12 12 L15.4 14',
 'calendar': 'M6.5 5 H17.5 C19 5 20 6 20 7.5 V17.5 C20 19 19 20 17.5 20 H6.5 C5 20 4 19 4 17.5 V7.5 C4 6 5 5 6.5 5 Z M8 3 V6.5 M16 3 V6.5|M7.5 10.5 H16.5',
 'camera': 'M5.5 7 H8 L9.5 4.8 H14.5 L16 7 H18.5 C20 7 21 8 21 9.5 V16.5 C21 18 20 19 18.5 19 H5.5 C4 19 3 18 3 16.5 V9.5 C3 8 4 7 5.5 7 Z|M12 9.6 C13.9 9.6 15.3 11 15.3 12.9 C15.3 14.8 13.9 16.2 12 16.2 C10.1 16.2 8.7 14.8 8.7 12.9 C8.7 11 10.1 9.6 12 9.6 Z',
 'sliders': 'M4 7 H12 M18 7 H20 M4 17 H6 M12 17 H20|M15 4.6 C16.3 4.6 17.4 5.7 17.4 7 C17.4 8.3 16.3 9.4 15 9.4 C13.7 9.4 12.6 8.3 12.6 7 C12.6 5.7 13.7 4.6 15 4.6 Z|M9 14.6 C10.3 14.6 11.4 15.7 11.4 17 C11.4 18.3 10.3 19.4 9 19.4 C7.7 19.4 6.6 18.3 6.6 17 C6.6 15.7 7.7 14.6 9 14.6 Z',
 'photo': 'M6.5 4.5 H17.5 C19 4.5 20 5.5 20 7 V17 C20 18.5 19 19.5 17.5 19.5 H6.5 C5 19.5 4 18.5 4 17 V7 C4 5.5 5 4.5 6.5 4.5 Z M4.5 17 L9.5 11.5 L13 15 L15 13 L19.5 17|M15.5 7.9 C16.2 7.9 16.7 8.4 16.7 9.1 C16.7 9.8 16.2 10.3 15.5 10.3 C14.8 10.3 14.3 9.8 14.3 9.1 C14.3 8.4 14.8 7.9 15.5 7.9 Z',
 'calc': 'M7 3.5 H17 C18.4 3.5 19 4.4 19 5.5 V18.5 C19 19.6 18.4 20.5 17 20.5 H7 C5.6 20.5 5 19.6 5 18.5 V5.5 C5 4.4 5.6 3.5 7 3.5 Z M8.5 12 H8.6 M12 12 H12.1 M15.4 12 H15.5 M8.5 16 H8.6 M12 16 H12.1 M15.4 16 H15.5|M8.5 7.5 H15.5',
 'folder': 'M4 8 V17 C4 18.4 5 19 6 19 H18 C19.2 19 20 18.2 20 17 V9.5 C20 8.3 19.2 7.5 18 7.5 H12 L10 5 H6 C4.8 5 4 5.8 4 7 Z|M4.5 11 H19.5',
 'globe': 'M12 3.5 C16.7 3.5 20.5 7.3 20.5 12 C20.5 16.7 16.7 20.5 12 20.5 C7.3 20.5 3.5 16.7 3.5 12 C3.5 7.3 7.3 3.5 12 3.5 Z M12 3.5 C9.4 6 8.4 9 8.4 12 C8.4 15 9.4 18 12 20.5 C14.6 18 15.6 15 15.6 12 C15.6 9 14.6 6 12 3.5 Z|M3.8 12 H20.2',
 'mail': 'M5.5 5.5 H18.5 C20 5.5 21 6.5 21 8 V16 C21 17.5 20 18.5 18.5 18.5 H5.5 C4 18.5 3 17.5 3 16 V8 C3 6.5 4 5.5 5.5 5.5 Z|M4 7.5 L12 13 L20 7.5',
 'pin': 'M12 3 C15.9 3 18.8 5.9 18.8 9.6 C18.8 14 12 21 12 21 C12 21 5.2 14 5.2 9.6 C5.2 5.9 8.1 3 12 3 Z|M12 7.4 C13.3 7.4 14.3 8.4 14.3 9.7 C14.3 11 13.3 12 12 12 C10.7 12 9.7 11 9.7 9.7 C9.7 8.4 10.7 7.4 12 7.4 Z',
 'bag': 'M5.5 8 H18.5 L19.5 18 C19.6 19.4 18.8 20.5 17.3 20.5 H6.7 C5.2 20.5 4.4 19.4 4.5 18 Z|M8.8 10.5 V7 C8.8 5 10 3.5 12 3.5 C14 3.5 15.2 5 15.2 7 V10.5',
 'note': 'M9 17 V5.5 L18.5 3.8 V15.2 M9 9 L18.5 7.3|M6.4 14.6 C7.8 14.6 9 15.7 9 17.1 C9 18.5 7.8 19.6 6.4 19.6 C5 19.6 3.9 18.5 3.9 17.1 C3.9 15.7 5 14.6 6.4 14.6 Z|M15.9 12.8 C17.3 12.8 18.5 13.9 18.5 15.3 C18.5 16.7 17.3 17.8 15.9 17.8 C14.5 17.8 13.4 16.7 13.4 15.3 C13.4 13.9 14.5 12.8 15.9 12.8 Z',
 'play': 'M12 3.5 C16.7 3.5 20.5 7.3 20.5 12 C20.5 16.7 16.7 20.5 12 20.5 C7.3 20.5 3.5 16.7 3.5 12 C3.5 7.3 7.3 3.5 12 3.5 Z|M10 8.6 L15.4 12 L10 15.4 Z',
 'page': 'M7 3.5 H14 L19 8.5 V18 C19 19.5 18 20.5 16.5 20.5 H7.5 C6 20.5 5 19.5 5 18 V6 C5 4.5 6 3.5 7 3.5 Z M8.5 16.5 H15|M8.5 12.5 H13',
 'cloud': 'M7 18.5 C4.6 18.5 3 16.9 3 14.7 C3 12.6 4.5 11.1 6.5 10.9 C7 7.9 9.3 6 12.2 6 C15.1 6 17.3 8 17.7 10.6 C19.7 10.8 21 12.4 21 14.4 C21 16.8 19.3 18.5 17 18.5 Z|M9 15 H15',
 'mic': 'M12 3.5 C13.8 3.5 15 4.8 15 6.5 V11.5 C15 13.2 13.8 14.5 12 14.5 C10.2 14.5 9 13.2 9 11.5 V6.5 C9 4.8 10.2 3.5 12 3.5 Z|M5.5 11.5 C5.5 15.2 8.2 17.8 12 17.8 C15.8 17.8 18.5 15.2 18.5 11.5 M12 17.8 V20.5',
 'compass': 'M12 3.5 C16.7 3.5 20.5 7.3 20.5 12 C20.5 16.7 16.7 20.5 12 20.5 C7.3 20.5 3.5 16.7 3.5 12 C3.5 7.3 7.3 3.5 12 3.5 Z|M15.6 8.4 L13.4 13.4 L8.4 15.6 L10.6 10.6 Z',
 'brush': 'M19.5 4.5 C15 6 11 10 9.4 13.2 L11.6 15.2 C14.6 13.4 18.4 9 19.5 4.5 Z|M9 14 C6.8 14 5.8 15.6 5.6 17.4 C5.5 18.6 4.8 19.2 4 19.4 C6.4 20.6 11 20 11.2 16',
 'lens': 'M10.8 4 C14.6 4 17.6 7 17.6 10.8 C17.6 14.6 14.6 17.6 10.8 17.6 C7 17.6 4 14.6 4 10.8 C4 7 7 4 10.8 4 Z|M15.8 15.8 L20.3 20.3',
 'card': 'M5.5 5.5 H18.5 C20 5.5 21 6.5 21 8 V16 C21 17.5 20 18.5 18.5 18.5 H5.5 C4 18.5 3 17.5 3 16 V8 C3 6.5 4 5.5 5.5 5.5 Z|M3.4 10 H20.6',
 'letters': 'M4 18 L8.5 6 L13 18 M5.6 14 H11.4|M14 10 H21 M17.5 8 V10 M19.6 10 C19 13.4 17 16 14.2 17.6 M15.6 12.6 C16.6 15 18.4 16.8 21 17.8',
 'pad': 'M7.5 7.5 H16.5 C19.2 7.5 21 9.6 21 12.4 C21 15 20.3 17.6 18.4 17.6 C16.6 17.6 16.3 15 14.6 15 H9.4 C7.7 15 7.4 17.6 5.6 17.6 C3.7 17.6 3 15 3 12.4 C3 9.6 4.8 7.5 7.5 7.5 Z M8.6 9.8 V12.8 M7.1 11.3 H10.1|M15.6 11.3 H15.7',
 'screen': 'M5 5 H19 C20.2 5 21 5.8 21 7 V14.5 C21 15.7 20.2 16.5 19 16.5 H5 C3.8 16.5 3 15.7 3 14.5 V7 C3 5.8 3.8 5 5 5 Z|M8.5 20 H15.5',
 'star': 'M12 3.8 L14.5 9.2 L20.4 9.9 L16 13.9 L17.2 19.8 L12 16.8 L6.8 19.8 L8 13.9 L3.6 9.9 L9.5 9.2 Z|M12 9.5 V13',
 # panel, status bar and Settings
 'wifi': 'M3 9.6 C5.4 7.2 8.5 5.8 12 5.8 C15.5 5.8 18.6 7.2 21 9.6 M6.2 13 C7.8 11.4 9.8 10.5 12 10.5 C14.2 10.5 16.2 11.4 17.8 13|M9.4 16.3 C10.1 15.6 11 15.2 12 15.2 C13 15.2 13.9 15.6 14.6 16.3|M12 19 H12.05',
 'bluetooth': 'M7 8 L17 16 L12 20.5 V3.5 L17 8 L7 16', 'data': 'M8 4 V20 M8 4 L4.5 7.5 M8 4 L11.5 7.5|M16 20 V4 M16 20 L12.5 16.5 M16 20 L19.5 16.5',
 'plane': 'M12 3 C13 3 13.6 4 13.6 5.2 V9.4 L20.5 13.4 V15.4 L13.6 13.4 V17.6 L15.8 19.3 V20.8 L12 19.8 L8.2 20.8 V19.3 L10.4 17.6 V13.4 L3.5 15.4 V13.4 L10.4 9.4 V5.2 C10.4 4 11 3 12 3 Z',
 'hotspot': 'M7 19 C4.6 17.4 3.2 15 3.2 12.2 C3.2 7.4 7 3.8 12 3.8 C17 3.8 20.8 7.4 20.8 12.2 C20.8 15 19.4 17.4 17 19 M9 15.6 C7.9 14.8 7.2 13.6 7.2 12.2 C7.2 9.6 9.3 7.8 12 7.8 C14.7 7.8 16.8 9.6 16.8 12.2 C16.8 13.6 16.1 14.8 15 15.6|M12 12.4 V20',
 'nfc': 'M6.5 4 H17.5 C19 4 20 5 20 6.5 V17.5 C20 19 19 20 17.5 20 H6.5 C5 20 4 19 4 17.5 V6.5 C4 5 5 4 6.5 4 Z|M8 16 V8.5 L16 15.5 V8',
 'shot': 'M4 8.5 V6 C4 4.8 4.8 4 6 4 H8.5 M15.5 4 H18 C19.2 4 20 4.8 20 6 V8.5 M20 15.5 V18 C20 19.2 19.2 20 18 20 H15.5 M8.5 20 H6 C4.8 20 4 19.2 4 18 V15.5|M9 12 H15',
 'leaf': 'M5 19 C5 10 9 5 19.5 4.5 C20 14 15.5 19.5 8 17.8|M5 19.5 C7 15 10 12 14 10', 'moon': 'M19.5 14.4 C18.4 15 17.2 15.3 15.9 15.3 C11.8 15.3 8.7 12.2 8.7 8.1 C8.7 6.8 9 5.6 9.6 4.5 C6 5.6 3.8 8.6 3.8 12.2 C3.8 16.8 7.2 20.2 11.8 20.2 C15.4 20.2 18.4 18 19.5 14.4 Z',
 'eye': 'M2.8 12 C5 8 8.2 6 12 6 C15.8 6 19 8 21.2 12 C19 16 15.8 18 12 18 C8.2 18 5 16 2.8 12 Z|M12 9.4 C13.5 9.4 14.6 10.5 14.6 12 C14.6 13.5 13.5 14.6 12 14.6 C10.5 14.6 9.4 13.5 9.4 12 C9.4 10.5 10.5 9.4 12 9.4 Z',
 'lock': 'M7 10.5 H17 C18.4 10.5 19 11.3 19 12.5 V18 C19 19.4 18.2 20.2 17 20.2 H7 C5.8 20.2 5 19.4 5 18 V12.5 C5 11.3 5.6 10.5 7 10.5 Z|M8 10.5 V8 C8 5.6 9.6 3.8 12 3.8 C14.4 3.8 16 5.6 16 8 V10.5',
 'bell': 'M5.5 16.5 C6.8 15 7 13.4 7 10.6 C7 7.2 9 4.8 12 4.8 C15 4.8 17 7.2 17 10.6 C17 13.4 17.2 15 18.5 16.5 Z|M10 19.4 C11 20.3 13 20.3 14 19.4',
 'belloff': 'M5.5 16.5 C6.8 15 7 13.4 7 10.6 C7 7.2 9 4.8 12 4.8 C15 4.8 17 7.2 17 10.6 C17 13.4 17.2 15 18.5 16.5 Z M10 19.4 C11 20.3 13 20.3 14 19.4|M4 4 L20 20',
 'vibrate': 'M9 4.5 H15 C16.2 4.5 16.8 5.2 16.8 6.3 V17.7 C16.8 18.8 16.2 19.5 15 19.5 H9 C7.8 19.5 7.2 18.8 7.2 17.7 V6.3 C7.2 5.2 7.8 4.5 9 4.5 Z|M4 9 V15 M20 9 V15',
 'link': 'M4 6.5 H15 M4 6.5 V15.5 H11 M2.8 18.5 H11|M15.5 10 H19 C19.8 10 20.3 10.5 20.3 11.3 V17.8 C20.3 18.6 19.8 19.1 19 19.1 H15.5 C14.7 19.1 14.2 18.6 14.2 17.8 V11.3 C14.2 10.5 14.7 10 15.5 10 Z',
 'sun': 'M12 8 C14.2 8 16 9.8 16 12 C16 14.2 14.2 16 12 16 C9.8 16 8 14.2 8 12 C8 9.8 9.8 8 12 8 Z|M12 3 V4.6 M12 19.4 V21 M3 12 H4.6 M19.4 12 H21 M5.6 5.6 L6.8 6.8 M17.2 17.2 L18.4 18.4 M18.4 5.6 L17.2 6.8 M6.8 17.2 L5.6 18.4',
 'speaker': 'M4 9.8 H7.4 L12 6 V18 L7.4 14.2 H4 Z|M15 9.2 C16.6 10.8 16.6 13.2 15 14.8 M17.8 6.6 C20.8 9.6 20.8 14.4 17.8 17.4', 'speakeroff': 'M4 9.8 H7.4 L12 6 V18 L7.4 14.2 H4 Z|M15.5 9.5 L20.5 14.5 M20.5 9.5 L15.5 14.5',
 'apps': 'M5 5 H10 V10 H5 Z M14 14 H19 V19 H14 Z M5 14 H10 V19 H5 Z|M14 5 H19 V10 H14 Z', 'phoneinfo': 'M8.5 3.5 H15.5 C16.9 3.5 17.5 4.3 17.5 5.4 V18.6 C17.5 19.7 16.9 20.5 15.5 20.5 H8.5 C7.1 20.5 6.5 19.7 6.5 18.6 V5.4 C6.5 4.3 7.1 3.5 8.5 3.5 Z|M10.5 17.5 H13.5',
 'more': 'M12 3.5 C16.7 3.5 20.5 7.3 20.5 12 C20.5 16.7 16.7 20.5 12 20.5 C7.3 20.5 3.5 16.7 3.5 12 C3.5 7.3 7.3 3.5 12 3.5 Z|M8.2 12 H8.25 M12 12 H12.05 M15.8 12 H15.85', 'shield': 'M12 3.5 L19 6 V11.5 C19 16 16.2 19 12 20.8 C7.8 19 5 16 5 11.5 V6 Z|M9 12 L11.3 14.2 L15.2 9.8',
 'battery': 'M9 5.5 H15 C16.2 5.5 17 6.3 17 7.5 V18.5 C17 19.7 16.2 20.5 15 20.5 H9 C7.8 20.5 7 19.7 7 18.5 V7.5 C7 6.3 7.8 5.5 9 5.5 Z M10.5 3 H13.5|M10 16.8 H14', 'home': 'M4.5 11 L12 4.5 L19.5 11 V18 C19.5 19.2 18.8 20 17.5 20 H6.5 C5.2 20 4.5 19.2 4.5 18 Z|M10 20 V15 H14 V20',
 'ring': 'M12 3.8 C16.5 3.8 20.2 7.5 20.2 12 C20.2 16.5 16.5 20.2 12 20.2 C7.5 20.2 3.8 16.5 3.8 12 C3.8 7.5 7.5 3.8 12 3.8 Z|M12 7.5 V12.5 M12 16 H12.05', 'spark': 'M11 4 C11.6 8.8 13.2 10.4 18 11 C13.2 11.6 11.6 13.2 11 18 C10.4 13.2 8.8 11.6 4 11 C8.8 10.4 10.4 8.8 11 4 Z|M18 16 V20 M16 18 H20',
 'hourglass': 'M7 4 H17 M7 20 H17 M8 4 C8 8 11 10 12 12 C13 10 16 8 16 4 M8 20 C8 16 11 14 12 12 C13 14 16 16 16 20|M10.6 18 H13.4', 'heart': 'M12 19.5 C6 15.6 3.6 12.4 3.6 9.2 C3.6 6.6 5.5 4.8 7.9 4.8 C9.7 4.8 11.2 5.8 12 7.4 C12.8 5.8 14.3 4.8 16.1 4.8 C18.5 4.8 20.4 6.6 20.4 9.2 C20.4 12.4 18 15.6 12 19.5 Z|M8 10.5 H16',
 'letterg': 'M19.6 12 H12.5 M19.6 12 C19.6 16.4 16.6 19.8 12.2 19.8 C7.8 19.8 4.4 16.4 4.4 12 C4.4 7.6 7.8 4.2 12.2 4.2 C14.4 4.2 16.2 5 17.6 6.4',
 'back': 'M14.5 5.5 L8 12 L14.5 18.5', 'circle': 'M12 5 C15.9 5 19 8.1 19 12 C19 15.9 15.9 19 12 19 C8.1 19 5 15.9 5 12 C5 8.1 8.1 5 12 5 Z', 'square': 'M7.5 5.5 H16.5 C17.8 5.5 18.5 6.2 18.5 7.5 V16.5 C18.5 17.8 17.8 18.5 16.5 18.5 H7.5 C6.2 18.5 5.5 17.8 5.5 16.5 V7.5 C5.5 6.2 6.2 5.5 7.5 5.5 Z',
 'down': 'M5.5 9.5 L12 16 L18.5 9.5', 'x': 'M6 6 L18 18 M18 6 L6 18', 'edit': 'M5 19 L6 15 L16 5 L19 8 L9 18 Z M14 7 L17 10', 'phones': 'M4.5 16 V12 C4.5 7.6 7.7 4.5 12 4.5 C16.3 4.5 19.5 7.6 19.5 12 V16 M4.5 14 H7 V19.5 H6 C5 19.5 4.5 19 4.5 18 Z M19.5 14 H17 V19.5 H18 C19 19.5 19.5 19 19.5 18 Z', 'alarm': 'M12 5.8 C16 5.8 19 8.8 19 12.8 C19 16.8 16 19.8 12 19.8 C8 19.8 5 16.8 5 12.8 C5 8.8 8 5.8 12 5.8 Z M12 9 V13 L14.6 14.6 M3.6 7.4 L6.6 4.6 M20.4 7.4 L17.4 4.6',
}
def sign(n, size, w=1.5, red=True, pad=0):
    p = G[n].split('|')
    return svg(''.join(pen(d, RED if red and i else WHITE, w) for i, d in enumerate(p)), size, size, 24 + 2 * pad, None, -pad, -pad)

# the plate all icons without a picture in the theme get from the app, so both kinds stand together
def squircle(s, o=0):
    k = (s - 2 * o) / 100
    return f'<g transform="translate({o} {o}) scale({k})">%s</g>', 'M50 2 C88 2 98 12 98 50 C98 88 88 98 50 98 C12 98 2 88 2 50 C2 12 12 2 50 2 Z'
def icon(n):
    S = 204; g, d = squircle(S)
    im = svg('<defs><linearGradient id="a" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#2c2f35"/><stop offset="1" stop-color="#121317"/></linearGradient>'
             '<linearGradient id="b" x1="0" y1="0" x2=".6" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".25"/><stop offset=".5" stop-color="#fff" stop-opacity=".06"/><stop offset="1" stop-color="#fff" stop-opacity=".1"/></linearGradient></defs>'
             + g % f'<path d="{d}" fill="url(#a)"/>' + squircle(S, 1.5)[0] % f'<path d="{d}" fill="none" stroke="url(#b)" stroke-width="1"/>', S, S, S)
    q = 124
    im.alpha_composite(sign(n, q, 1.35), ((S - q) // 2, (S - q) // 2))
    return im
APPS = {'phone': 'com.google.android.dialer com.android.phone com.android.dialer', 'people': 'com.google.android.contacts com.android.contacts', 'chat': 'com.google.android.apps.messaging com.android.mms com.android.messaging',
 'clock': 'com.google.android.deskclock com.android.deskclock zte.com.cn.alarmclock', 'calendar': 'com.google.android.calendar com.android.calendar', 'camera': 'com.zte.camera com.android.camera com.android.camera2 cn.nubia.camera',
 'sliders': 'com.android.settings', 'photo': 'com.google.android.apps.photos com.android.gallery3d cn.nubia.gallery3d com.miui.gallery', 'calc': 'com.google.android.calculator com.android.calculator2 cn.nubia.calculator2 com.zte.calculator',
 'folder': 'com.google.android.apps.nbu.files com.android.documentsui zte.com.cn.filer com.android.fileexplorer com.google.android.documentsui', 'globe': 'com.android.chrome com.android.browser', 'mail': 'com.google.android.gm com.android.email',
 'pin': 'com.google.android.apps.maps', 'bag': 'com.android.vending', 'note': 'com.google.android.apps.youtube.music com.android.music', 'play': 'com.google.android.youtube com.google.android.videos', 'page': 'com.google.android.keep com.zte.notes cn.nubia.notepad.preset com.android.notes com.google.android.apps.docs.editors.docs',
 'cloud': 'com.google.android.apps.docs com.google.android.apps.weather', 'mic': 'com.android.soundrecorder com.zte.soundrecorder cn.nubia.soundrecorder.preset', 'compass': 'com.zte.compass cn.nubia.compass com.android.compass', 'brush': 'com.zte.beautify io.github.blackorange.themes com.android.thememanager',
 'lens': 'com.google.android.googlequicksearchbox', 'card': 'com.google.android.apps.walletnfcrel', 'letters': 'com.google.android.apps.translate', 'pad': 'com.google.android.play.games cn.nubia.gamelauncher', 'screen': 'com.google.android.apps.chromecast.app', 'star': 'com.google.android.apps.subscriptions.red'}

files = {}
def part(n): return files.setdefault(n, {})
def both(p, n, im):
    b = im if isinstance(im, bytes) else png(im)
    p[f'res/drawable-xxhdpi/{n}'] = b; p[f'nightmode/res/drawable-xxhdpi/{n}'] = b

# ---- icons
p = part('icons')
for g, l in APPS.items():
    b = png(icon(g))
    for a in l.split(): p[f'res/drawable-xxhdpi/{a}.png'] = b
p['transform_config.xml'] = b'<?xml version="1.0" encoding="utf-8"?>\n<IconTransform><PointsMapping><Point fromX="0" fromY="0" toX="14" toY="14"/><Point fromX="90" fromY="0" toX="76" toY="14"/><Point fromX="90" fromY="90" toX="76" toY="76"/><Point fromX="0" fromY="90" toX="14" toY="76"/></PointsMapping></IconTransform>'

# ---- Settings and the ground of all system apps
S = part('com.android.settings')
for g, l in {'wifi': 'ic_wifi_settings', 'bluetooth': 'ic_bluetooth_settings', 'data': 'ic_settings_dualsim', 'link': 'ic_device_connection', 'brush': 'ic_wallpaper_settings', 'sun': 'ic_display_settings', 'bell': 'ic_notification_center', 'speaker': 'ic_sound_settings',
             'lock': 'ic_unlock_set_settings', 'apps': 'ic_system_app_settings', 'phoneinfo': 'ic_my_device', 'more': 'ic_other_advanced_settings', 'shield': 'ic_privacy_protection', 'people': 'ic_account_settings', 'pin': 'ic_location_settings', 'battery': 'ic_battery_settings',
             'home': 'ic_miui_home_settings', 'letterg': 'ic_google_settings', 'ring': 'ic_settings_safety_emergency', 'spark': 'ic_hyper_ai', 'hourglass': 'ic_app_timer', 'heart': 'ic_google_wellbeing'}.items(): S[f'res/drawable-xxhdpi/{l}.png'] = png(sign(g, 144, 1.5))
F = part('framework-miui-res')
def row(night):
    W, H, m, v, r = 360, 141, 24, 6, 34                                       # field, margins, corner
    edge, fill = (('#7E2722', '#131316') if night else ('#E5342B', '#FBFAF8'))
    return nine(svg(f'<rect x="{m}" y="{v}" width="{W - 2 * m}" height="{H - 2 * v}" rx="{r}" fill="{fill}" stroke="{edge}" stroke-width="{3 if night else 2.6}" stroke-opacity="{1 if night else .8}"/>', W, H, W, H), 70, W - 70, 46, H - 46)
for night in (0, 1):
    q, k = ('nightmode/' if night else ''), ('dark' if night else 'light')
    F[f'{q}framework-miui/res/drawable-xxhdpi/window_bg_{k}.png'] = png(scene(1080, 2340, night, 1.0, .195, .40, .55 if night else .5, 13 if night else 11).convert('RGB'))
    F[f'{q}framework-miui/res/drawable-xxhdpi/list_item_bg_normal_{k}.9.png'] = row(night)
COL = '''<?xml version="1.0" encoding="utf-8"?>
<resources>
  <color name="miuix_color_blue_light_primary_default">#E5342B</color>
  <color name="miuix_appcompat_sliding_button_bar_on_light">#E5342B</color>
  <color name="dialog_bg_color_light">#FBFAF8</color>
  <color name="dialog_bg_color_dark">#17171A</color>
</resources>'''.encode()
F['theme_values.xml'] = COL; S['theme_values.xml'] = COL

# ---- panel, status bar, volume, navigation
U = part('com.android.systemui')
U['theme_values.xml'] = U['nightmode/theme_values.xml'] = '''<?xml version="1.0" encoding="utf-8"?>
<resources>
  <color name="qs_enabled_color">#E6E5342B</color>
  <color name="qs_icon_enabled_color">#FFFFFF</color>
  <color name="miui_volume_bg_color">#B3101012</color>
  <color name="miui_volume_color_accent">#E5342B</color>
  <color name="toggle_slider_icon_color">#F3F1EE</color>
</resources>'''.encode()
def plate(s, r, fill, line=None, w=0): return svg(f'<rect x="{w / 2}" y="{w / 2}" width="{s - w}" height="{s - w}" rx="{r}" fill="{fill[0]}" fill-opacity="{fill[1]}"' + (f' stroke="{line[0]}" stroke-opacity="{line[1]}" stroke-width="{w}"' if line else '') + '/>', s, s, s)
both(U, 'qs_background_enabled.9.png', nine(plate(168, 84, (RED, .9)), 82, 86, 82, 86))
both(U, 'toggle_slider_background.9.png', nine(plate(168, 84, ('#fff', .13)), 82, 86, 82, 86))
both(U, 'toggle_slider_progress_background.9.png', nine(plate(168, 84, (RED, .95)), 82, 86, 82, 86))
U['res/drawable-xxhdpi/notification_item_bg.9.png'] = nine(plate(138, 42, ('#FBFAF8', .94), (RED, .35), 3), 66, 72, 66, 72)
U['nightmode/res/drawable-xxhdpi/notification_item_bg.9.png'] = nine(plate(138, 42, ('#151518', .9), (RED, .55), 3), 66, 72, 66, 72)
for n, g in {'wifi': 'wifi', 'bluetooth': 'bluetooth', 'cellular': 'data', 'airplane': 'plane', 'hotspot': 'hotspot', 'location': 'pin', 'nfc': 'nfc', 'screen_shot': 'shot', 'power_save': 'leaf', 'quiet': 'moon', 'paper_mode': 'eye', 'screen_lock': 'lock', 'mute': 'belloff', 'vibrate': 'vibrate'}.items():
    both(U, f'ic_cc_qs_{n}_on.png', sign(g, 96, 1.5, False))
    both(U, f'ic_cc_qs_{n}_off.png', sign('bell' if n == 'mute' else g, 96, 1.5, False))
for i in range(6):                                                                # five upright lines
    b = ''.join(pen(f'M{4 + 6 * k} 24 V{19.5 - 3.6 * k}', WHITE, 2.6, '' if k < i else 'stroke-opacity=".28"') for k in range(5))
    both(U, f'stat_sys_signal_{i}.png', svg(b, 96, 78, 32, 26))
arcs = ['M12 19.6 H12.05', 'M8.9 16 C9.8 15.1 10.8 14.7 12 14.7 C13.2 14.7 14.2 15.1 15.1 16', 'M5.7 12.4 C7.4 10.7 9.6 9.8 12 9.8 C14.4 9.8 16.6 10.7 18.3 12.4', 'M2.5 8.8 C5.1 6.2 8.4 4.9 12 4.9 C15.6 4.9 18.9 6.2 21.5 8.8']
for i in range(5): both(U, f'stat_sys_wifi_signal_{i}.png', svg(''.join(pen(d, WHITE, 2, '' if k < i else 'stroke-opacity=".28"') for k, d in enumerate(arcs)), 96, 80, 24, 20, 0, 2.5))
strip = Image.new('RGBA', (80, 40 * 21))
for i in range(21):
    body = '<rect x="4" y="6" width="64" height="28" rx="9" fill="none" stroke="#fff" stroke-width="3"/>' + pen('M74 16 V24', '#fff', 3.4)
    if i: body += f'<rect x="9" y="11" width="{54 * i / 20}" height="18" rx="{min(5, 27 * i / 20)}" fill="#fff"/>'
    strip.paste(svg(body, 80, 40, 80, 40), (0, 40 * i))
U['res/raw-xxhdpi/stat_sys_battery.png'] = U['nightmode/res/raw-xxhdpi/stat_sys_battery.png'] = png(strip)
for n, g in {'stat_sys_alarm': 'alarm', 'stat_sys_data_bluetooth': 'bluetooth', 'stat_sys_data_bluetooth_connected': 'bluetooth', 'stat_sys_gps_on': 'pin', 'stat_sys_headset_without_mic': 'phones', 'stat_sys_headset': 'phones', 'stat_sys_nfc': 'nfc', 'stat_sys_quiet_mode': 'moon',
             'stat_sys_ringer_silent': 'belloff', 'stat_sys_ringer_vibrate': 'vibrate', 'stat_sys_signal_flightmode': 'plane', 'stat_sys_wifi_ap_on': 'hotspot'}.items(): both(U, n + '.png', sign(g, 72, 2, False))
for n, g in {'ic_miui_volume_alarm': 'alarm', 'ic_miui_volume_ringer': 'bell', 'ic_miui_volume_ringer_mute': 'belloff', 'ic_miui_volume_media': 'speaker', 'ic_miui_volume_media_mute': 'speakeroff', 'ic_miui_volume_headset': 'phones'}.items(): both(U, n + '.png', sign(g, 96, 1.6, False))
for n, g in {'ic_sysbar_back': 'back', 'ic_sysbar_home': 'circle', 'ic_sysbar_recent': 'square', 'ic_sysbar_back_ime': 'down'}.items(): both(U, n + '.png', sign(g, 96, 1.5, False))
for n, g in {'notifications_clear_all': 'x', 'qs_control_tiles_edit': 'edit', 'qs_control_settings': 'sliders'}.items(): both(U, n + '.png', sign(g, 96, 1.5, False))
both(U, 'btn_clear_all.9.png', nine(plate(138, 69, ('#fff', .10), (RED, .9), 3), 68, 70, 68, 70))

# ---- the lock screen: two rows of large numerals, the day beside them, and the line that draws itself on waking
# the weather, by Xiaomi's numbers; 100 and 101 are a clear and a changeable night
CLOUD = 'M7.2 15.6 C5 15.6 3.4 14.1 3.4 12 C3.4 10 4.9 8.6 6.8 8.4 C7.3 5.7 9.4 4 12.1 4 C14.9 4 17 5.8 17.4 8.3 C19.3 8.5 20.6 10 20.6 11.9 C20.6 14 18.9 15.6 16.8 15.6 Z'
G.update({
 'w_sun': G['sun'], 'w_moon': G['moon'] + '|M16.5 5 V8 M15 6.5 H18',
 'w_part': 'M8.4 19 C6.2 19 4.6 17.5 4.6 15.5 C4.6 13.6 6 12.2 7.9 12 C8.4 9.6 10.3 8 12.7 8 C15.3 8 17.2 9.7 17.6 12 C19.4 12.2 20.6 13.6 20.6 15.4 C20.6 17.4 19 19 17 19 Z|M5 10.2 C4.4 6.8 6.8 4.2 9.8 4.2 C10.9 4.2 11.9 4.6 12.7 5.2 M3 5.2 L2.2 4.6 M8.6 1.6 V1.7 M2 9.8 H1.9',
 'w_cloud': 'M7.2 18.4 C5 18.4 3.4 16.9 3.4 14.8 C3.4 12.8 4.9 11.4 6.8 11.2 C7.3 8.5 9.4 6.8 12.1 6.8 C14.9 6.8 17 8.6 17.4 11.1 C19.3 11.3 20.6 12.8 20.6 14.7 C20.6 16.8 18.9 18.4 16.8 18.4 Z|M9.4 15 H14.6',
 'w_rain': CLOUD + '|M8.6 18.4 L7.8 20.8 M12.6 18.4 L11.8 20.8 M16.6 18.4 L15.8 20.8', 'w_pour': CLOUD + '|M8 18 L6.8 21.8 M11 18 L9.8 21.8 M14 18 L12.8 21.8 M17 18 L15.8 21.8',
 'w_snow': CLOUD + '|M8 19 H8.05 M12 19 H12.05 M16 19 H16.05 M10 21.6 H10.05 M14 21.6 H14.05', 'w_sleet': CLOUD + '|M8.4 18.4 L7.6 20.8 M12 19.6 H12.05 M16.4 18.4 L15.6 20.8',
 'w_storm': CLOUD + '|M12.8 13 L10 17.6 H13.8 L11.4 21.8', 'w_fog': 'M4 7 H17 M7 11 H20 M4 15 H15|M9 19 H19'})
SKY = {'w_sun': [0], 'w_moon': [100], 'w_part': [1], 'w_cloud': [2, 101], 'w_fog': [3, 18, 20, 29, 30, 31, 32, 35, 53], 'w_rain': [4, 11, 21], 'w_storm': [5, 6, 7], 'w_sleet': [12, 19], 'w_pour': [8, 9, 10, 22, 23, 24, 25], 'w_snow': [13, 14, 15, 16, 17, 26, 27, 28, 33]}
NIGHT = 'ifelse(ge(#hour24,21)+lt(#hour24,6),ifelse(eq(#weather_id,0),100,eq(#weather_id,1),101,#weather_id),#weather_id)'
BIND = '''<VariableBinders>
    <ContentProviderBinder name="weather" uri="content://weather/weather" columns="city_name,temperature,tmplows,tmphighs,description,weather_type" countName="hasweather">
      <Variable name="weather_id" type="int" column="weather_type"/>
      <Variable name="weather_temperature" type="string" column="temperature"/>
      <Variable name="weather_low" type="string" column="tmplows"/>
      <Variable name="weather_high" type="string" column="tmphighs"/>
      <Variable name="weather_description" type="string" column="description"/>
    </ContentProviderBinder>
  </VariableBinders>'''
L = part('lockscreen')
for i in range(10): L[f'advance/time/time_{i}.png'] = png(number(i, 270, 4.6))
for g, l in SKY.items():
    for i in l: L[f'advance/weather/weather_{i}.png'] = png(sign(g, 132, 1.2))
L['advance/time/time_dot.png'] = png(svg(dot(20, 55, 5.5) + dot(20, 98, 5.5), 108, 405, 40, 150))
def pair(y, var, lead):
    return ''.join(f'<Image x="{x}" y="{y}" w="270" h="405" src="time/time.png" srcid="{e}"/>' for x, e in ((62, f'int({var}/10)'), (342, f'{var}%10')))
H, M = 'ifelse(#time_format,#hour24,#hour12)', '#minute'
L['advance/manifest.xml'] = f'''<?xml version="1.0" encoding="utf-8"?>
<Lockscreen version="1" frameRate="30" displayDesktop="false" screenWidth="1080">
  <ExternalCommands>
    <Trigger action="resume"><Command target="draw.animation" value="play"/></Trigger>
  </ExternalCommands>
  {BIND}
  <Var name="draw"><VariableAnimation loop="false"><AniFrame value="0" time="0"/><AniFrame value="0.55" time="180"/><AniFrame value="0.86" time="380"/><AniFrame value="1" time="650"/></VariableAnimation></Var>
  <Wallpaper/>
  <Group x="0" y="0" alpha="90+165*#draw">
    {pair(210, H, 0)}
    {pair(645, M, 0)}
  </Group>
  <Group x="0" y="0" alpha="255*#draw" visibility="#hasweather">
    <Image x="678" y="226" w="116" h="116" src="weather/weather.png" srcid="{NIGHT}"/>
    <Text x="690" y="352" size="104" color="#FFF3F1EE" alpha="240" format="%s°" paras="@weather_temperature"/>
    <Text x="690" y="488" size="38" color="#FFF3F1EE" alpha="220" w="350" marqueeSpeed="30" format="%s" paras="@weather_description"/>
    <Text x="690" y="540" size="34" color="#FFF3F1EE" alpha="140" format="%s° … %s°" paras="@weather_low,@weather_high"/>
  </Group>
  <Rectangle x="690" y="1012" w="300*#draw" h="4" fillColor="{RED}"/>
  <DateTime x="690" y="905" format="EEEE" size="46" color="#FFF3F1EE" alpha="235*#draw"/>
  <DateTime x="690" y="958" format="d MMMM" size="38" color="#FFF3F1EE" alpha="150*#draw"/>
  <Text x="690" y="1032" size="32" color="#FFF3F1EE" alpha="150*#draw" format="%d%%" paras="#battery_level" visibility="eq(#battery_state,1)+eq(#battery_state,3)"/>
</Lockscreen>'''.encode()

# ---- the widget: the same numerals in one row
C = part('clock_2x4')
for i in range(10): C[f'time_{i}.png'] = png(number(i, 170, 5.4))
for g, l in SKY.items():
    for i in l: C[f'weather/weather_{i}.png'] = png(sign(g, 84, 1.5))
def wide(e, x): return f'<Image x="#view_width/2{x:+d}" y="#view_height/2-190" w="170" h="255" src="time.png" srcid="{e}"/>'
C['manifest.xml'] = f'''<?xml version="1.0" encoding="utf-8"?>
<Clock version="1" frameRate="1" screenWidth="1080" type="awesome">
  {BIND}
  {wide(f'int({H}/10)', -412)}{wide(f'{H}%10', -232)}{wide('int(#minute/10)', 62)}{wide('#minute%10', 242)}
  <Circle x="#view_width/2" y="#view_height/2-100" r="7" fillColor="{RED}"/>
  <Circle x="#view_width/2" y="#view_height/2-26" r="7" fillColor="{RED}"/>
  <Rectangle x="#view_width/2-400" y="#view_height/2+112" w="70" h="4" fillColor="{RED}"/>
  <DateTime x="#view_width/2-304" y="#view_height/2+113" format="EEEE, d MMMM" size="44" color="#FFF3F1EE" alpha="225" alignV="center"/>
  <Image x="#view_width/2+264" y="#view_height/2+73" w="72" h="72" src="weather/weather.png" srcid="{NIGHT}" visibility="#hasweather"/>
  <Text x="#view_width/2+350" y="#view_height/2+113" size="48" color="#FFF3F1EE" alpha="240" alignV="center" format="%s°" paras="@weather_temperature" visibility="#hasweather"/>
</Clock>'''.encode()

# ---- wallpapers
def jpg(im): o = io.BytesIO(); im.convert('RGB').save(o, 'JPEG', quality=95, subsampling=0); return o.getvalue()
home, lock = scene(1260, 2800, 1, .5, .70, .33, .85, 15), scene(1260, 2800, 1, .5, .80, .33, .95, 15)
def zipped(d):
    o = io.BytesIO()
    with zipfile.ZipFile(o, 'w', zipfile.ZIP_DEFLATED) as z:
        for n, b in d.items(): z.writestr(n, b)
    return o.getvalue()
with zipfile.ZipFile(OUT, 'w', zipfile.ZIP_DEFLATED) as z:
    z.writestr('description.xml', '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<MIUI-Theme>\n<title>Лінія</title>\n<designer>blackorange</designer>\n<author>blackorange</author>\n<version>1.0</version>\n<uiVersion>14</uiVersion>\n<description>Одна лінія, білий і червоний</description>\n</MIUI-Theme>')
    z.writestr('wallpaper/default_wallpaper.jpg', jpg(home)); z.writestr('wallpaper/default_lock_wallpaper.jpg', jpg(lock))
    for n, d in files.items(): z.writestr(n, zipped(d))
print(OUT, sum(len(d) for d in files.values()), 'files')
