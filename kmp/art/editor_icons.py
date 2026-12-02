"""Icons of the map editor's terrain tools (water, shallow, eraser), exported to resources/ui."""
import subprocess

OUT = '../resources/ui'
HEX = 'M50 8 L88 30 L88 70 L50 92 L12 70 L12 30Z'


def svg(body):
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" width="128" height="128">{body}</svg>'


def waves(color, opacity):
    return ''.join(f'<path d="M24 {y} q6.5 -6 13 0 t13 0 t13 0 t13 0" stroke="{color}" stroke-opacity="{opacity}" stroke-width="3.4" fill="none" stroke-linecap="round"/>'
                   for y in (38, 52, 66))


ICONS = {
    'water': f'<path d="{HEX}" fill="#245f96" stroke="#163f66" stroke-width="3"/>' + waves('#9fd0f0', .75),
    'shallow': f'<path d="{HEX}" fill="#9cd9e8" stroke="#5fa9c0" stroke-width="3"/>' + waves('#ffffff', .8),
    'eraser': ('<g transform="rotate(-35 50 50)">'
               '<rect x="22" y="36" width="56" height="30" rx="6" fill="#f08a9a"/>'
               '<rect x="22" y="36" width="22" height="30" rx="6" fill="#e9eef2"/>'
               '<rect x="38" y="36" width="6" height="30" fill="#e9eef2"/>'
               '<rect x="22" y="36" width="56" height="30" rx="6" fill="none" stroke="#5a3340" stroke-width="3"/></g>'
               '<path d="M18 84 H82" stroke="#ffffff" stroke-opacity=".6" stroke-width="3" stroke-linecap="round" stroke-dasharray="2 7"/>'),
}

if __name__ == '__main__':
    for name, body in ICONS.items():
        subprocess.run(['rsvg-convert', '-o', f'{OUT}/{name}.png'], input=svg(body).encode(), check=True)
        print(name)
