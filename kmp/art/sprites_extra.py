"""New pieces proposed for Antiyoy, drawn in the same "toy islands" style as sprites.py.

Same rules: 100x100 viewBox, feet at y=90, light from the top left (left half lighter),
an elliptical ground shadow, strength pips under units.
"""
from sprites import shade, shadow, pips, body, head, SKIN, SKIN_D, WATER, NEUTRAL, KINGDOMS


# ------------------------------------------------------------------ units

def archer():
    return (shadow(17) +
        # quiver on the back
        '<rect x="56" y="44" width="8" height="22" rx="3" fill="#7a4f2a" transform="rotate(14 60 55)"/>'
        '<path d="M58 40 l3 -6 M61 41 l4 -5 M64 42 l5 -4" stroke="#e8e2d0" stroke-width="2" stroke-linecap="round"/>'
        + body('#6f7a3a', legs='#4a4430') + head(42) +
        # hood
        '<path d="M39 44 Q38 28 50 27 Q62 28 61 44 Q56 36 50 36 Q44 36 39 44Z" fill="#55602c"/>'
        '<path d="M50 27 Q62 28 61 44 Q56 36 50 36Z" fill="#434c22"/>'
        # bow held on the left
        '<path d="M30 34 Q16 58 30 82" stroke="#8a6338" stroke-width="3.2" fill="none" stroke-linecap="round"/>'
        '<line x1="30" y1="34" x2="30" y2="82" stroke="#e8e2d0" stroke-width="1"/>'
        '<circle cx="33" cy="60" r="4" fill="' + SKIN + '"/>'
        + pips(1))


def scout():
    return (shadow(16) +
        body('#c9a66b', legs='#5a4a36') + head(42) +
        # scarf
        '<path d="M41 50 Q50 54 59 50 L60 54 Q50 58 40 54Z" fill="#d1493f"/><path d="M57 52 L64 64 L60 65 L55 54Z" fill="#b13a32"/>'
        # cap with feather
        '<path d="M40 37 Q41 28 50 28 Q59 28 60 37Z" fill="#3f6b5a"/><path d="M50 28 Q59 28 60 37 H50Z" fill="#30544a"/>'
        '<rect x="38" y="35" width="24" height="3" rx="1.5" fill="#2a473e"/>'
        '<path d="M58 30 Q70 20 74 24 Q66 26 60 34Z" fill="#f2c34a"/>'
        # spyglass
        '<rect x="62" y="54" width="14" height="5" rx="2" fill="#b8862a" transform="rotate(-25 62 56)"/>'
        '<circle cx="62" cy="60" r="4" fill="' + SKIN + '"/>'
        + pips(1))


def engineer():
    return (shadow(17) +
        body('#4b6a8a', legs='#3a3a3a') +
        # apron
        '<path d="M42 54 H58 L60 78 H40Z" fill="#b8743a"/><path d="M50 54 H58 L60 78 H50Z" fill="#9a5f2e"/>'
        '<rect x="45" y="62" width="10" height="6" rx="1" fill="#8a5428"/>'
        + head(42) +
        # hard cap
        '<path d="M39 39 Q40 28 50 27 Q60 28 61 39Z" fill="#f2c34a"/><path d="M50 27 Q60 28 61 39 H50Z" fill="#d9a62e"/>'
        '<rect x="37" y="37" width="26" height="3.4" rx="1.5" fill="#c9952a"/>'
        # hammer
        '<line x1="68" y1="44" x2="68" y2="66" stroke="#8a6338" stroke-width="3" stroke-linecap="round"/>'
        '<rect x="62" y="40" width="13" height="7" rx="1.5" fill="#9aa1a8"/><rect x="68.5" y="40" width="6.5" height="7" rx="1.5" fill="#7d858d"/>'
        '<circle cx="66" cy="62" r="4" fill="' + SKIN + '"/>'
        # rolled plan under the other arm
        '<rect x="30" y="52" width="7" height="20" rx="3.5" fill="#6b98c9" transform="rotate(-12 33 62)"/><path d="M31 57 h5 M31 61 h5 M31 65 h5" stroke="#e9eef2" stroke-width="1" transform="rotate(-12 33 62)"/>')


