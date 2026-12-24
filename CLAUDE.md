# Sir Beano: notes for Claude

A Vampire Survivors-style backyard bullet-hell game. Sir Beano (a bichon knight, 18 lb) and his companion
Lady Goose (a maltese puppy, 8 lb) share one health bar and one set of upgrades. The owner plays it on a TCL Google TV
through the Android TV app in `tv-app/`, and changes are often requested remotely so his wife can play the new version.

## How updates reach the TV

- GitHub Pages serves `index.html` from `main` at **https://mdbreyfogle-lab.github.io/sir-beano-/**
  (the repository name ends in a hyphen).
- The TV app loads that address on launch and falls back to its bundled copy when offline.
  Pushing to `main` is how a game change ships. No app rebuild is needed.

## Routine for a game change

1. Edit `index.html`.
2. Bump `GAME_VERSION` near the top of the script (e.g. 1.7 → 1.8). The main menu shows it, with "online" or
   "offline copy" in the app, so the owner can tell the update arrived. Add a matching entry at the top of `CHANGES`
   (the in-game Changelog): version, date, a short title and a few plain-language bullets.
3. Check it: syntax-check the extracted `<script>` with `node --check`, then play it headless with Playwright
   (Chromium is preinstalled). Try the TV flow too (`index.html#tv`): Enter starts, arrows move, Enter pauses,
   and arrows plus Enter work every menu.
4. Commit and push to `main`. Pages redeploys in about a minute ("pages build and deployment" in Actions).
5. Tell the owner to close and reopen Sir Beano on the TV and check the version number.

## The code

- `index.html` is the whole game: canvas, inline JS, synthesized Web Audio, and no external files.
  Sprites are drawn in code. The pause-screen portrait (`SPLASH`) is an embedded base64 PNG.
- Main pieces: `TYPES` (enemies), `UP` (weapons and passives), `P` (player and Goose state), `G` (run state),
  `newGame()`, `update(dt)`, `draw()`. Menus go through `show(html)`, `startMenu()`, `pause()`, `levelUp()` and `end()`.
- Game states: `splash` (the opening dedication), `menu`, `codex` (the Bestiary), `notes` (the Changelog, `changelog()`), `dress` (Dress up, `dressUp()`), `play`, `level`, `pause`, `quit` (the leave-run confirmation) and `over`. `AUTO` is true during Spectate, when the computer plays and nothing is saved or unlocked.
- Input must keep working with keyboard, touch, gamepad and the TV remote D-pad. The app bridge calls
  `tvButton`, `tvStick`, `tvBack`, `tvPause` and `sbIdle`: keep those names and what they return.
- Saves go through `store`, which uses the app's `window.SirBeanoApp` when present and `localStorage` otherwise.
  Keys: `sb-best` (the Medium record; `sb-best-easy` and `sb-best-hard` for the others), `sb-diff` (`easy`/`med`/`hard`), `sb-music`, `sb-sfx`, `sb-hd` (`'1'` = HD-2D graphics; Classic is the default), `sb-hdq` (the HD-2D quality step, 0–2), `sb-look` (outfits, JSON `{beano:{head,headC,…},lucy:{…},mom:{…}}`), and `sb-codex` (the Bestiary unlocks and counts, JSON `{id: count}`).
  `sb-codex` also keeps tallies that aren't entries: `x:tantrum`, `x:calm` and `x:momcalm`.
  Trinket unlocks are `k:<id>` entries in `sb-codex`, set when the lifetime pest count (the sum of the `e:` counts, `CX.pests`) reaches `TRINK[id]`.
- Graphics: `draw()` is the Classic renderer. With `opt.hd` it hands off to `drawHD()` (the `HD` object): a tilted
  pixel-art view with sprites baked once in `hdBuild()`, moonlight shadows and a quarter-resolution light map.
  Effects both renderers share live in `drawAura()`, `pounceDust()` and `drawFx()`; inside them write text with `wtxt()`
  so it stays upright in HD. For speed, `drawHDWorld()` paints the yard into a smaller hidden canvas
  (`HD.Q[HD.qi]` pixels per screen point, by temporarily swapping `cx` and `DPR`), which `drawHD()` stretches to the
  screen before drawing effects and the HUD at full resolution. `hdWatch()` steps the quality down when frames run
  slow and only drops back to Classic for the session after the lowest step. The pause screen shows frames a second.
  Every `TYPES` entry is baked automatically; a new pickup or prop must be added to `hdBuild()` and `drawHD()` by hand.
