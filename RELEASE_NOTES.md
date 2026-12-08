**Which file do I download?** Take the one ending in `-all-in-one.jar`. It has the bot and VolytraFly
inside, so you only need that one jar (plus Meteor Client and AnarchyMod) in `.minecraft/mods`. Remove
the old THM Highway Bot jar first.

The other two jars are the bot on its own and VolytraFly on its own. Use them together instead of the
all-in-one jar, never both.

## What's new

- **VolytraFly updated to 0.1.3** (was 0.1.2). The all-in-one jar now has the newest VolytraFly from
  Volizray inside. It brings VolytraFly's own new menu layout, an Autonav progress HUD and smarter Autonav
  detours. All the VolytraFly settings the bot uses (`autohighway`, `highway-direction`, `elytra-replace`,
  `chest-swap` and the rest) are still there under the same names, so the bot works with it as before.
- If you use the separate jars instead of the all-in-one jar, replace your old `VolytraFly-0.1.2.jar` with
  the new `VolytraFly-0.1.3.jar`.
- The VolytraFly version is now fixed in the build, so every future build packs the same VolytraFly until we
  choose to update it.

Minecraft 26.3, Fabric Loader 0.19.5, Java 25. Not tested in the real game yet: follow TESTING.md in the
repo.
