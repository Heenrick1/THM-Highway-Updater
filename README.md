# THM Highway Bot

**A bot that flies Nether highways on 6b6t for you and reports your progress to THM.**

You stand at a highway in the Nether, switch the bot on, and it takes it from there. It flies the
highway with an elytra, keeps you on course, tells THM's `kitbot1` how far you got, gets you new elytras
when yours wear out, and saves the chunks around any broken bits of highway it passes. When it starts, it
asks THM's website which highway still needs doing and nobody is on, and when one is done it picks the next
one the same way. If you get kicked or the server restarts, it turns itself back on after you rejoin.

> **Heads up:** this is version 0.1.0 and it has not been tried on the real server yet. Some things
> (like the exact wording of chat messages) are educated guesses. If you are one of the first people to
> use it, please follow **[TESTING.md](TESTING.md)**. It walks you through a careful first run.

It does **not** dig or pave highways. It only flies them and keeps track.

**Quick links:** [Install it](#install-it-step-by-step) · [Setting your password](#setting-your-password) · [What the chat messages mean](#what-the-chat-messages-mean)

---

## What the bot does for you

- **Flies the highway** using the VolytraFly addon (it's packed into the bot, so you don't need to get it).
- **Keeps you on the right road.** It checks your direction all the time and stops if you drift too far.
- **Talks to kitbot1.** It sends `$goto` at the start, `$update` every 4 minutes while flying, and again at
  the end, and it accepts kitbot1's teleport requests for you. The `$goto` decides the road type too:
  `$goto NE` means the **paved** NE highway, `$goto dugNE` the **dug** NE highway, and the bot scans the
  road the same way it asked for it.
- **Keeps you stocked with elytras.** When they run low it unpacks shulkers from your inventory, then
  tries your ender chest, then asks LegionKits for a kit (and accepts their teleport).
- **Cleans your inventory** every 5 seconds. It throws away broken elytras and anything that isn't on your
  "keep" list.
- **Saves chunks around problems** like holes, lava, stray blocks or missing railings, so they can be fixed.
- **Picks which highway to fly** (when it starts, and again after each one) that isn't finished and has
  nobody working on it, using THM's website.
- **Turns itself back on after a reconnect.** If the connection drops while it's running, it starts again
  by itself once you're back on the server.
- **Logs in for you** on cracked accounts (`/login`, with your own password) and walks through the spawn lobby
  portals.

---

## What you need

| What | Version | Where to get it |
| --- | --- | --- |
| Minecraft | 26.3 | your launcher |
| Java | 25 | e.g. "Temurin 25" from adoptium.net |
| Fabric Loader | 0.19.5 | fabricmc.net/use |
| Meteor Client | 26.3 build | meteorclient.com |
| AnarchyMod | latest | mod.6b6t.org (6b6t needs it) |

---

## Install it (step by step)

1. **Install Java 25** and **Fabric Loader 0.19.5 for Minecraft 26.3**. The Fabric installer adds a
   "fabric-loader" profile to your Minecraft launcher.
2. **Download the bot.** Go to the
   [Releases page](https://github.com/Heenrick1/THM-Highway-Updater/releases), open the newest release
   and download the file that ends in **`-all-in-one.jar`**. That single file has the bot and VolytraFly.
3. **Open your mods folder.** On Windows press `Win + R`, type `%appdata%\.minecraft\mods` and press Enter.
   If there is no `mods` folder, make one.
4. **Put these jars in the mods folder:**
   - the `-all-in-one.jar` you just downloaded
   - Meteor Client
   - AnarchyMod
   - Baritone, if you have one (the bot no longer needs it)

   Do **not** also add a separate VolytraFly jar. It is already inside the all-in-one jar, and having it
   twice stops the game from starting.
5. **Start Minecraft** with the Fabric profile. In the main menu you should see Meteor's name in the
   corner. That means it loaded.

---

## Setting your password

The bot logs in for you on cracked (non-premium) accounts. It reads your password from its settings file
and types `/login` about a second after you join (without waiting for the server to ask), and again if
the server asks. It **never registers for you**: on a new account you type
`/register` yourself once (see "New account?" below).

**The easy way (in the game):**

1. Start Minecraft and press **Right Shift** to open Meteor's menu.
2. Click the **THM Bot** tab at the top of the menu.
3. Under **Server login**, click the **password** box and type your password. It shows as stars (`****`)
   so nobody can read it on your screen.
4. Make sure **auto-login** is ticked.
5. Press **Escape** to close the menu. That saves it into the settings file for you.

**Or by hand, in the settings file:**

1. Start Minecraft once with the bot installed, then close it. This creates the settings file.
2. Press `Win + R`, type `%appdata%\.minecraft\meteor-client` and press Enter.
3. Right click `thm-bot.properties` > **Open with** > **Notepad**.
4. Find the line `login-password=` (near the top, under "run control").
5. Type your password straight after the `=`, with no spaces:

   ```
   login-password=MyPass123
   ```

6. Make sure the line `auto-login=true` is there as well.
7. Save with **Ctrl + S**, close Notepad and start Minecraft again.

**New account?** The bot does not register for you. Do it by hand once:

1. Join the server normally (with the bot switched off, or just let it stop: when the server asks you to
   `/register`, the bot prints a message in chat saying the account is not registered and does **not** start).
2. Type `/register YourPassword YourPassword` in chat yourself (the exact command is the one the server shows you).
3. Put that same password in the THM Bot tab (or `login-password=`), as explained above.
4. Turn the bot on again. From now on it types `/login` for you.

If **auto-login** is ticked but the password is empty, the bot will not start. Its startup check prints
`MISSING: auto-login is on but your password is empty ...` in chat. Type your password, or untick
**auto-login** if you log in yourself.

If you edit the file by hand, don't put a backslash `\` in the password, because the file treats it as a
special character (typing it in the THM Bot tab is fine, the tab handles it).

> **Never share `thm-bot.properties` with anyone.** Your password is in it. If you need help, send
> `.minecraft/logs/latest.log` instead.

---

## Set it up

### The easy way: the THM Bot tab (in the game)

1. Start the game (you can stay in the main menu, or be on a server).
2. Press **Right Shift** to open Meteor's menu.
3. At the **top** of the menu there is a row of tabs: Modules, Config, GUI, ... Click **THM Bot**
   (it sits next to the Baritone tab, if you have Baritone).
4. Change what you want: tick boxes on or off, pick the highway, type names, drag the FPS slider.
   **Hover your mouse over a setting** to see what it does.
5. **Close the menu** (press Escape). That is when your changes are saved. You'll see
   *"THM Bot: saved 2 setting(s)"* in chat if you are on a server.

Changes are used **the next time the bot starts**. If the bot is already flying, switch it off and on again
(or just leave it, and it uses them next run).

The password box shows stars (`*****`) so nobody can read it over your shoulder or on stream. It must not
be empty while **auto-login** is ticked (the bot never makes up a password for you).

The tab is split into groups (click a group's name to open or close it):

| Group | What's in it |
| --- | --- |
| Start and stop | Autostart, restart after reconnect, wait after joining, disconnect / close the game when done. |
| Server login | Auto login, your password, how many login tries. |
| Which highway | The highway, asking THM's website, highway order and types, cooldown, when a highway counts as finished. |
| Kitbot and teleports | Kitbot's name, `$goto`, what to do when kitbot says "please wait to teleport", who may teleport you, chat speed. |
| Progress updates ($update) | How often to send `$update`, how long to wait, when to give up, the updates at the end. |
| Elytras | Kit bots, kit command, when to swap and throw away elytras, ender chest restocking. |
| Inventory (what to throw away) | Turn throwing away on or off, and keep swords, tools, armor, the item in your hand, and any items you list. |
| Flying | VolytraFly engine, Nether only, wrong-direction and stuck checks. |
| Scanning the highway | Floor heights, how far to scan, when the highway counts as ended, chunk saving. |
| Spawn lobby | The lobby portals: how many, waits, tries, positions. |
| Performance | FPS limit and Dynamic FPS. |

### The settings file (for everything else)

The tab has almost every setting now. All of them, including the few rare ones, are in a file the bot makes the
first time you start the game:

```
.minecraft/meteor-client/thm-bot.properties
```

The tab and the file are the same settings: what you change in the tab is written into the file, and what you
change in the file shows up in the tab next time you open it. To edit the file, close the game, open the file
with Notepad (right click > Open with > Notepad), change what you want and save it. Every setting has a short
explanation above it (the lines starting with `#`).

The ones you'll most likely change (most of them are also in the tab):

| Setting | What it does |
| --- | --- |
| `ask-api-at-start=true` | When the bot starts, it asks THM's website which highway to do (the first unfinished one nobody is working on). Set `false` to always fly the `highway=` one yourself. |
| `highway=NE` | Your own highway, written exactly like kitbot's `$goto`: `N S E W NE NW SE SW` for a **paved** one, or with `dug` in front (`dugN`, `dugNE`, ... `dugSW`) for a **dug** one. The bot sends `$goto` with this name and scans the road as paved or dug to match. With `ask-api-at-start=true` this is only a **backup**, flown if THM's website can't be reached. `auto` = always ask the website, no backup. |
| `follow-goto-in-chat=true` | If you send kitbot a `$goto` yourself while the bot runs (for example `/w kitbot1 $goto dugSE`), the bot switches to that highway and type and waits for the teleport. (See "Sending $goto yourself" below.) |
| `login-password=` | Your server password. See [Setting your password](#setting-your-password). |
| `autostart=true` | The bot switches on by itself about 15 seconds after you join. Set `false` to start it yourself. |
| `autostart-on-reconnect=true` | If you get disconnected while the bot is running, it switches itself back on after you rejoin. Set `false` to turn this off. (See "Reconnecting" below.) |
| `fps-limit=60` | How fast the game runs (frames per second) while the bot is on. Set it **lower** (for example `30`) so your computer works less, or `0` to keep your own Max Framerate. Allowed: 10 to 260. Below 30 the flying may get less smooth. |
| `dynamic-fps-off=true` | If you have the **Dynamic FPS** mod, the bot switches it off while it runs, so the game doesn't slow down when it's in the background. (See "Frame rate" below.) |
| `auto-next=true` | When a highway is done, go to the next unfinished one. Set `false` to stop after one. |
| `highway-cooldown-minutes=60` | After a highway has been updated, the bot stays away from it for this many minutes. `0` turns it off. (See "How auto-pick works" below.) |
| `kit-bots=LegionKits` | Who to ask for elytras when you run out. |
| `kitbot-teleport=tpa` | What to do when kitbot whispers *"Going to highway dugNW, please wait to teleport"*. `tpa` = send `/tpa kitbot1` (teleport to the kitbot). `accept` = keep typing `/tpy kitbot1` to accept kitbot's own request. `both` = do both. `off` = only accept a request when one shows up. (See "Teleporting to kitbot" below.) |
| `kitbot-tpa-delay-seconds=5` | Seconds to wait after that whisper before the first `/tpa`. |
| `kitbot-tpa-retry-seconds=20`, `kitbot-tpa-tries=4` | If nothing happens, try again every 20 seconds, 4 times, then send `$goto` again. |
| `toss-items=true` | Every few seconds, throw away items that are not on the keep list. `false` = never throw anything away (except broken elytras). |
| `toss-broken-elytras=true` | Throw away elytras that are about to break. |
| `keep-swords=true` | **Never throw away a sword** (or a mace). |
| `keep-tools=true`, `keep-armor=true` | Never throw away axes, shovels, shears, or armor. |
| `keep-held-item=true` | Never throw away whatever is in your hand. |
| `keep-items=...` | More items the bot will **not** throw away, separated by commas. Start a name with `*` to match the end of names, e.g. `*_sword`. Shulker boxes and pickaxes are always kept. |

**After updating the bot to a new version**, delete this file once and start the game again, so the new
settings get added to it.

---

## Use it

1. Join the server with elytras in your inventory. You do not need fireworks: VolytraFly flies without them.
2. Go to the start of the highway you want in the Nether (or let the bot do it with `$goto`).
3. Turn the bot on. Either:
   - press **Right Shift** to open Meteor's menu, look under **Movement** and click **THM Highway Bot**, or
   - type `.toggle thm-highway-bot` in chat.

   With `autostart=true` you don't need to do this, it turns on by itself.
4. **To stop it**, do the same thing again (click it, or type `.toggle thm-highway-bot`).

### Which highway it picks

With `ask-api-at-start=true` (the default) you don't need to choose a highway. When the bot turns on, it
looks at THM's website, goes through the highways in the order of `auto-order` (paved ones first, then dug
ones, see `auto-modes`) and takes the first one that is **not finished** and has **nobody working on it**.
Then it asks kitbot1 to bring you there with `$goto`. In chat you'll see `pick: ...` lines for each highway
it looked at, then `next highway: ...`.

- If the website can't be reached (it tries 3 times, 30 seconds apart), it flies your `highway=` instead
  and says so in chat.
- If every highway is finished or taken, it stops and says `done: no incomplete highway without workers left`.
- Want to fly one particular highway? Set `ask-api-at-start=false` and put it in `highway=`.

### Paved or dug: the `$goto` decides

kitbot1 has two kinds of highway for each direction: `$goto NE` takes you to the **paved** NE highway and
`$goto dugNE` to the **dug** NE highway. The bot uses that one name for everything:

- When THM's website picks a dug highway, the bot sends `$goto dugNE` (and `$update dugNE`) and scans the
  road as a dug one. For a paved pick it sends `$goto NE` and scans it as paved.
- When you choose the highway yourself, write it the same way in `highway=` (or pick it in the THM Bot tab):
  `NE` for paved, `dugNE` for dug.
- The old `dug=true` line still works (it turns `highway=NE` into `dugNE`), but you don't need it any more.
  When you change the highway in the THM Bot tab, the bot sets `dug=false` for you, so it can't add "dug" twice.
- If kitbot ever changes how the command looks, the two file-only settings `goto-command=$goto` and
  `goto-dug-prefix=dug` let you match it without a new version.

### Teleporting to kitbot

After the bot sends `/w kitbot1 $goto dugNW`, kitbot1 answers with a whisper:
*"KitBot1 whispers: Going to highway dugNW, please wait to teleport"*. When the bot sees exactly that whisper
from kitbot1 (or a name in `tpa-allow`), it waits `kitbot-tpa-delay-seconds` (5) and then sends
`/tpa KitBot1`, so you teleport to the kitbot on the highway. You'll see
`kitbot is taking us to dugNW, teleporting to KitBot1 in 5 s (tpa)` and then `teleport to KitBot1 (try 1/4)`.
If you have not moved after 20 seconds it tries again (4 times), then sends `$goto` again.
When you arrive it prints `teleported to KitBot1` and takes off.

If kitbot sends **you** a teleport request instead, the bot still accepts it with `/tpy`. If that is how
kitbot works, set **kitbot-teleport** to `accept` (keeps typing `/tpy kitbot1`) or `both`.

### Sending $goto yourself

With `follow-goto-in-chat=true` (the default) you can steer the bot while it runs: type for example
`/w kitbot1 $goto dugSE`. When the server shows that message in chat, the bot prints
`saw "$goto dugSE" in chat - switching to dugSE (dug)`, stops flying if it was in the air, waits for kitbot1's
teleport and then flies the dug SE highway. It ignores public chat (lines that start with `<name>`) and lines
that don't mention the kitbot, so other players can't steer it. It also won't switch in the middle of
restocking elytras.

### Reconnecting

With `autostart-on-reconnect=true` (the default), if you get kicked, the server restarts or your internet
drops **while the bot is running**, the bot switches itself back on after you're back on the server. It
logs in, walks through the spawn portals and asks THM's website for a highway again, just like the first
time.

The bot doesn't rejoin the server by itself. Meteor has a module for that:

1. Press **Right Shift** to open Meteor's menu.
2. Look under **Misc** and click **Auto Reconnect** so it turns on (it stays on next time too).

If it's off, the bot's startup checks remind you with a `check:` line.

The bot does **not** restart after it stopped on purpose (it finished, or hit a problem and printed
`FATAL:`), or after you switched it off yourself.
Leaving the server yourself (Esc > Disconnect) while the bot is running counts as a disconnect too, so
switch the bot off first if you don't want it to start again next time you join.

### Frame rate (FPS) and Dynamic FPS

While the bot is on it sets Minecraft's **Max Framerate** to `fps-limit` (60 unless you change it). When the
bot stops, your own setting comes back.

- **Want it lower?** In the **THM Bot** tab drag **fps-limit** down (for example to 30), or open the settings file and change `fps-limit=60` to e.g. `fps-limit=30`, save, and turn the
  bot on again. 30 is a good "save my computer" value. Don't go below 20 unless you have to.
- It also sets Minecraft's **Reduce FPS when** option to *Minimized* while it runs. The normal setting (*AFK*)
  slows the game down when nobody touches the keyboard, and a bot never touches it.

**Dynamic FPS** is a popular mod that makes the game slower (or even stop drawing) when the window is in the
background or minimized. If you have it, the bot switches it off when it starts (chat says `turned Dynamic
FPS off while the bot runs`) and back on when it stops. Your Dynamic FPS settings file is not changed. If you
don't have Dynamic FPS, nothing happens.

If chat ever says `could not turn Dynamic FPS off`, turn it off yourself: open **Mods** on the title screen,
click **Dynamic FPS**, open its settings and untick **Enable** (or press its *Disable Dynamic FPS* key, which
you can set under Options > Controls > Key Binds).

### What the chat messages mean

The bot writes to your chat (only you can see it). These are the ones to know:

| You see | It means |
| --- | --- |
| `startup checks passed` | Everything it needs is there. It's about to start. |
| `check: ...` | A warning. The bot still runs, but have a look (e.g. "auto-reconnect module is off"). |
| `MISSING: ...` then `Not starting: ...` | Something important is missing. Fix what it says and turn the bot on again. |
| `airborne - VolytraFly Autohighway armed` | It has taken off and is flying the highway. |
| `update ok` | kitbot1 got your progress update. |
| `tp request from kitbot1 -> /tpy` | It accepted a teleport request for you. |
| `saved 3x3 chunks -> ...` | It found a problem on the highway and saved the area. |
| `tossing ...` | It threw away an item that isn't on your keep list. |
| `kitbot is taking us to ..., teleporting to ...` | kitbot answered `$goto`; the bot is about to `/tpa` to it. |
| `teleported to KitBot1` | The teleport to the highway worked. |
| `asking the THM API ...` | It's asking THM's website which highway to do. |
| `next highway: ...` | It picked a highway from THM's website. |
| `reconnected - turning the bot back on ...` | You got disconnected while it was running; it's starting again. |
| `turned Dynamic FPS off while the bot runs` | It switched the Dynamic FPS mod off so the game stays fast in the background. |
| `max framerate set to 60 FPS ...` | It set the game's frame rate for the run (from `fps-limit`). |
| `done: ...` | It has stopped. The message says why. |

Everything in chat is also saved in `.minecraft/logs/latest.log`. Send that file if you need help.

---

## If something goes wrong

- **The game crashes on start:** usually a wrong version, or VolytraFly is in the mods folder twice. The
  crash screen names the mod that caused it.
- **The bot says `MISSING:`:** read the rest of the line, it tells you what to fix. [TESTING.md](TESTING.md)
  has a table of every check.
- **It doesn't log in:** the server's login message might be worded differently than expected. Take a
  screenshot of it and report it.
- **It flies the wrong way on East or West:** turn on `flip-east-west` in the THM Bot tab (or set `flip-east-west=true` in the settings file).
- **It doesn't accept a teleport:** look for a chat line starting with `unmatched teleport line` and report
  it.

---

## For developers

<details>
<summary>Building, releases, headless and technical notes</summary>

### Building

GitHub Actions builds everything on every push (**Actions** tab > **Build**): the bot jar, VolytraFly
(from `Volizray/VolytraFly-Addon`, the version pinned in `.github/workflows/build.yml`), and the all-in-one jar (`scripts/bundle.py` nests VolytraFly inside the
bot jar). Locally: Java 25, then `./gradlew build` gives `build/libs/THM-Highway-Bot-<version>.jar`.

### Making a release

1. **Actions** > **Build** > **Run workflow**, type a version such as `v0.1.1`, click **Run workflow**.
2. When it's green, the release with all three jars is on the **Releases** page.

Each version number can only be released once.

### Running headless

`scripts/run-headless.sh` (HeadlessMC). `MODE=xvfb` uses a virtual screen if the patched-LWJGL mode
crashes. Untested: get it working with a normal window first.

### How auto-pick works

At start (`ask-api-at-start=true` or `highway=auto`), and after a highway finishes while `auto-next=true`, the bot reads
https://api.highwaymen.cc (`/highway-lengths`, `/status`) and takes the first highway in `auto-order` /
`auto-modes` that is not complete, has no live workers and hasn't been visited this session. "Complete" is
a guess: pave = paved length, dug = mapped length, at `complete-fraction` of `full-length-*`. Compare the
`pick:` chat lines with the real numbers and tune those settings. If the first pick fails after `api-retries`
tries, a real `highway=` direction is flown as a backup; `highway=auto` has no backup and stops.

**Cooldown.** Once a highway has been updated, the bot does not pick it again for `highway-cooldown-minutes`
(60 by default). A highway counts as updated when this bot finishes it, or when the THM API shows another
player working on it (the API has no "last updated" time, so a live worker is the best sign). The times are
saved in `.minecraft/meteor-client/thm-bot/highway-cooldowns.properties`, so they survive restarts. If every
free highway is on cooldown, the bot says so in chat, waits and asks THM again (at most every 5 minutes)
instead of flying one again. Delete that file to clear all cooldowns.

### How reconnect autostart works

`Autostart` remembers on `GameLeftEvent` whether the bot was running (or about to start) and switches it
off. On the next `GameJoinedEvent` it arms again if `autostart-on-reconnect=true` (the first join of a game
session uses `autostart` instead). `HighwayBot.finishRun` calls `Autostart.stoppedOnPurpose()` before it
disconnects, so a finished or fatal run is not restarted in a loop by Meteor's auto-reconnect.

### Still unverified

See [TESTING.md](TESTING.md) section 4 for how to check each one:

- East/West: the THM guide says East = -X but NE = +X/-Z. Default is vanilla (East = +X).
- Floor heights `pave-floor-y=120`, `dug-floor-y=119`.
- tpa and login message wording (`HighwayBot.TPA_PATTERNS`, `Autostart`).
- VolytraFly setting names, looked up by name. The startup checks now report missing ones.

</details>
