# THM Highway Bot (Meteor addon, Minecraft 26.3)

Flies a Nether highway on 6b6t with **VolytraFly**, then looks after the flight: direction checks, a problem
scan with 3x3 chunk saves, `$goto` / `$update` with kitbot1, `/tpy`, elytra resupply, and inventory cleaning.
It does not dig or pave (that needs THM's Highway Builder, which this addon does not include).

## Status

- **It compiles.** The GitHub Actions **Build** workflow builds the addon jar and the VolytraFly jar
  successfully (see the Actions tab).
- **It has not been run in the real game yet.** Several things (chat wording, VolytraFly setting names,
  East/West, floor heights) are educated guesses. Follow **[TESTING.md](TESTING.md)** for a step-by-step
  checklist to try it in Minecraft and check each guess.

## What you need

| Thing | Version |
| --- | --- |
| Minecraft | 26.3 |
| Fabric Loader | 0.19.5 |
| Java | 25 |
| Meteor Client | 26.3 build |
| VolytraFly | 26.3 build (built for you by the Build workflow, or nested inside the all-in-one jar) |
| AnarchyMod | needed to join 6b6t (from mod.6b6t.org) |
| Baritone (optional) | used to walk through the spawn portals, if a 26.3 build exists |

Fabric API is not required by AnarchyMod; add it only if Meteor asks for it.

## Get the jar

1. Open the repo on GitHub and click the **Actions** tab.
2. Click the newest **Build** run with a green tick (it runs on every push; you can also start one with
   **Run workflow**).
3. Scroll down to **Artifacts** and download `THM-Highway-Bot` (and `VolytraFly`). If the run also shows
   `THM-Highway-Bot-All-In-One`, download that instead: it already has VolytraFly inside.
4. Each download is a `.zip`. Unzip it to get the `.jar` file.

Building on your own computer instead: install Java 25, then run `./gradlew build` in the repo folder.
The jar ends up in `build/libs/THM-Highway-Bot-0.1.0.jar`.

## Install

Put these jars in your `.minecraft/mods` folder: Meteor Client, the THM Highway Bot jar, VolytraFly
(skip this one if you use the all-in-one jar, or Fabric will complain about a duplicate mod), and AnarchyMod.

## Configure

The first launch writes `.minecraft/meteor-client/thm-bot.properties`. Close the game, open that file in a
text editor (Notepad is fine), change what you need (highway, login password, kit bots...) and save.
Lines starting with `#` are explanations. `autostart=true` switches the bot on about 15 s after joining, so
no GUI is needed. After updating the addon, delete the file once so the new settings are written into it.

## Run headless

`scripts/run-headless.sh` (HeadlessMC). `MODE=xvfb` uses a virtual screen if the patched-LWJGL mode
crashes. Not tested yet: get it working with a normal window first.

## Auto-pick (THM API)

With `highway=auto`, or after any highway finishes while `auto-next=true`, the bot reads
https://api.highwaymen.cc (`/highway-lengths`, `/status`) and goes on to the first highway, in `auto-order` /
`auto-modes`, that is **not complete**, has **no live workers**, and has not been visited this session. It
then sends `$goto` and flies it. When nothing is left, or the API stays unreachable, it disconnects.
"Complete" is a guess: pave = paved length, dug = mapped length, at `complete-fraction` of `full-length-*`.
Check the `pick:` lines in chat against the real API numbers and tune those three settings.

## Things still to check

All of these are listed with how to check them in [TESTING.md](TESTING.md):

- E/W: the THM guide says East = -X but NE = +X/-Z. Default is vanilla (East = +X); set
  `flip-east-west=true` if the server differs.
- Floor heights `pave-floor-y=120`, `dug-floor-y=119`.
- tpa message wording: unmatched lines are logged; add a pattern in `HighwayBot.TPA_PATTERNS`.
- Login wording of 6b6t's `/register` / `/login` messages.
- VolytraFly setting names are looked up by name (`autohighway`, `elytra-replace`, ...). A missing one is
  skipped silently.