def mercenary():
    return (shadow(19) +
        body('#4a3f36', legs='#2f2a26', boots='#1f1b18') +
        '<rect x="38" y="64" width="24" height="4" fill="#8a6338"/><circle cx="58" cy="70" r="3.6" fill="#f2c34a"/>'
        + head(41) +
        # bandana and eye patch
        '<path d="M40 37 Q41 30 50 30 Q59 30 60 37 Z" fill="#b13a32"/><path d="M50 30 Q59 30 60 37 H50Z" fill="#8e2e28"/>'
        '<path d="M59 35 L66 40 L62 42Z" fill="#b13a32"/>'
        '<rect x="44" y="40" width="5" height="3.6" rx="1.4" fill="#1f1b18"/><line x1="42" y1="38" x2="58" y2="42" stroke="#1f1b18" stroke-width="1"/>'
        # two-handed axe over the shoulder
        '<line x1="30" y1="76" x2="68" y2="26" stroke="#7a5532" stroke-width="3.4" stroke-linecap="round"/>'
        '<path d="M62 22 Q76 18 78 32 Q70 30 66 34Z" fill="#c9d1d8"/><path d="M70 24 Q76 20 78 32 Q74 31 71 31Z" fill="#9aa3ab"/>'
        '<circle cx="36" cy="68" r="4" fill="' + SKIN + '"/><circle cx="58" cy="44" r="0"/>'
        + pips(3))


def monk():
    robe = '#8a6a4a'
    return (shadow(17) +
        # long robe down to the feet
        f'<path d="M37 52 Q50 45 63 52 L67 88 Q50 91 33 88Z" fill="{robe}"/><path d="M50 48 Q58 49 63 52 L67 88 Q58 90 50 90Z" fill="{shade(robe, .8)}"/>'
        '<path d="M38 66 Q50 70 62 66" stroke="#e2c98f" stroke-width="2.2" fill="none"/><path d="M47 67 L45 78 M49 68 L49 79" stroke="#e2c98f" stroke-width="1.6"/>'
        + head(41) +
        # hood down on the shoulders, tonsure
        f'<path d="M37 53 Q50 60 63 53 Q61 49 50 50 Q39 49 37 53Z" fill="{shade(robe, .7)}"/>'
        '<path d="M42 36 Q50 30 58 36" stroke="#6b4a2a" stroke-width="3" fill="none" stroke-linecap="round"/>'
        # staff with a glowing lantern
        '<line x1="69" y1="28" x2="69" y2="89" stroke="#7a5532" stroke-width="3" stroke-linecap="round"/>'
        '<circle cx="69" cy="26" r="9" fill="#f6dc7a" opacity=".35"/><rect x="65" y="21" width="8" height="10" rx="2" fill="#f2c34a"/><rect x="65" y="21" width="8" height="3" rx="1" fill="#8a6214"/>'
        '<circle cx="66" cy="60" r="4" fill="' + SKIN + '"/>')



def shield_bearer():
    """Holds a tall pavise in front of him: it covers his hex and the neighbours against catapults."""
    wood, wood_d = '#b88a52', '#8f6638'
    return (shadow(19) +
        body('#5d6f84', legs='#3f4652') + head(40) +
        # round iron helmet
        '<path d="M40 38 Q40 28 50 28 Q60 28 60 38Z" fill="#9aa5af"/><path d="M50 28 Q60 28 60 38 H50Z" fill="#7d8893"/>'
        '<rect x="38" y="36" width="24" height="3" rx="1.5" fill="#6b7581"/>'
        # tall pavise on his right (viewer's right), planted on the ground
        f'<path d="M56 46 Q66 42 76 46 V82 Q66 90 56 82Z" fill="{wood}"/>'
        f'<path d="M66 44 Q71 44 76 46 V82 Q71 86 66 87Z" fill="{wood_d}"/>'
        '<path d="M56 46 Q66 42 76 46 V82 Q66 90 56 82Z" fill="none" stroke="#6b4a26" stroke-width="2"/>'
        # painted band and boss
        '<path d="M56 60 H76 V68 H56Z" fill="#e8e2d0" opacity=".9"/>'
        '<circle cx="66" cy="64" r="3.4" fill="#9aa5af" stroke="#6b7581" stroke-width="1"/>'
        '<circle cx="57" cy="62" r="4" fill="' + SKIN + '"/>'
        + pips(1))


