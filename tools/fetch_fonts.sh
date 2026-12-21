#!/bin/bash
# Downloads the Cyrillic fonts (SIL OFL) from the Google Fonts repository into the app assets.
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=app/src/main/assets/fonts
NAMES="montserrat rubik nunito exo2 oswald russoone jura playfairdisplay merriweather ptserif cormorantgaramond philosopher comfortaa lobster pacifico caveat marckscript badscript neucha amaticsc ruslandisplay poiretone"
TMP=$(mktemp -d)
git clone --depth 1 --filter=blob:none --sparse https://github.com/google/fonts "$TMP"
git -C "$TMP" sparse-checkout set $(for n in $NAMES; do echo "ofl/$n"; done)
mkdir -p "$OUT"
for n in $NAMES; do
  f=$(ls "$TMP/ofl/$n"/*.ttf | grep -vi italic | grep -E 'Regular|\[' | head -1 || true)
  [ -n "$f" ] || f=$(ls "$TMP/ofl/$n"/*.ttf | grep -vi italic | head -1)
  cp "$f" "$OUT/$n.ttf"
  cp "$TMP/ofl/$n/OFL.txt" "$OUT/$n-OFL.txt"
done
python3 - "$OUT" <<'PY'
import sys, glob
from fontTools.ttLib import TTFont
files = glob.glob(sys.argv[1] + "/*.ttf")
bad = [f for f in files if any(ord(ch) not in TTFont(f).getBestCmap() for ch in "АЯаяЖщ")]
print(len(files), "fonts; without Cyrillic:", bad)
sys.exit(1 if bad or len(files) < 20 else 0)
PY
