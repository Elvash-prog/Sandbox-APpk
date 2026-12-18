#!/usr/bin/env bash
# Abre o app num emulador e tira prints das telas principais (usado pelo workflow "Screenshots").
set -u
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.escala.despertador
OUT=shots
mkdir -p "$OUT"

adb wait-for-device
adb shell settings put system time_12_24 24
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb install -r "$APK"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell appops set $PKG USE_FULL_SCREEN_INTENT allow || true

FAILS=0
shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "print: $1"; }

# Acha o centro de um elemento pelo texto (via uiautomator).
find_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  python3 - "$1" <<'PY'
import re, sys
t = sys.argv[1]
x = open('/tmp/ui.xml', encoding='utf-8').read()
for m in re.finditer(r'<node [^>]*>', x):
    n = m.group(0)
    m2 = re.search(r' text="([^"]*)"', n)
    txt = m2.group(1) if m2 else None
    if txt is not None and (txt == t or (t.startswith('~') and t[1:] in txt)):
        a, b, c, d = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups())
        print((a + c) // 2, (b + d) // 2)
        break
PY
}
tap_text() {
  for _ in 1 2 3 4 5 6 7 8; do
    xy=$(find_text "$1")
    if [ -n "$xy" ]; then adb shell input tap $xy; return 0; fi
    adb shell input swipe 540 1700 540 900 300; sleep 1
  done
  echo "nao achei: $1"
  FAILS=$((FAILS + 1))
  if [ "$FAILS" -le 3 ]; then
    adb exec-out screencap -p > "$OUT/falha-$FAILS.png"
    adb shell uiautomator dump /sdcard/ui.xml 2>&1 | tail -2
    adb logcat -d -b crash | tail -40
  fi
  return 1
}
scroll_top() { for _ in 1 2 3 4; do adb shell input swipe 540 600 540 2000 150; done; sleep 1; }

# 1. Primeira abertura (boas-vindas)
adb shell am start -n $PKG/.MainActivity
shot 1-boas-vindas 6
adb shell am force-stop $PKG

# 2. Configura uma escala de exemplo: plantão hoje 07:00, alarme 05:30, 2 FTs e 1 plantão sem alarme
TODAY=$(( $(adb shell date +%s | tr -d '\r') / 86400 ))
cat > /tmp/despertador.xml <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="enabled" value="true" />
    <long name="refDate" value="$TODAY" />
    <int name="shiftStart" value="25200" />
    <int name="alarmTime" value="19800" />
    <set name="extra">
        <string>$((TODAY + 3))</string>
        <string>$((TODAY + 7))</string>
    </set>
    <int name="ftValue" value="15000" />
    <int name="leave" value="45" />
    <set name="skipped">
        <string>$((TODAY + 4))</string>
    </set>
</map>
XML
adb push /tmp/despertador.xml /data/local/tmp/despertador.xml
adb shell chmod 644 /data/local/tmp/despertador.xml
adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/despertador.xml shared_prefs/despertador.xml'"

adb shell am start -n $PKG/.MainActivity
shot 2-inicio 6
adb shell input swipe 540 1900 540 700 400
shot 3-inicio-baixo 2

# Aba Mês
tap_text "Mês" && shot 4-aba-mes 3

# Aba Ajustes
tap_text "Ajustes" && shot 5-aba-ajustes 3
adb shell input swipe 540 1900 540 700 400
shot 5b-ajustes-alarme 2
adb shell input swipe 540 1900 540 500 400
shot 5c-ajustes-backup 2

# Calendários e relógio
scroll_top
tap_text "Dia de plantão" && shot 6c-dia-de-plantao 3
adb shell input keyevent KEYCODE_BACK; sleep 1
scroll_top
if tap_text "Horário do alarme"; then
  shot 6d-relogio-horas 2
  tap_text "06" && shot 6e-relogio-minutos 2
  adb shell input keyevent KEYCODE_BACK; sleep 1
fi

tap_text "Início"; sleep 1
scroll_top
tap_text "Vários dias" && shot 6-calendario-ft 3
adb shell input keyevent KEYCODE_BACK; sleep 1
scroll_top
if tap_text "Período"; then
  sleep 2
  D1=$(( ($(adb shell date +%d | tr -d '\r' | sed 's/^0//') % 20) + 4 ))
  tap_text "$D1" && sleep 1 && tap_text "$((D1 + 6))"
  shot 6b-periodo-ft 2
  adb shell input keyevent KEYCODE_BACK; sleep 1
