**Which file do I download?** Take the one ending in `-all-in-one.jar`. It has the bot and VolytraFly
inside, so you only need that one jar (plus Meteor Client and AnarchyMod) in `.minecraft/mods`. Remove
the old THM Highway Bot jar first.

The other two jars are the bot on its own and VolytraFly on its own. Use them together instead of the
all-in-one jar, never both.

## What's new

- **Crash fixed.** v0.1.2 could freeze and crash the game (and flood the launcher log) when kitbot whispered
  "please wait to teleport". The bot was reacting to its own chat notes over and over. It now ignores
  everything it or Meteor prints in chat, and its debug notes go to the log file instead of chat.
- **New spawn-lobby walk.** The bot no longer uses Baritone in the lobby. It turns to face the nearest portal
  and walks straight in, once for each of the 2 portals (`portal-count` in the tab).
- **Lobby walk only after a real disconnect.** If you get kicked or disconnect, the bot walks through the
  lobby portals again from the first one. A normal server switch inside 6b6t does not restart the walk.
- **Whispers are safe.** A player whispering you can no longer trick the bot into accepting a teleport or
  typing a login command.

Minecraft 26.3, Fabric Loader 0.19.5, Java 25. Not tested in the real game yet: follow TESTING.md in the
repo.