def catapult():
    """Wooden siege engine: low frame on wheels, a throwing arm cocked back with a stone in its cup. No pips: strength 0."""
    wood, wood_d = '#a8743f', '#7d5228'
    wheel = lambda x: (f'<circle cx="{x}" cy="81" r="8" fill="#5e3f22"/><circle cx="{x}" cy="81" r="5.2" fill="{wood}"/>'
                       f'<path d="M{x - 5} 81 H{x + 5} M{x} 76 V86" stroke="#5e3f22" stroke-width="1.6"/><circle cx="{x}" cy="81" r="1.8" fill="#3e2a16"/>')
    return (shadow(28) +
        # base frame
        f'<rect x="20" y="68" width="60" height="9" rx="2" fill="{wood}"/><rect x="58" y="68" width="22" height="9" rx="2" fill="{wood_d}"/>'
        # A-frame uprights and the axle
        f'<path d="M40 70 L50 44 L60 70" stroke="{wood_d}" stroke-width="5" fill="none" stroke-linejoin="round"/>'
        f'<path d="M36 70 L46 44" stroke="{wood}" stroke-width="5" stroke-linecap="round"/>'
        '<circle cx="48" cy="45" r="3.4" fill="#5e3f22"/>'
        # throwing arm, cocked back towards the lower left, with the cup and a stone
        f'<path d="M48 45 L76 32" stroke="{wood}" stroke-width="4.2" stroke-linecap="round"/>'
        f'<path d="M48 45 L28 58" stroke="{wood_d}" stroke-width="4.2" stroke-linecap="round"/>'
        '<path d="M70 27 Q77 36 84 30" stroke="#5e3f22" stroke-width="3" fill="none" stroke-linecap="round"/>'
        '<circle cx="77" cy="27" r="6" fill="#9aa0a6"/><path d="M77 21 A6 6 0 0 1 77 33Z" fill="#7d838a"/><circle cx="75" cy="25" r="1.6" fill="#c3c8cd"/>'
        # rope and counterweight crate
        '<path d="M28 58 V64" stroke="#d8c08a" stroke-width="1.6"/>'
        f'<rect x="22" y="58" width="12" height="10" rx="1.5" fill="{wood_d}"/><path d="M22 63 H34" stroke="#5e3f22" stroke-width="1"/>'
        + wheel(30) + wheel(70))


# ------------------------------------------------------------------ buildings

def wall():
    s, sd = '#d2c8b4', '#a99d86'
    out = shadow(34)
    out += f'<rect x="16" y="58" width="68" height="30" fill="{s}"/><rect x="66" y="58" width="18" height="30" fill="{sd}"/>'
    for x in (16, 30, 44, 58, 72):
        out += f'<rect x="{x}" y="50" width="9" height="9" fill="{s if x < 66 else sd}"/>'
    out += ('<path d="M16 68 H84 M16 78 H84 M28 58 V68 M46 58 V68 M64 58 V68 M37 68 V78 M55 68 V78 M73 68 V78 M28 78 V88 M46 78 V88 M64 78 V88"'
            ' stroke="#b9ae98" stroke-width="1.2"/>')
    return out


def market(flag='#e0594f'):
    return (shadow(32) +
        # counter
        '<rect x="22" y="62" width="56" height="26" fill="#a77a45"/><rect x="58" y="62" width="20" height="26" fill="#8a6338"/>'
        '<rect x="20" y="60" width="60" height="5" fill="#c8955a"/>'
        # poles
        '<rect x="23" y="34" width="3" height="28" fill="#7a5532"/><rect x="74" y="34" width="3" height="28" fill="#5e4026"/>'
        # striped awning
        + ''.join(f'<path d="M{18 + i * 8} 32 h8 l-1 12 q-3 4 -6 0Z" fill="{flag if i % 2 == 0 else "#f4ede0"}"/>' for i in range(8)) +
        '<rect x="18" y="28" width="64" height="5" fill="' + shade(flag, .8) + '"/>'
        # goods: apples, sacks, bread
        '<circle cx="31" cy="57" r="4" fill="#d1493f"/><circle cx="38" cy="57" r="4" fill="#e0594f"/><circle cx="34.5" cy="52" r="4" fill="#d1493f"/>'
        '<path d="M46 60 Q45 48 51 48 Q57 48 56 60Z" fill="#e3d2a4"/><path d="M51 48 Q57 48 56 60 H51Z" fill="#c9b689"/>'
        '<ellipse cx="66" cy="57" rx="7" ry="3.6" fill="#d9a35a"/><path d="M61 56 l2 -2 M65 56 l2 -2 M69 56 l2 -2" stroke="#a0703f" stroke-width="1.2"/>')


