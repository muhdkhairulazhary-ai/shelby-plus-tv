"""Night mountain lake for Shelby+: 3D height map (ridged noise) rendered with vox.c, then sky, mist, treeline,
town lights and a rippled lake reflection. Entirely procedural and original."""
import numpy as np, cv2, subprocess, sys, os
W, H = 1920, 1080
N = 1024
HOR = 790            # lake shore on screen
rng = np.random.default_rng(4)
D = os.path.dirname(os.path.abspath(__file__))


def noise(n, base, seed):
    r = np.random.default_rng(seed); g = r.random((base + 1, base + 1)).astype(np.float32)
    return cv2.resize(g, (n, n), interpolation=cv2.INTER_CUBIC)


def ridged(n, oct_, base, seed):
    out = np.zeros((n, n), np.float32); amp = 1; w = np.ones((n, n), np.float32); tot = 0
    for o in range(oct_):
        v = noise(n, base * 2 ** o, seed + o)
        v = 1 - np.abs(v * 2 - 1); v = v * v
        out += v * amp * w; tot += amp
        w = np.clip(v * 1.6, 0, 1); amp *= .5
    return out / tot

yy, xx = np.mgrid[0:N, 0:N].astype(np.float32)
hgt = ridged(N, 8, 3, 100)
# Massifs: a high central peak, a left shoulder and lower right peaks; valley (lake) in the front rows.
env = np.zeros((N, N), np.float32)
for (px, py, hh, r) in [(520, 600, 1.0, 220), (270, 560, .8, 190), (700, 520, .6, 170), (890, 600, .78, 200), (90, 640, .62, 200), (980, 700, .55, 180)]:
    env += hh * np.exp(-(((xx - px) / r) ** 2 + ((yy - py) / (r * .9)) ** 2))
env = np.clip(env, 0, 1.1)
rel = (hgt * .7 + .3) * env ** 1.4
foot = (ridged(N, 6, 6, 300) * .6 + .4) * np.exp(-((yy - 360) / 55) ** 2) * .34
rel = np.maximum(rel, foot)
height = rel * 330
height *= np.clip((yy - 250) / 120, 0, 1)  # flat lake floor in front
height[height < 1] = 0

# Shading: normals, moon from upper right-front, snow on high gentle ground, dark rock elsewhere.
gx = cv2.Sobel(height, cv2.CV_32F, 1, 0, ksize=3) / 8; gy = cv2.Sobel(height, cv2.CV_32F, 0, 1, ksize=3) / 8
nz = 1 / np.sqrt(gx ** 2 + gy ** 2 + 1); nx = -gx * nz; ny = -gy * nz
L = np.array([.55, -.45, .70]); L /= np.linalg.norm(L)
lam = np.clip(nx * L[0] + ny * L[1] + nz * L[2], 0, 1)
slope = 1 - nz
detail = noise(N, 120, 7) * .5 + noise(N, 40, 9) * .5
snow = np.clip((rel - .30 + (detail - .5) * .25) * 5, 0, 1) * np.clip(1 - (slope - .45) * 3, 0, 1)
rock = np.array([46, 38, 34], np.float32)          # BGR, cool grey
snowc = np.array([226, 214, 206], np.float32)
forest = np.array([20, 22, 16], np.float32)
low = np.clip(1 - (rel - .12) / .16, 0, 1)
base = rock * (1 - snow[..., None]) + snowc * snow[..., None]
base = base * (1 - low[..., None]) + forest * low[..., None]
shade = (.18 + .95 * lam)[..., None]
col = base * shade
col[..., :] += np.array([28, 14, 6]) * (1 - lam[..., None])  # blue in the shadows
col = col[..., ::-1].copy()  # vox works in RGB order of channels as given; keep BGR consistently below
col = col[..., ::-1].copy()

height.astype(np.float32).tofile('/tmp/vh.f32'); col.astype(np.float32).tofile('/tmp/vc.f32')
camz = 34; sc = 560; far = 900
subprocess.check_call([os.path.join(D, 'vox'), str(N), '/tmp/vh.f32', '/tmp/vc.f32', str(W), str(H), '512', '0', str(camz), str(HOR - 40), str(sc), str(far),
                       '/tmp/vi.f32', '/tmp/vm.u8', '0.0016', '70', '52', '44'])
terr = np.fromfile('/tmp/vi.f32', np.float32).reshape(H, W, 3)
mask = np.fromfile('/tmp/vm.u8', np.uint8).reshape(H, W).astype(np.float32) / 255
mask[HOR:] = 0

