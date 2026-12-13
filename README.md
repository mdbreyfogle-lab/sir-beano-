# Sir Beano

A backyard bullet-hell game: Sir Beano the bichon knight and Lady Goose the maltese hold the lawn until breakfast.

- `index.html` is the whole game. GitHub Pages serves it, and the TV app loads it from there.
- `tv-app/` is the Android TV wrapper. It loads the online copy and falls back to a bundled copy when offline.

## Updating the game

1. Edit `index.html` and bump `GAME_VERSION` near the top of the script.
2. Commit and push to `main`. GitHub Pages republishes in about a minute.
3. On the TV, close and reopen Sir Beano. The menu shows the new version number and "online".
   An app left open picks up the update by itself after 30 minutes, the next time it is on the title or end screen.

## Rebuilding the TV app

Only needed to change the app itself or refresh its offline copy. It needs `sirbeano.p12`, which is not in this repository.

```bash
sudo apt-get install aapt apksigner zipalign dalvik-exchange android-sdk-platform-23
VERSION_CODE=9 VERSION_NAME=1.8 tv-app/build.sh
```

The address the app loads is in `tv-app/game-url.txt`. Raise `VERSION_CODE` on every build.
