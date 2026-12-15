"""Update the version label on one of the two original release banners."""

from hashlib import sha256
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont


TEMPLATES = Path(__file__).with_name("templates")
# Existing version bounds (with padding), label font size, and baseline.
LAYOUTS = {
    "single": ((936, 131, 1060, 170), 38, 164),
    "dual": ((1139, 149, 1264, 195), 45, 187),
}
FONTS = (
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "DejaVuSans-Bold.ttf",
    "arialbd.ttf",
)


def font(size):
    for name in FONTS:
        try:
            return ImageFont.truetype(name, size)
        except OSError:
            continue
    raise RuntimeError("No bold font available for the showcase label.")


def choose_layout(tag, releases):
    """Alternate from the last published banner; use a stable choice on first use."""
    for release in releases:
        if release.get("draft") or release["tag_name"] == tag:
            continue
        body = release.get("body") or ""
        for variant in LAYOUTS:
            if f"/release/showcases/{variant}.png)" in body:
                return "dual" if variant == "single" else "single"
    return tuple(LAYOUTS)[sha256(tag.encode()).digest()[0] % len(LAYOUTS)]


def clear_old_label(image, bounds):
    # Interpolate the original gradient between the untouched edges of each row.
    left, top, right, bottom = bounds
    pixels = image.load()
    for y in range(top, bottom):
        start = pixels[left - 1, y]
        end = pixels[right, y]
        for x in range(left, right):
            fraction = (x - left + 1) / (right - left + 1)
            pixels[x, y] = tuple(round(a + (b - a) * fraction) for a, b in zip(start, end))


def render_showcase(version, variant, output):
    with Image.open(TEMPLATES / f"{variant}.png") as original:
        image = original.convert("RGB")
        profile = original.info.get("icc_profile")
    bounds, size, baseline = LAYOUTS[variant]
    clear_old_label(image, bounds)
    draw = ImageDraw.Draw(image)
    stable, _, beta = version.partition("-beta.")
    label = f"v{stable}"
    label_font = font(size)
    x = bounds[0] + 3
    draw.text((x, baseline), label, font=label_font, fill="#0c090b", anchor="ls")
    if beta:
        badge_font = font(round(size * 0.47))
        badge = f"BETA {beta}"
        left = x + round(draw.textlength(label, font=label_font)) + 19
        height = round(size * 0.95)
        top = baseline - round(size * 0.86)
        width = round(draw.textlength(badge, font=badge_font)) + 26
        draw.rounded_rectangle((left, top, left + width, top + height), height // 2, fill="#bb1816")
        draw.text((left + width / 2, top + height / 2), badge, font=badge_font, fill="white", anchor="mm")
    image.save(output, optimize=True, icc_profile=profile)
