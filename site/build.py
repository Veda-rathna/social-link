"""Makes the public pages that Google asks for before everyone may sign in. The app itself does not link to them.
Usage: pip install markdown==3.10 && python3 site/build.py <output folder>"""
import pathlib, shutil, sys
import markdown

here = pathlib.Path(__file__).parent; root = here.parent
out = pathlib.Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)

def page(name, title, about, body):
    (out / name).write_text(f'''<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>{title}</title><meta name="description" content="{about}"><link rel="icon" href="icon.png"><link rel="stylesheet" href="style.css"></head><body>
<header><a class="name" href="./">Social Link</a><nav><a href="privacy.html">Privacy policy</a><a href="terms.html">Terms of use</a></nav></header>
{body}
<footer><a href="https://github.com/Veda-rathna/social-link">Social Link on GitHub</a><a href="privacy.html">Privacy policy</a><a href="terms.html">Terms of use</a></footer>
</body></html>
''', encoding='utf-8')

def text(file):
    html = markdown.markdown(file.read_text(encoding='utf-8'), extensions=['tables'])
    return '<main class="text">' + html.replace('<table>', '<div class="wide"><table>').replace('</table>', '</table></div>') + '</main>'

page('index.html', 'Social Link: remember who to call', 'A personal contact app for Android, Windows, Linux, Mac and iPhone.', (here / 'index.html').read_text(encoding='utf-8'))
page('privacy.html', 'Privacy policy of Social Link', 'What Social Link keeps, and where.', text(root / 'PRIVACY.md'))
page('terms.html', 'Terms of use of Social Link', 'The terms for using Social Link.', text(here / 'terms.md'))
for f in [*here.glob('*.webp'), here / 'style.css', root / 'shared/src/commonMain/composeResources/font/gabarito.ttf']: shutil.copy(f, out)
shutil.copy(root / 'packaging/icons/linux.png', out / 'icon.png')
