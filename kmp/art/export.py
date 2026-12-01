"""Exports the "Ilhas de brinquedo" art (sprites.py) to the PNGs the KorGE app loads.

Usage: python3 kmp/art/export.py   (needs rsvg-convert)
"""
import math, os, subprocess, sys
sys.path.insert(0, os.path.dirname(__file__))
from sprites import *
from sprites_extra import archer, wall, scout, mercenary, monk, catapult, shield_bearer, port, boat, bridge_deck, chest, fish, lighthouse, ruin

OUT = os.path.join(os.path.dirname(__file__), '..', 'resources')
SPRITE_PX = 256
TILE_R = 64          # tile radius in px
SIDE = 0.22          # side band, fraction of radius

# fraction index -> color (0..6 kingdoms, 7 neutral, 8..10 extra kingdoms)
FRACTION_COLORS = [KINGDOMS['verde'], KINGDOMS['vermelho'], KINGDOMS['azul'], KINGDOMS['ciano'], KINGDOMS['amarelo'],
                   KINGDOMS['roxo'], KINGDOMS['laranja'], NEUTRAL, '#e57fb5', '#9b7a55', '#a6cf3f']

def write_png(svg_text, path, w, h):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    subprocess.run(['rsvg-convert', '-w', str(w), '-h', str(h), '-o', path], input=svg_text.encode(), check=True)

def sprite(inner, path):
    write_png(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">{inner}</svg>', path, SPRITE_PX, SPRITE_PX)

def tile_svg(color, top_only=False, white=False):
    r = 50.0
    h = R3 / 2 * r
    t = 0 if top_only else r * SIDE
    W, H = 2 * r, 2 * h + t
    if white:
        P = ' '.join(f'{x:.2f},{y:.2f}' for x, y in [(2*r, h), (1.5*r, 2*h), (0.5*r, 2*h), (0, h), (0.5*r, 0), (1.5*r, 0)])
        body = f'<polygon points="{P}" fill="#ffffff"/>'
    else:
        body = hex_tile(r, h, r, color, t=t, stroke=True)
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W:.3f} {H:.3f}">{body}</svg>', W, H

def main():
    for i, c in enumerate(FRACTION_COLORS):
        svg, W, H = tile_svg(c)
        write_png(svg, f'{OUT}/tiles/hex_{i}.png', 2 * TILE_R, round(2 * TILE_R * H / W))
        sprite(castle(c), f'{OUT}/fe/castle_{i}.png')
        sprite(strong_tower(c), f'{OUT}/fe/strong_tower_{i}.png')
    svg, W, H = tile_svg('#fff', top_only=True, white=True)
    write_png(svg, f'{OUT}/tiles/hex_top_white.png', 2 * TILE_R, round(2 * TILE_R * H / W))
    for i, f in enumerate([peasant, spearman, baron, knight]):
        sprite(f(), f'{OUT}/fe/man{i}.png')
    sprite(tower(), f'{OUT}/fe/tower.png')
    sprite(wall(), f'{OUT}/fe/wall.png')
    sprite(archer(), f'{OUT}/fe/archer.png')
    sprite(scout(), f'{OUT}/fe/scout.png')
    sprite(mercenary(), f'{OUT}/fe/mercenary.png')
    sprite(monk(), f'{OUT}/fe/monk.png')
    sprite(catapult(), f'{OUT}/fe/catapult.png')
    sprite(shield_bearer(), f'{OUT}/fe/shield.png')
    sprite(port(), f'{OUT}/fe/port.png')
    sprite(boat(), f'{OUT}/fe/boat.png')
    sprite(boat(True), f'{OUT}/fe/boat_loaded.png')
    sprite(bridge_deck(), f'{OUT}/fe/bridge.png')
    sprite(chest(), f'{OUT}/fe/chest.png')
    sprite(fish(), f'{OUT}/fe/fish.png')
    sprite(lighthouse(), f'{OUT}/fe/lighthouse.png')
    sprite(ruin(), f'{OUT}/fe/ruin.png')
    for v in (1, 2, 3):
        sprite(farm(v), f'{OUT}/fe/farm{v}.png')
    sprite(pine(), f'{OUT}/fe/pine.png')
    sprite(palm(), f'{OUT}/fe/palm.png')
    sprite(grave(), f'{OUT}/fe/grave.png')
    # water background
    waves = ''.join(f'<path d="M{x} {y} q12 -8 24 0 t24 0" stroke="#ffffff" stroke-opacity=".12" stroke-width="4" fill="none" stroke-linecap="round"/>'
                    for x, y in [(60, 140), (480, 90), (300, 420), (580, 610), (90, 760), (420, 980), (150, 1180), (600, 1220), (330, 300), (50, 520)])
    write_png(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 720 1280"><rect width="720" height="1280" fill="{WATER}"/>{waves}</svg>',
              f'{OUT}/game_background_water.png', 720, 1280)
    coin = ('<circle cx="50" cy="54" r="38" fill="#b8862a"/><circle cx="50" cy="50" r="38" fill="#f2c34a"/><circle cx="50" cy="50" r="29" fill="none" stroke="#d9a62e" stroke-width="4"/>'
            '<path d="M50 30 V70 M58 38 Q50 32 43 37 Q38 43 47 48 L54 51 Q62 56 56 63 Q49 68 41 62" stroke="#8a6214" stroke-width="5.5" fill="none" stroke-linecap="round"/>')
    sprite(coin, f'{OUT}/coin.png')

