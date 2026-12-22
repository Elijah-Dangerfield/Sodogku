#!/bin/sh
# Clips are tagged Display P3 but hold sRGB values, so only the matrix is converted.
cd "$(dirname "$0")/.."
for n in 01-gameplay-and-win 02-tutorial 03-daily-puzzle 04-large-puzzle 05-trophies; do mkdir -p fr/$n
ffmpeg -v error -y -i "references/source-clips/$n.mp4" -vf "zscale=matrixin=709:matrix=gbr:rangein=limited:range=full,format=gbrp,format=yuvj444p" -frames:v 400 -q:v 1 fr/$n/%04d.jpg; done
