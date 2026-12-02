#!/bin/bash
# Render each mockup HTML to PNG with headless Chrome.  usage: ./render.sh [name WxH ...]
cd "$(dirname "$0")"
CHROME="/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
[ $# -eq 0 ] && set -- 01-phone-dark 1250x1010 02-themes-access 1640x1050 03-tablet-map 1260x900
while [ $# -ge 2 ]; do
  "$CHROME" --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=1 \
    --window-size=${2/x/,} --screenshot="$PWD/$1.png" "file://$PWD/$1.html" 2>/dev/null | grep -v '^$'
  shift 2
done
