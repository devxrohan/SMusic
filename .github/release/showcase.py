"""Render SMusic release artwork using the checked-in logo and player screenshot."""

from pathlib import Path

from PIL import Image, ImageDraw, ImageFont, ImageOps


def render_showcase(version, output):
    width, height = 1600, 900
    image = Image.new("RGB", (width, height))
    draw = ImageDraw.Draw(image)
    for y in range(height):
        progress = y / (height - 1)
        color = tuple(round(a + (b - a) * progress) for a, b in zip((86, 44, 71), (25, 19, 31)))
        draw.line((0, y, width, y), fill=color)

    logo = Image.open("app/src/main/res/drawable/smusic_logo.png").convert("RGBA")
    logo.thumbnail((138, 138), Image.Resampling.LANCZOS)
    image.paste(logo, (115, 155), logo)
    bold = Path("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf")
    if not bold.exists():
        bold = "arialbd.ttf"
    draw.text((107, 327), "SMusic", font=ImageFont.truetype(str(bold), 120), fill="#fff7fb")
    number, _, beta = version.partition("-beta.")
    draw.text((115, 489), f"v{number}", font=ImageFont.truetype(str(bold), 75), fill="#f3bad8")
    if beta:
        draw.rounded_rectangle((116, 619, 308, 670), 25, fill="#f3bad8")
        draw.text((212, 645), f"BETA {beta}", anchor="mm", font=ImageFont.truetype(str(bold), 24), fill="#351d2e")
    screenshot = Image.open("docs/screenshots/now-playing.jpg").convert("RGB")
    screen = ImageOps.fit(screenshot, (340, 742), centering=(0.5, 0.5))
    mask = Image.new("L", screen.size)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, 339, 741), 32, fill=255)
    draw.rounded_rectangle((1026, 65, 1390, 831), 46, fill="#130e16", outline="#ba8da6", width=2)
    image.paste(screen, (1038, 77), mask)
    image.save(output, optimize=True)