- Outfits: `WARD` lists each character's slots (head, body or top/bottom/shoes, accessory) and options, `PAL` the colours,
  `LOOK` the current choice. `drawBeano`, `drawLucy` and `drawMom` take the look as a last argument (default `LOOK.*`) and
  share `hat()`, `glasses()`, `bowtie()`, `medal()` and `pearls()`. After a change, `lookApply()` saves and redraws the cached
  sprites (`SPR.beano/lucy/mom/hero`) and the HD-2D bakes (`hdPups()`). On Dress up, left/right change a row (`wdNav`). Every character has a Trinket row (`trink`), drawn by `trinket()` from anchor points each draw function passes; locked ones are skipped (`trOpen`). Mommy's tops in `ONEPIECE` (dress, overalls) hide her bottoms, and `LONGSLEEVE` tops colour her arms.
- Playable pups: `HEROES` (beano, chup, booty, bin), the chosen one in `HERO` (saved as `sb-hero`). Defend the yard opens `pickHero()`
  (state `pick`); `heroSetup()` applies the pup's start weapon and stats in `begin()`/`watch()`; `drawHero()` draws the leader in play and
  in the HD-2D bake. Unlocks are `c:<id>` entries in `sb-codex`, set by `heroUnlock()`: Chupston at 5:00 in one run, Bootybutt for chasing
  off Bath Time, the Binster at level 20 (`x:lvl` keeps the highest level). Their sprites are `drawTerrier()` and `drawDoxie()` with the
  coat colours in each `HEROES` entry. Dress up and the menu lawn still show Sir Beano. On the pause and end lawns (`heroTick`) the pup being played takes Beano's spot (`HP.lead`), and during pause every other unlocked pup dances at the back (`hpGuests`). Unlocked pups also wave hello on the opening splash (`spGuests`).
- Difficulty: `DIFF` holds each level's multipliers (spawns, pest health, damage, speed, swarms, Mommy's timing, Goose's patience);
  `DF()` reads the run's level from `G.diff`. Medium is all 1s, the original game. It changes only on the main menu.
- Sheldorini (the family's black cat) is a random helper like Mommy: `shelUpdate(dt)` runs a visit in `G.shel` (`in` → `swipe` → `out`), knocking back and hurting nearby pests, then schedules `G.shelNext`. He is drawn by `drawShel()` and baked as `S.shel` in `hdBuild()`; claw slashes live in `G.claws` and are drawn in `drawFx()`. The Bestiary entry is `f:shel`.
- Christmas: `XMAS` is true from December 1 to January 6. `XHAT` (off only while `wdTick` draws the Dress up preview) puts `hat(…,'santa')` on every character, antlers and a red nose on Goose and a red sweater on Mommy. `xmasPests()` adds hats to the `TYPES` sprites (positions in `XPEST`) before `hdBuild()`. `show()` adds the twinkling lights (`xLights()`) and "Merry Christmas!" on the screens in `XSCR`.
- Lady Goose's tantrums: patience `P.pat` drains in `gooseTick`; `gooseWarn` → `gooseFight` (types in `TANTRUMS`) →
  `gooseEnd` (the roar), or `gooseCalm` when Beano stands still beside her or Mommy arrives. Tantrums are never lethal.
- Characters drawn from the owner's family: Beano, Lady Goose and "Mommy" (the owner's wife, who comes in at low
  health for "Mommy's kisses"). Keep them affectionate and kind.

## Rebuilding the TV app (rare)

Only for changes to the app itself, or to refresh its offline copy.
- **The signing key:** `tv-app/sirbeano.p12` is **not** in this repository and must never be committed. Ask the
  owner to attach `SirBeano-tv-source.zip`, which contains it. Every update must be signed with the same key.
- **Tools:** Ubuntu packages, because Google's SDK downloads are blocked in cloud sessions:
  `apt-get install aapt apksigner zipalign dalvik-exchange android-sdk-platform-23`.
- **Build:** run `VERSION_CODE=<last+1> VERSION_NAME=<x.y.z> tv-app/build.sh`.
  The last build was `VERSION_CODE=10` (1.7.2). The app's address is in `tv-app/game-url.txt`.
- **Install:** send the APK to the owner, who installs it on the TV with Send Files to TV.
