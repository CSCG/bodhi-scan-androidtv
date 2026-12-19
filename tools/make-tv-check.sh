#!/usr/bin/env bash
# Regenerate the bundled offline test signal on Linux with FFmpeg and DejaVu Sans.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p app/src/main/assets
ffmpeg -hide_banner -loglevel error -y \
  -f lavfi -i 'color=c=0x0F1115:size=1280x720:rate=30:duration=60' \
  -f lavfi -i 'aevalsrc=0.05*sin(2*PI*660*t)*lt(mod(t\,1)\,0.08):s=48000:d=60' \
  -vf "drawbox=x=96:y=86:w=1088:h=4:c=0x00A8FF:t=fill,
       drawtext=font='DejaVu Sans':text='BODHISCAN     /     TV CHECK':fontsize=32:fontcolor=0x00A8FF:x=96:y=128,
       drawtext=font='DejaVu Sans':text='OFFLINE     /     60 SECONDS':fontsize=22:fontcolor=0xCDD9EB:x=w-tw-96:y=135,
       drawtext=font='DejaVu Sans Mono':text='%{pts\:hms}':fontsize=86:fontcolor=white:x=(w-tw)/2:y=282,
       drawtext=font='DejaVu Sans':text='Section %{eif\:1+floor(t/20)\:d} of 3     /     One tick per second':fontsize=31:fontcolor=0xCDD9EB:x=(w-tw)/2:y=430,
       drawbox=x=96:y=584:w=1088:h=6:c=0x334155:t=fill,
       drawtext=font='DejaVu Sans':text='●':fontsize=29:fontcolor=0x00A8FF:x=84+1088*t/60:y=575,
       drawbox=x=96:y=606:w=1088:h=8:c=0x00A8FF:t=fill:enable='lt(mod(t,1),0.08)'" \
  -c:v libx264 -crf 22 -profile:v main -threads 2 -g 30 -pix_fmt yuv420p \
  -c:a aac -b:a 64k -movflags +faststart app/src/main/assets/tv-check.mp4
