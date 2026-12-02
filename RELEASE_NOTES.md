**Which file do I download?** Take the one ending in `-all-in-one.jar`. It has the bot and VolytraFly
inside, so you only need that one jar (plus Meteor Client and AnarchyMod) in `.minecraft/mods`. Remove
the old THM Highway Bot jar first.

The other two jars are the bot on its own and VolytraFly on its own. Use them together instead of the
all-in-one jar, never both.

## What's new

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
