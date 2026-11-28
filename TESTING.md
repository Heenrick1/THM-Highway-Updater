# Testing the bot in the real game

Thanks for trying the bot! You're one of the first people to run it in Minecraft, so a few things might
not work yet. This checklist walks you through your first run, one step at a time. Tick each box as you go.
When something doesn't match, write down exactly what you saw (a screenshot of chat is perfect) and report
it, so it can be fixed.

**Tip:** do the first test with a normal game window, not headless. It is much easier to see what is
happening.

**Where the bot talks to you:** the bot writes its messages into your own chat (only you can see them).
Everything in chat is also saved in `.minecraft/logs/latest.log`, which is handy to send when asking for help.

---

## 1. Install

- [ ] Install **Java 25** (for example "Temurin 25" from adoptium.net). The Minecraft launcher you use must
      run the game with Java 25.
- [ ] Install **Fabric Loader 0.19.5** for **Minecraft 26.3** with the Fabric installer (fabricmc.net/use).
      This adds a "fabric-loader-0.19.5-26.3" profile to the launcher.
- [ ] Open your `.minecraft/mods` folder. On Windows: press `Win + R`, type `%appdata%\.minecraft\mods`,
      press Enter. (Create the `mods` folder if it does not exist.)
- [ ] Download the file ending in `-all-in-one.jar` from the
      [Releases page](https://github.com/Heenrick1/THM-Highway-Updater/releases) and put these in `mods`:
  - [ ] Meteor Client (26.3 build)
  - [ ] the `-all-in-one.jar` (it already has VolytraFly inside, so don't add a separate VolytraFly jar)
  - [ ] AnarchyMod (needed for 6b6t)
  - [ ] Baritone for 26.3, if you can find one (optional; used for the spawn portals)
- [ ] Start the game with the Fabric profile. It should reach the main menu without crashing.
  - If it crashes, the crash screen or `.minecraft/logs/latest.log` names the mod that failed. Save that file.
- [ ] In the main menu, Meteor shows its name in the corner. Press **Right Shift** to open Meteor's menu.
      Under **Movement** you should see **THM Highway Bot**, and VolytraFly should be there too.

## 2. Set the settings (THM Bot tab)

- [ ] Still in the main menu, press **Right Shift**. At the top of Meteor's menu click the **THM Bot** tab.
      You should see groups like *Start and stop*, *Server login*, *Which highway*, *Performance*.
- [ ] For the **first test**, switch these **off** so the bot does not run off on its own:
      `autostart`, `autostart-on-reconnect`, `ask-api-at-start`, `auto-next`, `send-goto`, `spawn-portals`.
- [ ] Set **highway** to the one you will test on, for example `NE` for the paved NE highway or `dugNE`
      for the dug one (the same name kitbot's `$goto` uses). For a paved highway without obsidian turn off
      `obsidian`.
- [ ] **password**: type your server password. It should show as stars (`****`), not letters. The bot
      never registers for you, so on a new account type `/register` yourself in chat once first.
- [ ] Empty password check: clear the password box (keep **Auto login** ticked) and turn the bot on. It
      should **not** start, and chat should say `MISSING: auto-login is on but your password is empty ...`.
      Then type your password again.
- [ ] Press **Escape** to close the menu. That saves the settings.
- [ ] Check it worked: open the tab again. Your changes should still be there.
- [ ] (Optional) Close the game and open `.minecraft/meteor-client/thm-bot.properties` with Notepad. The
      lines you changed (for example `autostart=false`) should have the new values, and the `#` comment lines
      should still be there. Change one line by hand (for example `fps-limit=30`), save, start the game, and
      check the THM Bot tab now shows 30.
- [ ] Remember: after you update the bot to a newer version, delete this file once so new settings get added.

## 3. First run (with a window)

- [ ] Start the game and join the server.
- [ ] **Login:** watch chat. When the server asks you to `/login`, the bot should answer by itself within a
      couple of seconds.
- [ ] **Register (new account only):** when the server asks you to `/register`, the bot should **not** type
      anything. Chat should say "This account is not registered on the server yet ... Not starting.", and the
      bot should not start flying. Register by hand, put the password in the THM Bot tab, and turn it on.
  - [ ] Did it log in? If not, screenshot the server's exact login message (see guess **A** below).
- [ ] Go to the start of the highway in the Nether yourself, with elytras in your inventory (fireworks are not needed: VolytraFly flies without them).
- [ ] Turn the bot on: press Right Shift, find **THM Highway Bot** under Movement, and click it (or type
      `.toggle thm-highway-bot` in chat).
- [ ] **Startup checks.** Right after you turn it on, the bot checks that it has everything it needs and
      prints the result in chat:
  - `startup checks passed` means all is fine. Lines starting with `check:` above it are **warnings**: the
    bot still starts, but read them (for example "Baritone is not installed").
  - Lines starting with `MISSING:` are **errors**. The bot then prints `Not starting: ...` and turns itself
    off. Fix what the line says (see the table below), then turn the bot on again.
  - [ ] Try it once on purpose: take all elytras out of your inventory, set `kit-bots=` (empty) in the
        settings file, and turn the bot on. It should say `MISSING: no usable elytra ...` and not start.
        Put everything back afterwards.
- [ ] The bot should print a line like `NE: direction (1,-1) ...` and then a position line
      `at x=... y=... z=... | progress ..., ... off the axis`.
- [ ] It should take off and print `airborne - VolytraFly Autohighway armed`.
- [ ] While flying, it prints `heading=... want=...` lines now and then. `heading` and `want` should be the
      same direction.
- [ ] Watch for `saved 3x3 chunks -> ...` lines when it passes a broken bit of highway. The files go to
      `.minecraft/meteor-client/thm-bot/chunks/`.
- [ ] Every 5 seconds it should throw away items that are not in `keep-items` (you will see `tossing ...`).
- [ ] To stop the bot at any time, click it again in the Meteor menu or type `.toggle thm-highway-bot`.

### What the startup checks look at

| Check | If it fails |
| --- | --- |
| VolytraFly is installed | Error. Put the VolytraFly jar in `mods`, or use the all-in-one jar. |
| VolytraFly has the settings the bot uses (guess **B** below) | Error for the one that makes it fly, warning for the rest. |
| Settings file values: numbers are numbers, true/false is true or false, `highway=` is a real highway, `auto-order` / `auto-modes` are valid | Error, with the line that is wrong. |
| Unknown lines in the settings file (typos) | Warning, the line is ignored. |
| Settings file from an older version | Warning: delete the file once so the new settings get written. |
| `keep-items` contains `elytra` | Error (otherwise the bot throws its spares away). Wrong item names are warnings. |
| A usable elytra, worn or in your inventory | Error if `kit-bots` is empty too, otherwise a warning (the bot will try to get some). |
| Baritone installed (only when `spawn-portals=true`) | Warning: the bot walks straight at the portal instead. |
| AnarchyMod installed (only on 6b6t) | Warning. |
| `fps-limit` is 0 or between 10 and 260 | Error. Below 30 is a warning (flying may get less smooth). |
| Dynamic FPS (only if you have it) | Warning if `dynamic-fps-off=false`, or if the bot can't switch it off. |
| Meteor's Auto Reconnect is on (only when `autostart-on-reconnect=true`) | Warning: after a kick nothing rejoins the server. |

Minecraft, Java and Meteor Client versions are not in this list: if one of those is wrong, Fabric already
stops the game from starting and tells you which one.

When that all works, turn `send-goto`, `spawn-portals`, `ask-api-at-start`, `auto-next`, `autostart` and
`autostart-on-reconnect` back to `true` one at a time and test again after each one. The two new ones are
explained step by step just below.

### Frame rate and Dynamic FPS

- [ ] Turn the bot on. Chat should say `max framerate set to 60 FPS while the bot runs`. Press **F3**: the
      number at the top left should be about 60.
- [ ] Turn the bot off. Your own Max Framerate (Options > Video Settings) should be back to what it was.
- [ ] Set `fps-limit=30`, turn the bot on again: F3 should show about 30.
- [ ] If you have the **Dynamic FPS** mod: chat should say `turned Dynamic FPS off while the bot runs`.
      Click on another window (so Minecraft is in the background): the game should keep running smoothly.
      Turn the bot off: Dynamic FPS should work again (the game slows down in the background).
- [ ] Without Dynamic FPS there should be no Dynamic FPS line at all.

### Asking THM's website at the start (`ask-api-at-start=true`)

- [ ] Set `ask-api-at-start=true` and `send-goto=true`, start the game and turn the bot on.
- [ ] Chat should say `asking the THM API for an unfinished highway with no workers (backup if it is
      unreachable: NE)`, then a few `pick: ...` lines, then `next highway: ...`.
- [ ] Check on THM's website that the highway it picked really is unfinished and has nobody on it.
- [ ] It should then send `$goto` for **that** highway (not the one in `highway=`).
- [ ] Backup test (optional): set `api-url=https://example.invalid` and turn the bot on. After 3 failed
      tries (about a minute) it should say `THM API unreachable ... flying the backup highway NE` and carry on
      with your `highway=`. Put `api-url=https://api.highwaymen.cc` back afterwards.

### Turning back on after a reconnect (`autostart-on-reconnect=true`)

- [ ] Turn on Meteor's **Auto Reconnect** (Right Shift > **Misc** > **Auto Reconnect**).
- [ ] Set `autostart-on-reconnect=true`, join, and turn the bot on (or let `autostart` do it).
- [ ] While it is running, disconnect yourself: press **Esc** > **Disconnect**. (Pulling your internet
      cable for a few seconds also works.)
  - Esc > Disconnect returns you to the menu, so Auto Reconnect won't kick in. Rejoin the server yourself:
    the bot should still say `reconnected - turning the bot back on in a few seconds` and start again.
- [ ] Now switch the bot **off** yourself, then disconnect and rejoin. It should **not** turn back on.
- [ ] With `autostart-on-reconnect=false` it should never turn back on after a rejoin.

---

## 4. The guesses to check

These were written without seeing the real game. Please check each one and note what you find.

### A. Chat wording (login, tpa, kitbot replies)

The bot recognises messages by their words, and the exact words on 6b6t are unknown.

- [ ] **Login messages.** Screenshot the server's messages asking you to `/register` or `/login`, and the
      message after a successful login. The bot answers lines containing `/login`, stops (without
      registering) on lines that only mention `/register`, and treats "successfully logged in", "login
      successful" and similar as logged in.
- [ ] **Teleport (tpa) requests.** When kitbot1 or LegionKits sends you a teleport request, the bot should
      print `tp request from kitbot1 -> /tpy` and accept it.
  - If instead you see `unmatched teleport line (add a pattern if it was a request): ...`, copy that whole
    line. It goes into `HighwayBot.TPA_PATTERNS` in the code.
- [ ] **`$goto` and `$update`.** Write down what kitbot1 replies when it gets `/w kitbot1 $goto NE` and
      `/w kitbot1 $update NE`. After an update the bot should print `update ok`.
- [ ] **Dug `$goto`.** Set highway to `dugNE` and start the bot with `send-goto` on. In chat it should say
      `$goto dugNE (attempt 1/3)` and at the start `dugNE: direction (1,-1) DIG`.
- [ ] **`$goto` typed by hand.** While the bot runs, type `/w kitbot1 $goto dugSE`. The bot should print
      `saw "$goto dugSE" in chat - switching to dugSE (dug)`. If it prints nothing, copy the line the server
      showed for your whisper (for example `[me -> kitbot1] $goto dugSE`) and send it to Claude.
- [ ] **Elytra kits.** Write down LegionKits' reply to `/w LegionKits ?kit elytra 3`.

### B. VolytraFly setting names

The bot changes VolytraFly's settings by their internal names. If a name is wrong, that setting is
**silently skipped**, so you have to check them yourself.

- [ ] Open Meteor's menu (Right Shift), click **VolytraFly** with the right mouse button to see its settings.
      Check that these exist (in the menu, `elytra-replace` is shown as "Elytra Replace", and so on):

      autohighway, highway-direction, elytra-replace, replace-durability,
      chest-swap, auto-take-off, no-crash, auto-pilot

- [ ] A quicker check in chat: type `.volytra-fly autohighway` (and the same for each name above). Meteor
      prints the current value if the setting exists, and an error if it does not.
- [ ] Check that **Highway Direction** has an option called **AwayFromCentre**, and **Chest Swap** has
      **Always**.
- [ ] Write down any name that is missing or spelled differently.

### C. East / West

The THM guide disagrees with itself about which way East is. The bot uses normal Minecraft directions by
default (East = X going up).

- [ ] Stand on the **E** highway and press **F3**. Look along the highway, away from spawn. The F3 screen
      shows `Facing: ...` and whether you look towards positive or negative X.
  - Towards **positive X**: keep `flip-east-west=false`.
  - Towards **negative X**: set `flip-east-west=true`.
- [ ] Do the same on the **NE** highway and write down what F3 says (it should say +X and -Z).

### D. Floor heights

The bot thinks the paved highway floor is at **Y 120** and a dug highway floor at **Y 119**.

- [ ] Stand on a paved highway, press **F3** and read the middle number of `XYZ`. You stand one block above
      the floor, so if it says 121 the floor is 120. Write the floor number down.
  - If it is different, change `pave-floor-y=` in the settings file.
- [ ] Do the same on a dug highway and fix `dug-floor-y=` if needed.

### E. THM API "complete" numbers

- [ ] With `highway=auto` the bot prints `pick: ...` lines with the numbers it got from the THM API. Compare
      them with what THM says is finished. If a finished highway is not counted as complete (or the other
      way round), note it so `complete-fraction` and `full-length-*` can be tuned.

### F. Spawn portals

- [ ] With `spawn-portals=true`, after login the bot should walk into the lobby nether portal, twice.
      Write down what happens: does it find the portal, does it walk through, does it get stuck?

### G. Headless (last)

- [ ] Only after everything above works: try `scripts/run-headless.sh`, and `MODE=xvfb scripts/run-headless.sh`
      if the first one crashes.

---

## What to send back

For each problem: which step, what you expected, what happened, and a screenshot or the matching lines
from `.minecraft/logs/latest.log`.