fi

# 4. Ações de um dia (toque no "hoje" da faixa)
scroll_top
tap_text "hoje" && shot 7-acoes-do-dia 3
adb shell input keyevent KEYCODE_BACK; sleep 1

# 5. Tela do alarme (botão Testar, na aba Ajustes)
tap_text "Ajustes"; sleep 1
tap_text "Testar o alarme" && shot 8-alarme 4
tap_text "Desligar"; sleep 2
adb shell am stopservice -n $PKG/.AlarmService >/dev/null 2>&1 || true

# 6. Escalas, temas e imagem no alarme
adb shell am start -n $PKG/.MainActivity; sleep 2
tap_text "Ajustes"; sleep 1
scroll_top
tap_text "Tipo de escala" && shot 9-escalas 2
tap_text "~4x4  ·" && sleep 2 && shot 9b-primeiro-dia 2
adb shell input keyevent KEYCODE_BACK; sleep 1
tap_text "Mês" && shot 9c-mes-4x4 3
tap_text "Ajustes"; sleep 1
scroll_top
tap_text "Tipo de escala" && tap_text "~6x2 em turnos" && sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 1
tap_text "Horários por dia" && shot 9d-horarios-por-dia 2
adb shell input keyevent KEYCODE_BACK; sleep 1
shot 9e-ajustes-turnos 1
tap_text "Início" && shot 9f-inicio-turnos 3
adb shell input swipe 540 1900 540 500 400
shot 9g-proximos-turnos 2
tap_text "Ajustes"; sleep 1

tap_text "Tema" && shot 10-temas 2
tap_text "Claro"; sleep 3
scroll_top
shot 11-tema-claro 2
tap_text "Início" && shot 11b-inicio-claro 3

# Imagem de exemplo (gerada aqui) copiada para dentro do app
python3 - /tmp/alarme.png <<'PY'
import struct, zlib, sys, math
W, H = 600, 900
rows = []
for y in range(H):
    r = bytearray([0])
    for x in range(W):
        t = y / H
        d = math.hypot(x - 300, y - 330)
        sun = d < 150
        if sun:
            r += bytes((255, 200 - int(d / 3), 90))
        else:
            r += bytes((int(40 + 200 * t), int(60 + 60 * t), int(140 - 80 * t)))
    rows.append(bytes(r))
raw = b"".join(rows)
def chunk(t, d):
    c = struct.pack(">I", len(d)) + t + d
    return c + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", W, H, 8, 2, 0, 0, 0)) \
    + chunk(b"IDAT", zlib.compress(raw, 6)) + chunk(b"IEND", b"")
open(sys.argv[1], "wb").write(png)
PY
adb push /tmp/alarme.png /data/local/tmp/alarme.png
adb shell chmod 644 /data/local/tmp/alarme.png
adb shell "run-as $PKG sh -c 'mkdir -p files && cp /data/local/tmp/alarme.png files/alarm_image'"
adb shell am force-stop $PKG
adb shell am start -n $PKG/.MainActivity; sleep 3
tap_text "Ajustes"; sleep 1
tap_text "Tema" && tap_text "Oceano"; sleep 3
tap_text "Imagem no alarme" && shot 12-menu-imagem 2
tap_text "Ver como fica" && shot 12b-alarme-imagem 4
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_text "Imagem no alarme" && tap_text "~num quadro"; sleep 1
tap_text "Imagem no alarme" && tap_text "Ver como fica" && shot 12c-alarme-quadro 4
adb shell input keyevent KEYCODE_BACK; sleep 1

# 7. Widget, ícone e resumo do mês
adb shell am force-stop $PKG
adb shell am start -n $PKG/.MainActivity --ez previewWidget true
shot 13-widget 4
adb shell input keyevent KEYCODE_BACK; sleep 1
tap_text "Mês" && shot 13b-mes-resumo 3
tap_text "Início"; sleep 1
adb shell input swipe 540 1900 540 300 400; sleep 1
shot 13c-ferias 2
tap_text "Período sem alarme" && shot 13d-periodo-ferias 2
adb shell input keyevent KEYCODE_BACK; sleep 1
scroll_top
tap_text "hoje" && shot 13e-acoes-do-dia 2
tap_text "~Trocar este plantão" && shot 13f-troca 2
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell input swipe 540 2000 540 400 300
shot 14-icone 3
ls -la "$OUT"