def barracks(flag='#69bd4f'):
    wood, woodd = '#b98a55', '#946a3e'
    return (shadow(36) +
        f'<rect x="14" y="54" width="72" height="34" fill="{wood}"/><rect x="66" y="54" width="20" height="34" fill="{woodd}"/>'
        '<path d="M14 64 H86 M14 74 H86" stroke="#8a6338" stroke-width="1.2"/>'
        '<path d="M10 56 L50 34 L90 56Z" fill="#6f4a2a"/><path d="M50 34 L90 56 H50Z" fill="#5a3b20"/>'
        '<path d="M44 88 V72 H56 V88Z" fill="#4a3220"/>'
        '<rect x="22" y="66" width="10" height="8" fill="#5a86b5"/><rect x="68" y="66" width="10" height="8" fill="#476d95"/>'
        # flag pole with owner color
        f'<line x1="50" y1="34" x2="50" y2="12" stroke="#5a4632" stroke-width="1.8"/><path d="M50.9 12.5 L66 16 L50.9 20Z" fill="{flag}"/><path d="M50.9 16.4 L66 16 L50.9 20Z" fill="{shade(flag, .8)}"/>'
        # spear rack
        '<path d="M88 88 L84 58 M92 88 L90 56" stroke="#7a5532" stroke-width="2" stroke-linecap="round"/>'
        '<path d="M84 58 l-1.6 -5 l3.2 0Z M90 56 l-1.6 -5 l3.2 0Z" fill="#c9d1d8"/>')


def lighthouse():
    return (shadow(18) +
        # rock base
        '<path d="M28 90 Q30 78 42 78 H58 Q70 78 72 90Z" fill="#8f8a80"/><path d="M50 78 H58 Q70 78 72 90 H50Z" fill="#76716a"/>'
        # striped tapered tower
        '<path d="M40 80 L44 28 H56 L60 80Z" fill="#f4ede0"/><path d="M50 28 H56 L60 80 H50Z" fill="#d8d0c0"/>'
        '<path d="M41.3 64 L42.4 50 H57.6 L58.7 64Z" fill="#d1493f"/><path d="M50 50 H57.6 L58.7 64 H50Z" fill="#a93a32"/>'
        '<path d="M43.2 40 L43.8 32 H56.2 L56.8 40Z" fill="#d1493f"/>'
        # lamp room and roof
        '<rect x="42" y="16" width="16" height="12" fill="#3a3f45"/><rect x="44" y="18" width="12" height="8" fill="#f6dc7a"/>'
        '<circle cx="50" cy="22" r="14" fill="#f6dc7a" opacity=".25"/>'
        '<path d="M40 16 L50 6 L60 16Z" fill="#d1493f"/><path d="M50 6 L60 16 H50Z" fill="#a93a32"/>'
        '<rect x="47" y="70" width="6" height="10" rx="3" fill="#5a4632"/>')


def bridge():
    return (
        # a strip of water under the bridge
        f'<path d="M6 80 Q50 66 94 80 Q50 96 6 80Z" fill="{WATER}"/><path d="M20 80 q6 -3 12 0 M58 82 q6 -3 12 0" stroke="#fff" stroke-opacity=".3" stroke-width="1.6" fill="none"/>'
        '<ellipse cx="50" cy="88" rx="38" ry="5" fill="#000" opacity=".18"/>'
        # arched deck
        '<path d="M10 74 Q50 44 90 74 L90 80 Q50 52 10 80Z" fill="#a77a45"/>'
        '<path d="M50 59 Q72 62 90 74 L90 80 Q72 66 50 62Z" fill="#8a6338"/>'
        + ''.join(f'<line x1="{x}" y1="{74 - 30 * (1 - ((x - 50) / 40) ** 2):.1f}" x2="{x}" y2="{80 - 28 * (1 - ((x - 50) / 40) ** 2):.1f}" stroke="#6f4a2a" stroke-width="1.2"/>' for x in range(18, 90, 8)) +
        # railings
        '<path d="M10 68 Q50 38 90 68" stroke="#7a5532" stroke-width="2.4" fill="none"/>'
        + ''.join(f'<line x1="{x}" y1="{68 - 30 * (1 - ((x - 50) / 40) ** 2):.1f}" x2="{x}" y2="{74 - 30 * (1 - ((x - 50) / 40) ** 2):.1f}" stroke="#7a5532" stroke-width="2"/>' for x in (14, 30, 50, 70, 86)))