Y, X = np.mgrid[0:H, 0:W].astype(np.float32)
# Sky.
t = np.clip(Y / HOR, 0, 1)[..., None]
top, mid, hor = np.array([22, 11, 5]), np.array([60, 33, 20]), np.array([112, 74, 62])
sky = np.where(t < .6, top + (mid - top) * (t / .6), mid + (hor - mid) * ((t - .6) / .4))
def fbm2(seed, aspect):
    r = np.random.default_rng(seed); o = np.zeros((H, W), np.float32); a = 1; tot = 0
    for k in range(6):
        gh = int(3 * 2 ** k); gw = max(2, int(3 * 2 ** k * aspect))
        o += a * cv2.resize(r.random((gh, gw)).astype(np.float32), (W, H), interpolation=cv2.INTER_CUBIC); tot += a; a *= .5
    o /= tot; lo, hi = np.percentile(o, 1), np.percentile(o, 99); return np.clip((o - lo) / (hi - lo), 0, 1)
cl = np.clip((fbm2(11, .35) - .5) * 2, 0, 1) ** 1.4 * np.clip(X / W * 1.3 - .15, .1, 1) * np.exp(-((Y - 560) / 170) ** 2)
sky = sky + cl[..., None] * np.array([125, 105, 98]) * .6
for _ in range(550):
    x, y = rng.integers(0, W), int(rng.random() ** 1.7 * 560); sky[y, x] += (rng.random() ** 3 * 190 + 30) * (1 - cl[y, x])
img = sky * (1 - mask[..., None]) + terr * mask[..., None]

# Mist rolling through the valley.
mist = np.exp(-((Y - (HOR - 70)) / 45) ** 2) * (0.3 + 0.7 * fbm2(5, 6))
img += mist[..., None] * np.array([118, 104, 98]) * .55

# Treeline with conifers, and town lights.
tl = HOR - 18 - 14 * fbm2(13, 1)[0]
for i in range(0, W, 3):
    if rng.random() < .6:
        hh = rng.uniform(8, 32); w = hh * .27
        cv2.fillPoly(img, [np.array([[i - w, HOR], [i, tl[min(i, W - 1)] - hh], [i + w, HOR]], np.int32)], (13, 10, 8), lineType=cv2.LINE_AA)
img[(Y >= tl[None, :]) & (Y < HOR)] = (13, 10, 8)
lights = np.zeros((H, W), np.float32)
for cx, n, sp in [(1030, 80, 150), (1380, 40, 90), (540, 22, 90), (1720, 14, 60), (240, 10, 50)]:
    for _ in range(n):
        lx = int(rng.normal(cx, sp)); ly = int(HOR - 3 - abs(rng.normal(0, 5)))
        if 0 <= lx < W: lights[ly, lx] += rng.uniform(.6, 1)
glow = cv2.GaussianBlur(lights, (0, 0), 7) * 10 + cv2.GaussianBlur(lights, (0, 0), 1.1) * 3.5
img += glow[..., None] * np.array([80, 165, 255])

# Lake.
rh = H - HOR
src = img[HOR - rh:HOR][::-1].copy()
ry, rx = np.mgrid[0:rh, 0:W].astype(np.float32)
rip = np.sin(ry * .5 + np.sin(rx * .012) * 2) * (0.5 + ry * .02)
refl = cv2.remap(src, rx + rip, ry, cv2.INTER_LINEAR, borderMode=cv2.BORDER_REFLECT)
refl = cv2.GaussianBlur(refl, (0, 0), sigmaX=2, sigmaY=3) * .6
st = cv2.resize(lights[HOR - 10:HOR].max(axis=0, keepdims=True), (W, rh))
st = cv2.GaussianBlur(st, (0, 0), sigmaX=2.5, sigmaY=.1) * np.exp(-ry / 110) * (0.55 + .45 * fbm2(21, .2)[:rh])
refl += st[..., None] * np.array([70, 140, 230]) * 1.5
dark = np.linspace(.05, .6, rh)[:, None, None]
img[HOR:] = refl * (1 - dark) + np.array([28, 17, 11]) * dark
img[HOR:HOR + 2] = img[HOR:HOR + 2] * .7 + 22

v = 1 - .33 * (((X - W / 2) / (W / 1.3)) ** 2 + ((Y - H / 2) / (H / 1.1)) ** 2)
img *= v[..., None]
img += rng.normal(0, 2, img.shape)
cv2.imwrite(sys.argv[1], np.clip(img, 0, 255).astype(np.uint8), [cv2.IMWRITE_JPEG_QUALITY, 90])