# ------------------------------------------------------------------ defense badges

DIGITS = {  # stroke paths in a 22x30 box, so badges don't depend on installed fonts
    1: 'M7 8 L12 4 V26',
    2: 'M5 9 Q5 3 11 3 Q17 3 17 9 Q17 14 5 26 H17',
    3: 'M5 4 H16 L10 12 Q17 12 17 19 Q17 26 10.5 26 Q6 26 4 23',
    4: 'M14 26 V3 L4 19 H18',
    5: 'M16 3 H6.5 L5.5 13 Q8 11 11 11 Q17 11 17 18.5 Q17 26 10.5 26 Q6 26 4 23',
}
SHIELD_COLORS = {1: '#4f8fd0', 2: '#2f62a8', 3: '#23407a', 4: '#6a3a8f', 5: '#8f2f3a'}
SHIELD = 'M10 8 H90 V56 Q90 94 50 108 Q10 94 10 56Z'
SHIELD_RIGHT = 'M50 8 H90 V56 Q90 94 50 108Z'

def badge_svg(n, color):
    digit = ''
    if n:
        digit = (f'<g transform="translate(28 28) scale(2)"><path d="{DIGITS[n]}" stroke="#13293d" stroke-opacity=".35" stroke-width="5.5" '
                 f'fill="none" stroke-linecap="round" stroke-linejoin="round" transform="translate(.6 1)"/>'
                 f'<path d="{DIGITS[n]}" stroke="#ffffff" stroke-width="4.6" fill="none" stroke-linecap="round" stroke-linejoin="round"/></g>')
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 116">'
            f'<path d="{SHIELD}" fill="#000" opacity=".25" transform="translate(3 5)"/>'
            f'<path d="{SHIELD}" fill="{color}"/><path d="{SHIELD_RIGHT}" fill="{shade(color, .8)}"/>'
            f'<path d="{SHIELD}" fill="none" stroke="#ffffff" stroke-width="6"/>{digit}</svg>')

def defense_badges():
    for n, c in SHIELD_COLORS.items():
        write_png(badge_svg(n, c), f'{OUT}/ui/defense_{n}.png', 96, 112)
    write_png(badge_svg(0, '#2f62a8'), f'{OUT}/ui/defense_icon.png', 96, 112)

# ------------------------------------------------------------------ attack badges (soldier strength)

ATTACK_COLORS = {1: '#e0a43a', 2: '#e07a2e', 3: '#d1493f', 4: '#8f2f3a'}
SWORD = ('<g transform="rotate(45 50 50)"><rect x="46" y="14" width="8" height="50" rx="2" fill="#eef2f5"/>'
         '<rect x="50" y="14" width="4" height="50" rx="1" fill="#c3ccd5"/><path d="M46 14 L50 6 L54 14Z" fill="#eef2f5"/>'
         '<rect x="34" y="62" width="32" height="7" rx="3" fill="#f2c34a"/><rect x="47" y="69" width="6" height="16" rx="2" fill="#7a5532"/>'
         '<circle cx="50" cy="88" r="5" fill="#f2c34a"/></g>')