# ------------------------------------------------------------------ terrain

def mountain():
    return (shadow(38) +
        '<path d="M8 88 L36 30 L64 88Z" fill="#8f949b"/><path d="M36 30 L64 88 H36Z" fill="#6f747b"/>'
        '<path d="M36 30 L28 47 L33 44 L37 49 L42 43 Z" fill="#f4f6f8"/>'
        '<path d="M38 88 L66 16 L94 88Z" fill="#a1a6ad"/><path d="M66 16 L94 88 H66Z" fill="#7d828a"/>'
        '<path d="M66 16 L56 40 L62 36 L67 42 L73 35 L76 40 Z" fill="#ffffff"/><path d="M66 16 L76 40 L73 35 L70 38 Z" fill="#dfe4ea"/>'
        '<path d="M14 88 q4 -6 8 0 M80 88 q4 -5 8 0" stroke="#5f9a49" stroke-width="2" fill="none" stroke-linecap="round"/>')


def river():
    # drawn over a neutral tile: a band of water crossing the hex
    return (f'<path d="M0 62 Q22 50 40 60 T80 56 T100 50 L100 64 Q86 68 78 70 T40 74 T0 76Z" fill="{WATER}"/>'
            f'<path d="M0 62 Q22 50 40 60 T80 56 T100 50" stroke="{shade(WATER, 1.5)}" stroke-width="2" fill="none" opacity=".7"/>'
            '<path d="M16 66 q5 -3 10 0 M52 66 q5 -3 10 0 M80 60 q5 -3 10 0" stroke="#fff" stroke-opacity=".35" stroke-width="1.6" fill="none" stroke-linecap="round"/>'
            '<path d="M8 58 l1.5 -5 l1.5 5 M88 74 l1.5 -4 l1.5 4 M30 80 l1.5 -4 l1.5 4" stroke="#5f9a49" stroke-width="1.6" fill="none"/>')


def ruin():
    s, sd = '#bdb6a6', '#958e7f'
    return (shadow(32) +
        # broken wall pieces
        f'<path d="M18 88 V58 L24 54 L28 62 L32 56 V88Z" fill="{s}"/><path d="M28 62 L32 56 V88 H28Z" fill="{sd}"/>'
        f'<path d="M58 88 V48 L64 44 L68 52 L74 46 V88Z" fill="{s}"/><path d="M68 52 L74 46 V88 H68Z" fill="{sd}"/>'
        '<path d="M58 70 H74 M18 72 H32" stroke="#a39c8c" stroke-width="1.2"/>'
        # toppled column and rubble
        f'<rect x="34" y="78" width="22" height="8" rx="3" fill="{s}"/><rect x="34" y="82" width="22" height="4" rx="2" fill="{sd}"/>'
        '<ellipse cx="38" cy="78" rx="3" ry="4" fill="#d6d0c2"/>'
        '<path d="M42 88 l3 -4 l4 1 l1 3Z M78 88 l2 -3 l3 1 l1 2Z" fill="#a39c8c"/>'
        # moss and a sparkle of treasure
        '<path d="M18 60 q3 -2 6 0 M58 50 q3 -2 6 0" stroke="#6aa64f" stroke-width="2.2" fill="none" stroke-linecap="round"/>'
        '<circle cx="47" cy="74" r="3.4" fill="#f2c34a"/><circle cx="52" cy="75" r="3" fill="#d9a62e"/>'
        '<path d="M49 64 v6 M46 67 h6" stroke="#fff3c4" stroke-width="1.6" stroke-linecap="round"/>')


# ------------------------------------------------------------------ archipelago

