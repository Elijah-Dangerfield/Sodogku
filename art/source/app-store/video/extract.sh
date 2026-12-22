#!/bin/sh
# Splits the raw takes in raw/ into the 30 fps frames that src/preview.py and src/reel.py read.
set -e; cd "$(dirname "$0")/.."
F=lanczos+accurate_rnd:in_color_matrix=bt709:in_range=tv,format=bgr24
for t in win daily tutorial large; do
  mkdir -p frames/iphone/$t frames/ipad/$t
  ffmpeg -v error -y -i raw/iphone-$t.mov -vf "fps=30,scale=886:1926:flags=$F" -start_number 0 frames/iphone/$t/%04d.png &
  ffmpeg -v error -y -i raw/ipad-$t.mov -vf "fps=30,scale=1200:1600:flags=$F" -start_number 0 frames/ipad/$t/%04d.png &
  wait
done
