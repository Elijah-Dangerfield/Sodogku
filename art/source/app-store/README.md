# App Store asset sources

Builds the screenshots, header/search artwork, app previews and the vertical social cut.

Needs Python 3 with pillow, playwright, numpy and opencv-python, Google Chrome, and ffmpeg. Set `CHROME`
or `FFMPEG` if they are not in the usual macOS places. The fonts are in `fonts/` and `ttf/`.

```
python3 src/screenshots.py                              # 24 screenshots, from stills/
python3 src/creative.py                                 # header, search, universal
sh video/extract.sh                                     # raw/ to frames/, needed by the next four
python3 src/preview.py iphone out/iphone.mp4            # App Store preview
python3 src/preview.py ipad out/ipad.mp4
python3 src/preview.py iphone out/alt.mp4 --live-end    # closing title over live play
python3 src/reel.py out/reel.mp4                        # 1080x1920
```

Run `reel.py` and the iPhone preview one after the other, because they share overlay files. Captions,
shot lengths and in-points are in `video/edit.json`.

`raw/` holds the eight simulator recordings (about 50 MB). It is in the delivery ZIP and not in git.
The approved header and search files came from the original design package. `creative.py` redraws
them with small text-edge differences, so ship the approved files.

## Recapturing

The scripts write a prepared save into a debug build on a simulator, then replay timed taps through
a small XCUITest target. They change no app code. They replace the app's save on that simulator, so
copy its Documents folder first and put it back afterwards.

```
ruby capture/mk.rb                                      # needs the xcodeproj gem
cd capture && xcodebuild build-for-testing -project Driver.xcodeproj -scheme Driver \
  -destination 'generic/platform=iOS Simulator' -derivedDataPath dd
SCHEMA_DB=<a Documents folder> IPHONE_UDID=<udid> python3 takes.py win daily tutorial large
SCHEMA_DB=<a Documents folder> IPAD_UDID=<udid> python3 takes_ipad.py win daily tutorial large
SCHEMA_DB=<a Documents folder> IPHONE_UDID=<udid> python3 stills.py iphone
```

`SCHEMA_DB` is any Documents folder from the same app version. Only its database schema is used. Tap
positions are for an iPhone 17 Pro and a 13-inch iPad Pro.
