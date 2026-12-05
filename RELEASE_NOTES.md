**Which file do I download?** Take the one ending in `-all-in-one.jar`. It has the bot and VolytraFly
inside, so you only need that one jar (plus Meteor Client and AnarchyMod) in `.minecraft/mods`. Remove
the old THM Highway Bot jar first.

The other two jars are the bot on its own and VolytraFly on its own. Use them together instead of the
all-in-one jar, never both.

## What's new

- **Teleports to kitbot by itself.** When kitbot whispers *"Going to highway dugNW, please wait to teleport"*,
  the bot sends `/tpa` to kitbot (tries again if nothing happens). Choose `tpa`, `accept`, `both` or `off`
  in the THM Bot tab under **Kitbot and teleports**.
- **Never throws away your sword.** Swords, maces, tools, armor and the item in your hand are now always kept.
  Each can be switched off in the tab under **Inventory**, and **Throw away junk** can be turned off completely.
- **Many more settings in the THM Bot tab**: login tries, highway order and types, `$update` timing, elytras,
  inventory, flying, scanning and spawn lobby portals. Hover over a setting to see what it does.

- **Faster, more reliable auto /login.** About a second after joining, the bot now types `/login` with
  your password by itself, without waiting for the server's "please log in" message (the same way the
  Mineflayer Elytra Mapper does it). If the server asks again, it still answers. It logs in even when
  autostart is off. Walking through the spawn lobby portals does not make it log in again.
- **No more automatic /register.** The bot never creates an account for you and never makes up a password
  any more. If the server asks you to `/register` (a brand-new account), the bot shows a message in chat and
  does not start. Register once by hand, then type that password in the THM Bot tab (**Login password**).
- **Auto /login still works.** With your own password set in the THM Bot tab, the bot still logs you in by
  itself after joining.
- **Clear warning for an empty password.** If auto-login is on but no password is set, the bot tells you in
  chat and at startup instead of trying to log in.
- The old `register-command` setting is gone. If your settings file still has it, it is ignored quietly.

Minecraft 26.3, Fabric Loader 0.19.5, Java 25. Not tested in the real game yet: follow TESTING.md in the
repo.
