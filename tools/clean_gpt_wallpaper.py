"""Turn the user's ChatGPT home-screen picture into a clean wallpaper: remove baked-in UI, rebuild sky and lake."""
import numpy as np, cv2, sys
im = cv2.imread(sys.argv[1]).astype(np.float32)
H, W = im.shape[:2]
rng = np.random.default_rng(3)
SHORE = 730

# --- Sky above the cards (y < 446): gradient from clean margins, with a few faint stars.
TOP = 446
left = im[:TOP + 20, 4:40].mean(axis=1)          # per-row colour at left margin
right = im[:TOP + 20, W - 40:W - 4].mean(axis=1)  # and right margin
left = cv2.GaussianBlur(left[:, None, :], (1, 0), sigmaX=0.1, sigmaY=8)[:, 0, :] if False else cv2.blur(left[:, None, :], (1, 15))[:, 0, :]
right = cv2.blur(right[:, None, :], (1, 15))[:, 0, :]
t = np.linspace(0, 1, W)[None, :, None]
sky = left[:, None, :] * (1 - t) + right[:, None, :] * t
# Match the seam row to the real picture just below the cards (keeps any horizontal glow).
seam = cv2.blur(im[TOP + 2:TOP + 10].mean(axis=0, keepdims=True), (61, 1))
corr = seam - sky[TOP + 2:TOP + 3]
fade = np.clip(np.arange(TOP + 20) / (TOP + 2), 0, 1)[:, None, None] ** 2
sky = sky + corr * fade
for _ in range(260):
    x, y = rng.integers(0, W), int(rng.random() ** 1.5 * (TOP - 40))
    b = rng.random() ** 3 * 140 + 25
    cv2.circle(sky, (int(x), y), 1 if rng.random() < .15 else 0, (b, b, b * 1.05), -1, cv2.LINE_AA)
sky = cv2.GaussianBlur(sky, (0, 0), .5)
a = np.clip((TOP + 14 - np.arange(TOP + 20)) / 22, 0, 1)[:, None, None]  # feather into the real sky
im[:TOP + 20] = sky * a + im[:TOP + 20] * (1 - a)

# --- Lake: small bits (tooltip, page dots) inpainted; the dock area filled from the lake on both sides.
small = np.zeros((H, W), np.uint8)
cv2.rectangle(small, (474, 728), (586, 778), 255, -1)
cv2.rectangle(small, (790, 902), (880, 932), 255, -1)
im = cv2.inpaint(np.clip(im, 0, 255).astype(np.uint8), small, 6, cv2.INPAINT_TELEA).astype(np.float32)
x0, x1, y0, y1 = 420, 1252, 776, 908
L = im[y0:y1, x0 - 10:x0 - 2].mean(axis=1); R = im[y0:y1, x1 + 2:x1 + 10].mean(axis=1)
L = cv2.blur(L[:, None, :], (1, 9))[:, 0]; R = cv2.blur(R[:, None, :], (1, 9))[:, 0]
tt = np.linspace(0, 1, x1 - x0)[None, :, None]
fill = L[:, None, :] * (1 - tt) + R[:, None, :] * tt
# Carry each column's light streak (from just above the dock) down, fading.
col = cv2.blur(im[y0 - 10:y0 - 2, x0:x1].mean(axis=0, keepdims=True), (3, 1))[0]
base_top = fill[0]
dy = np.arange(y1 - y0)[:, None, None]
streak = np.clip(col - base_top, 0, None)[None] * np.exp(-dy / 70.0)
streak *= (0.75 + 0.25 * np.sin(dy * 0.9 + np.arange(x1 - x0)[None, :, None] * 0.05))
fill = fill + streak
fill += (np.sin(dy * 0.55 + np.arange(x1 - x0)[None, :, None] * 0.013 * 7) * 0.7)
m = np.zeros((H, W), np.float32); m[y0:y1, x0:x1] = 1
m = cv2.GaussianBlur(m, (0, 0), 4)
patch = im.copy(); patch[y0:y1, x0:x1] = fill
im = patch * m[..., None] + im * (1 - m[..., None])
im += rng.normal(0, 1.5, im.shape)

big = cv2.resize(np.clip(im, 0, 255).astype(np.uint8), (1920, 1080), interpolation=cv2.INTER_LANCZOS4)
soft = cv2.GaussianBlur(big, (0, 0), 1.2)
big = cv2.addWeighted(big, 1.35, soft, -.35, 0)
cv2.imwrite(sys.argv[2], big, [cv2.IMWRITE_JPEG_QUALITY, 92])
