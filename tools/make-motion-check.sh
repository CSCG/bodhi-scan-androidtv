#!/usr/bin/env bash
# Synthetic 4:3 NTSC-rate playback check. Use the same one-second audio ticks as Tape 1.
set -euo pipefail
cd "$(dirname "$0")/.."
assets=app/src/main/assets
ffmpeg -hide_banner -loglevel error -y \
  -f lavfi -i 'color=c=0x0F1115:size=960x720:rate=60000/1001:duration=60' \
  -i "$assets/tv-check.mp4" \
  -vf "drawbox=x=66:y=64:w=828:h=4:c=0x00A8FF:t=fill,
       drawtext=font='DejaVu Sans':text='BODHISCAN    /    MOTION CHECK':fontsize=25:fontcolor=0x00A8FF:x=66:y=99,
       drawtext=font='DejaVu Sans':text='59.94 fps':fontsize=25:fontcolor=0xCDD9EB:x=w-tw-66:y=99,
       drawtext=font='DejaVu Sans Mono':text='%{pts\:hms}':fontsize=58:fontcolor=white:x=66:y=169,
       drawtext=font='DejaVu Sans Mono':text='FRAME %{n}':fontsize=26:fontcolor=0xCDD9EB:x=w-tw-66:y=193,
       drawbox=x=66:y=280:w=828:h=198:c=0x19283A:t=fill,
       drawtext=font='DejaVu Sans Mono':text='|    |    |    |    |    |    |    |    |    |    |    |    |    |    |':fontsize=19:fontcolor=0x7291B1:x=(w-tw)/2:y=369,
       drawtext=font='DejaVu Sans Mono':text='┃':fontsize=140:fontcolor=0x00A8FF:x=438+396*sin(2*PI*n/150):y=295,
       drawtext=font='DejaVu Sans':text='●':fontsize=33:fontcolor=white:x=465+396*sin(2*PI*n/150):y=361,
       drawtext=font='DejaVu Sans':text='Watch the marker for freezes while the ticks continue.':fontsize=26:fontcolor=0xDCE5F0:x=(w-tw)/2:y=547,
       drawbox=x=66:y=620:w=828:h=8:c=0x00A8FF:t=fill:enable='lt(mod(t,1),0.08)'" \
  -map 0:v -map 1:a -c:a copy -c:v libx264 -threads 2 -preset veryfast -crf 20 \
  -profile:v high -level:v 4.1 -pix_fmt yuv420p -bf 3 -refs 4 -g 120 -sc_threshold 0 \
  -maxrate 6000k -bufsize 12000k -movflags +faststart "$assets/tv-motion.mp4"