def port():
    """A wooden pier on stilts with a crate and a mooring post: boats dock next to it."""
    wood, wood_d = '#b98a55', '#8a6338'
    return (shadow(34) +
        # water lapping under the pier
        f'<path d="M10 84 Q50 74 90 84 Q50 94 10 84Z" fill="{WATER}"/>'
        '<path d="M22 84 q5 -3 10 0 M62 86 q5 -3 10 0" stroke="#fff" stroke-opacity=".35" stroke-width="1.5" fill="none" stroke-linecap="round"/>'
        # stilts
        + ''.join(f'<rect x="{x}" y="66" width="4" height="20" fill="#5e3f22"/>' for x in (18, 38, 58, 78)) +
        # deck planks
        f'<path d="M12 60 H88 L84 68 H16Z" fill="{wood}"/><path d="M50 60 H88 L84 68 H50Z" fill="{wood_d}"/>'
        + ''.join(f'<line x1="{x}" y1="60" x2="{x - 1}" y2="68" stroke="#6f4a2a" stroke-width="1"/>' for x in range(22, 88, 9)) +
        # crate and barrel
        '<rect x="20" y="46" width="15" height="14" fill="#c99a5f"/><path d="M20 46 L35 60 M35 46 L20 60" stroke="#8a6338" stroke-width="1.4"/>'
        '<rect x="20" y="46" width="15" height="14" fill="none" stroke="#8a6338" stroke-width="1.6"/>'
        '<rect x="40" y="48" width="11" height="12" rx="3" fill="#9a6a3a"/><path d="M40 52 H51 M40 56 H51" stroke="#5e3f22" stroke-width="1.3"/>'
        # crane: post, beam, rope and hook
        '<rect x="66" y="22" width="4.5" height="38" fill="#7a5532"/><path d="M68 24 L86 30" stroke="#7a5532" stroke-width="3.4" stroke-linecap="round"/>'
        '<path d="M84 30 V44" stroke="#d8c08a" stroke-width="1.4"/><path d="M84 44 q-3 4 0 5 q3 0 2 -3" stroke="#5f656b" stroke-width="1.6" fill="none"/>'
        # mooring post with rope
        '<rect x="54" y="52" width="5" height="9" rx="1.5" fill="#5e3f22"/><path d="M54 55 q3 2 5 0" stroke="#d8c08a" stroke-width="1.4" fill="none"/>')


def boat(loaded=False):
    """A rowing boat with a little sail. Loaded: a passenger stands in it (his strength shows on the badge)."""
    hull, hull_d = '#a8743f', '#7d5228'
    out = (shadow(30) +
        f'<path d="M8 88 Q50 80 92 88" stroke="{WATER}" stroke-width="6" fill="none" stroke-linecap="round"/>'
        # sail and mast
        '<rect x="62" y="20" width="3" height="50" fill="#5e3f22"/>'
        '<path d="M65.5 22 Q84 40 66 62Z" fill="#f4ede0"/><path d="M65.5 42 Q76 52 66 62Z" fill="#d8d0c0"/>'
        '<path d="M65 20 l8 3 l-8 3Z" fill="#d1493f"/>')
    if loaded:
        # a small passenger: tunic, head and a raised spear
        out += ('<rect x="33" y="50" width="16" height="18" rx="5" fill="#6f9fd8"/><rect x="41" y="50" width="8" height="18" rx="4" fill="#5a86b5"/>'
                f'<circle cx="41" cy="44" r="7" fill="{SKIN}"/><path d="M41 37 A7 7 0 0 1 48 44 H41Z" fill="{SKIN_D}"/>'
                '<path d="M34 41 Q41 33 48 41Z" fill="#5a4632"/>'
                '<path d="M28 72 L28 34" stroke="#7a5532" stroke-width="2.2" stroke-linecap="round"/><path d="M28 34 l-2.5 -6 l5 0Z" fill="#c9d1d8"/>')
    out += (
        # hull
        f'<path d="M10 66 H90 Q84 86 70 86 H30 Q16 86 10 66Z" fill="{hull}"/>'
        f'<path d="M50 66 H90 Q84 86 70 86 H50Z" fill="{hull_d}"/>'
        '<path d="M14 72 H86" stroke="#5e3f22" stroke-width="1.4"/><path d="M10 66 H90" stroke="#c99a5f" stroke-width="2.4" stroke-linecap="round"/>'
        # oar
        '<path d="M20 70 L8 82" stroke="#5e3f22" stroke-width="2.4" stroke-linecap="round"/><ellipse cx="7" cy="83" rx="3" ry="1.8" fill="#5e3f22" transform="rotate(-45 7 83)"/>')
    return out


