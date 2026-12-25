#!/usr/bin/env bash
# بيحوّل مدخلات GitHub Actions لإعدادات البناء.
# بيطلع ملف build-inputs.txt فيه وسائط -P جاهزة لـ gradle.
set -euo pipefail

APP_NAME="${APP_NAME:-تطبيقي}"
START_URL="${START_URL:-}"
HTML_FILE="${HTML_FILE:-}"
ICON_FILE="${ICON_FILE:-}"
THEME_COLOR="${THEME_COLOR:-#1565C0}"
SPLASH_COLOR="${SPLASH_COLOR:-}"
INTERNAL_HOSTS="${INTERNAL_HOSTS:-}"
VERSION_NAME="${VERSION_NAME:-1.0}"
APP_ID="${APP_ID:-com.webtoapk.app}"
VERSION_CODE="${VERSION_CODE:-1}"
ENABLE_EXTERNAL="${ENABLE_EXTERNAL:-true}"
ENABLE_DOWNLOADS="${ENABLE_DOWNLOADS:-true}"
ENABLE_FILE_CHOOSER="${ENABLE_FILE_CHOOSER:-true}"
ENABLE_SHARE="${ENABLE_SHARE:-true}"
ENABLE_BACK="${ENABLE_BACK:-true}"

APP_ID="$(printf '%s' "$APP_ID" | tr -d '\r\n' | tr -d ' ')"
if ! printf '%s' "$APP_ID" | grep -qE '^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$'; then
  echo "خطأ: معرف التطبيق مش صالح: $APP_ID — لازم يكون زي com.example.myapp"
  exit 1
fi

clean() { printf '%s' "$1" | tr -d '\r\n' | sed 's/^[[:space:]]*//; s/[[:space:]]*$//'; }
APP_NAME="$(clean "$APP_NAME")"
START_URL="$(clean "$START_URL")"
HTML_FILE="$(clean "$HTML_FILE")"
ICON_FILE="$(clean "$ICON_FILE")"
THEME_COLOR="$(clean "$THEME_COLOR")"
SPLASH_COLOR="$(clean "$SPLASH_COLOR")"
INTERNAL_HOSTS="$(clean "$INTERNAL_HOSTS")"

# 1) لو فيه ملف HTML محلي، انسخه هو وملفات مجلده جوه assets
if [ -n "$HTML_FILE" ]; then
  if [ ! -f "$HTML_FILE" ]; then
    echo "خطأ: ملف HTML مش موجود: $HTML_FILE"
    exit 1
  fi
  mkdir -p app/src/main/assets/site
  cp -R "$(dirname "$HTML_FILE")/." app/src/main/assets/site/
  START_URL="file:///android_asset/site/$(basename "$HTML_FILE")"
  echo "HTML محلي: $START_URL"
fi

if [ -z "$START_URL" ]; then
  echo "خطأ: لازم تحدد لينك موقع (start_url) أو ملف HTML (html_file)."
  exit 1
fi

# 2) الأيقونة
if [ -n "$ICON_FILE" ]; then
  if [ ! -f "$ICON_FILE" ]; then
    echo "خطأ: الأيقونة مش موجودة: $ICON_FILE"
    exit 1
  fi
  set -- mdpi:48 hdpi:72 xhdpi:96 xxhdpi:144 xxxhdpi:192
  for pair in "$@"; do
    density="${pair%%:*}"
    size="${pair##*:}"
    mkdir -p "app/src/main/res/mipmap-$density"
    out="app/src/main/res/mipmap-$density/ic_launcher.png"
    if command -v convert >/dev/null 2>&1; then
      convert "$ICON_FILE" -resize "${size}x${size}^" -gravity center -extent "${size}x${size}" "$out"
    else
      cp "$ICON_FILE" "$out"
    fi
  done
  echo "الأيقونة اتظبطت من: $ICON_FILE"
fi

# 3) ملف الإعدادات اللي gradle بيقراه (UTF-8 عشان الأسماء العربية)
OUT=build-config.properties
{
  echo "# ملف بيتولد تلقائيًا من scripts/configure.sh — متعدلوش بإيدك"
  echo "appName=$APP_NAME"
  echo "startUrl=$START_URL"
  echo "applicationId=$APP_ID"
  echo "themeColor=$THEME_COLOR"
  echo "internalHosts=$INTERNAL_HOSTS"
  echo "versionName=$VERSION_NAME"
  echo "versionCode=$VERSION_CODE"
  if [ -n "$SPLASH_COLOR" ]; then echo "splashColor=$SPLASH_COLOR"; fi
  echo "enableExternal=$ENABLE_EXTERNAL"
  echo "enableDownloads=$ENABLE_DOWNLOADS"
  echo "enableFileChooser=$ENABLE_FILE_CHOOSER"
  echo "enableShare=$ENABLE_SHARE"
  echo "enableBack=$ENABLE_BACK"
} > "$OUT"

echo "----- الإعدادات -----"
cat "$OUT"
echo "---------------------"