def attack_badge_svg(n, color):
    inner = SWORD if n == 0 else (
        f'<g transform="translate(28 20) scale(2)"><path d="{DIGITS[n]}" stroke="#13293d" stroke-opacity=".35" stroke-width="5.5" '
        f'fill="none" stroke-linecap="round" stroke-linejoin="round" transform="translate(.6 1)"/>'
        f'<path d="{DIGITS[n]}" stroke="#ffffff" stroke-width="4.6" fill="none" stroke-linecap="round" stroke-linejoin="round"/></g>')
    gold = '<circle cx="50" cy="50" r="41" fill="none" stroke="#f2c34a" stroke-width="4"/>' if n == 4 else ''
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">'
            f'<circle cx="53" cy="54" r="44" fill="#000" opacity=".25"/>'
            f'<circle cx="50" cy="50" r="44" fill="{color}"/><path d="M50 6 A44 44 0 0 1 50 94Z" fill="{shade(color, .82)}"/>'
            f'<circle cx="50" cy="50" r="44" fill="none" stroke="#ffffff" stroke-width="6"/>{gold}{inner}</svg>')

def attack_badges():
    for n, c in ATTACK_COLORS.items():
        write_png(attack_badge_svg(n, c), f'{OUT}/ui/attack_{n}.png', 96, 96)
    write_png(attack_badge_svg(0, '#d1493f'), f'{OUT}/ui/attack_icon.png', 96, 96)

# ------------------------------------------------------------------ small UI icons

def timer_svg(n):
    # hourglass corner + turns left, for mercenaries
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">'
            f'<circle cx="52" cy="53" r="44" fill="#000" opacity=".25"/><circle cx="50" cy="50" r="44" fill="#f4ede0"/>'
            f'<path d="M50 6 A44 44 0 0 1 50 94Z" fill="#ddd3bf"/><circle cx="50" cy="50" r="44" fill="none" stroke="#5a4632" stroke-width="6"/>'
            f'<g transform="translate(28 20) scale(2)"><path d="{DIGITS[n]}" stroke="#5a4632" stroke-width="4.6" fill="none" stroke-linecap="round" stroke-linejoin="round"/></g></svg>')

UNDO = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">'
        '<path d="M30 38 H62 Q82 38 82 58 Q82 78 62 78 H40" stroke="#ffffff" stroke-width="10" fill="none" stroke-linecap="round" stroke-linejoin="round"/>'
        '<path d="M42 18 L20 38 L42 58Z" fill="#ffffff" stroke="#ffffff" stroke-width="6" stroke-linejoin="round"/></svg>')

# snowflake for winter (top bar)
SNOW = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><g transform="translate(50 50)">'
        + ''.join(f'<g transform="rotate({a})"><path d="M0 -40 V40 M0 -26 L-10 -36 M0 -26 L10 -36 M0 26 L-10 36 M0 26 L10 36" '
                  f'stroke="#2b6a99" stroke-width="13" stroke-linecap="round" fill="none"/></g>' for a in (0, 60, 120))
        + ''.join(f'<g transform="rotate({a})"><path d="M0 -40 V40 M0 -26 L-10 -36 M0 -26 L10 -36 M0 26 L-10 36 M0 26 L10 36" '
                  f'stroke="#ffffff" stroke-width="6.5" stroke-linecap="round" fill="none"/></g>' for a in (0, 60, 120))
        + '</g></svg>')

# summary screen button: three bars of a chart
STATS = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">'
         '<rect x="16" y="52" width="18" height="32" rx="3" fill="#ffffff"/>'
         '<rect x="41" y="30" width="18" height="54" rx="3" fill="#ffffff"/>'
         '<rect x="66" y="16" width="18" height="68" rx="3" fill="#ffffff"/>'
         '<rect x="10" y="86" width="80" height="6" rx="3" fill="#ffffff" opacity=".7"/></svg>')

def ui_icons():
    for n in (1, 2, 3):
        write_png(timer_svg(n), f'{OUT}/ui/timer_{n}.png', 64, 64)
    write_png(UNDO, f'{OUT}/ui/undo.png', 96, 96)
    write_png(SNOW, f'{OUT}/ui/snow.png', 96, 96)
    write_png(STATS, f'{OUT}/ui/stats.png', 96, 96)

if __name__ == '__main__':
    main()
    defense_badges()
    attack_badges()
    ui_icons()