def bridge_deck():
    """Planks laid over a shallow: drawn on top of the owner's tile, so the color still shows."""
    wood, wood_d = '#b98a55', '#8a6338'
    out = '<ellipse cx="50" cy="82" rx="40" ry="5" fill="#000" opacity=".16"/>'
    out += f'<path d="M8 62 H92 L88 82 H12Z" fill="{wood}"/><path d="M50 62 H92 L88 82 H50Z" fill="{wood_d}"/>'
    out += ''.join(f'<line x1="{x}" y1="62" x2="{x - 1.5}" y2="82" stroke="#6f4a2a" stroke-width="1.3"/>' for x in range(16, 92, 8))
    # rope railings on posts
    out += ''.join(f'<rect x="{x}" y="52" width="3" height="12" fill="#5e3f22"/>' for x in (10, 30, 50, 70, 88))
    out += '<path d="M11 54 Q21 58 31 54 Q41 58 51 54 Q61 58 71 54 Q81 58 89 54" stroke="#d8c08a" stroke-width="1.6" fill="none"/>'
    return out


def chest():
    """Treasure chest, lid open, gold spilling: whoever takes the hex gets the gold."""
    return (shadow(26) +
        '<rect x="24" y="58" width="52" height="30" rx="3" fill="#9a6a3a"/><rect x="50" y="58" width="26" height="30" rx="3" fill="#7d5228"/>'
        '<path d="M24 68 H76 M24 80 H76" stroke="#d9a62e" stroke-width="2.4"/>'
        # open lid
        '<path d="M24 58 L28 36 H72 L76 58Z" fill="#a8743f"/><path d="M50 36 H72 L76 58 H50Z" fill="#8a6338"/>'
        '<path d="M28 36 Q50 26 72 36" stroke="#d9a62e" stroke-width="2.4" fill="none"/>'
        # heap of coins
        '<ellipse cx="50" cy="58" rx="24" ry="7" fill="#d9a62e"/><ellipse cx="46" cy="56" rx="18" ry="5" fill="#f2c34a"/>'
        '<circle cx="38" cy="54" r="4" fill="#f2c34a" stroke="#b98a1e" stroke-width="1"/><circle cx="58" cy="53" r="4" fill="#f2c34a" stroke="#b98a1e" stroke-width="1"/>'
        '<circle cx="48" cy="50" r="4" fill="#ffd970" stroke="#b98a1e" stroke-width="1"/>'
        # lock and sparkle
        '<rect x="46" y="64" width="8" height="9" rx="1.5" fill="#d9a62e"/><circle cx="50" cy="68" r="1.4" fill="#5e3f22"/>'
        '<path d="M70 28 v10 M65 33 h10" stroke="#fff3c4" stroke-width="2" stroke-linecap="round"/>')


def fish():
    """A fish leaping out of a ripple: this coast feeds a port's kingdom."""
    return (f'<ellipse cx="50" cy="80" rx="30" ry="7" fill="{WATER}"/>'
            '<path d="M30 80 q10 -5 20 0 q10 5 20 0" stroke="#fff" stroke-opacity=".5" stroke-width="2" fill="none"/>'
            '<path d="M30 70 Q48 34 72 46 Q60 66 30 70Z" fill="#6fb0d8"/><path d="M30 70 Q60 66 72 46 Q62 62 34 66Z" fill="#4d8db8"/>'
            '<path d="M72 46 L86 36 L82 54Z" fill="#4d8db8"/><circle cx="40" cy="60" r="2.6" fill="#1f2a33"/><circle cx="39.3" cy="59.3" r=".9" fill="#fff"/>'
            '<path d="M50 50 q4 6 2 12" stroke="#3d7398" stroke-width="1.6" fill="none"/>'
            '<circle cx="24" cy="58" r="2.4" fill="#fff" opacity=".7"/><circle cx="20" cy="50" r="1.6" fill="#fff" opacity=".6"/>')


EXTRA_SPRITES = {
    'archer': archer, 'scout': scout, 'engineer': engineer, 'mercenary': mercenary, 'monk': monk,
    'wall': wall, 'market': market, 'barracks': barracks, 'lighthouse': lighthouse, 'bridge': bridge,
    'mountain': mountain, 'river': river, 'ruin': ruin,
    'port': port, 'boat': boat, 'bridge_deck': bridge_deck, 'chest': chest, 'fish': fish,
}
