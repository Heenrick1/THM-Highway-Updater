**Which file do I download?** Take the one ending in `-all-in-one.jar`. It has the bot and VolytraFly
inside, so you only need that one jar (plus Meteor Client and AnarchyMod) in `.minecraft/mods`. Remove
the old THM Highway Bot jar first.

The other two jars are the bot on its own and VolytraFly on its own. Use them together instead of the
all-in-one jar, never both.

## What's new

- **New THM Bot tab in the game.** Press **Right Shift** and click **THM Bot** at the top of Meteor's menu.
  You can change the everyday settings there: highway, login password (shown as stars), auto start, FPS
  limit and more. Changes are saved when you close the menu. The settings file still works too.
- **Picks a highway for you.** When the bot starts, it asks THM's website for an unfinished highway that
  nobody is working on. Your own `highway` setting is only used if the website can't be reached.
- **Restarts after a disconnect.** If you get kicked or lose connection while the bot is flying, it turns
  itself back on after you rejoin (turn on Meteor's **auto-reconnect** module for the rejoining).
- **Lighter on your computer.** While the bot runs it caps the frame rate (`fps-limit`, 60 by default) and
  switches the Dynamic FPS mod off, so the game doesn't slow down in the background.
- **No more fireworks warning.** VolytraFly flies without fireworks, so the bot stopped asking for them.
- **Password guide.** The README now has a step by step "Setting your password" section.

Minecraft 26.3, Fabric Loader 0.19.5, Java 25. Not tested in the real game yet: follow TESTING.md in the
repo.
