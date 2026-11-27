# THM Highway Bot (Meteor addon, Minecraft 26.3)

Flies a highway with **VolytraFly**, then looks after the flight: direction checks, problem scan + 3x3 chunk
saves, `$goto` / `$update` with kitbot1, `/tpy`, elytra resupply, and inventory cleaning. It does not dig or
pave (that needs THM's Highway Builder, which this addon does not include).

**Status: not compiled and not run.** Sources were syntax-checked and checked against the Meteor 26.3 source,
and the direction maths was run. Expect a few compile errors on the first build.

## Build
On GitHub: push this repo, open the **Actions** tab, run **Build** (it also runs on every push) and download the
`THM-Highway-Bot` and `VolytraFly` artifacts from the run page.
Locally: Java 25, then `./gradlew build` -> `build/libs/THM-Highway-Bot-0.1.0.jar`.

## Install (mods folder)
Meteor client 26.3, VolytraFly (26.3 build), `THM-Highway-Bot-0.1.0.jar`, and AnarchyMod (needed to join 6b6t).
Fabric API is not required by AnarchyMod; check whether Meteor wants it.

## Configure
First launch writes `.minecraft/meteor-client/thm-bot.properties`. Edit it (highway, login password, kit bots...).
`autostart=true` switches the bot on ~15 s after joining, so no GUI is needed.

## Run headless
`scripts/run-headless.sh` (HeadlessMC). `MODE=xvfb` uses a virtual screen if the patched-LWJGL mode crashes.

## Auto-pick (THM API)
With `highway=auto`, or after any highway finishes while `auto-next=true`, the bot reads
https://api.highwaymen.cc (`/highway-lengths`, `/status`) and goes on to the first highway, in `auto-order` /
`auto-modes`, that is **not complete**, has **no live workers**, and has not been visited this session. It then
sends `$goto` and flies it. When nothing is left, or the API stays unreachable, it disconnects.
"Complete" is a guess: pave = paved length, dug = mapped length, at `complete-fraction` of `full-length-*`.
Check the `pick:` lines in chat against the real API numbers and tune those three settings.

## Things to check
- E/W: the THM guide says East = -X but NE = +X/-Z. Default is vanilla (East = +X); set `flip-east-west=true` if the server differs.
- Floor heights `pave-floor-y=120`, `dug-floor-y=119`.
- tpa message wording: unmatched lines are logged; add a pattern in `HighwayBot.TPA_PATTERNS`.
- VolytraFly setting names are looked up by name (`autohighway`, `elytra-replace`, ...). A missing one is skipped silently.
