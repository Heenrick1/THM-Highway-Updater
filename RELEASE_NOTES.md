**Which file do I download?** Take the one ending in `-all-in-one.jar`. It has the bot and VolytraFly
inside, so you only need that one jar (plus Meteor Client and AnarchyMod) in `.minecraft/mods`. Remove
the old THM Highway Bot jar first.

The other two jars are the bot on its own and VolytraFly on its own. Use them together instead of the
all-in-one jar, never both.

## What's new

- **Paved or dug comes from `$goto`.** The highway names now work like kitbot1's: `NE` is the paved NE
  highway and `dugNE` is the dug one. Pick one of the 16 in the THM Bot tab (or write it in `highway=`). The
  bot sends `$goto` with that name and checks the road as paved or dug to match. The old `dug=true` setting
  still works, but you don't need it any more.
- **You can steer it with `$goto`.** While the bot runs, type for example `/w kitbot1 $goto dugSE`. The bot
  switches to that highway and waits for kitbot1's teleport. Other players' public chat is ignored.
- **One hour between visits.** After a highway is updated (by you, or by another worker THM shows on it) the
  bot leaves it alone for 60 minutes (`highway-cooldown-minutes` in the tab). If every free highway was
  updated recently, it waits instead of flying one again.
- **Spawn portals fixed.** The bot now walks all the way into each spawn-lobby portal instead of stopping
  next to it. If it picks the wrong portal, you can type where your portals are in the tab
  (**Portal positions**, as `x y z`, separated by `;`).
- **Better railing checks.** On paved highways the bot also checks that the space above the railings is
  clear, and reports blocks sitting on top of them.
- **Quit Game closes right away.** The game no longer hangs for about 15 seconds after you press Quit Game.

Minecraft 26.3, Fabric Loader 0.19.5, Java 25. Not tested in the real game yet: follow TESTING.md in the
repo.
