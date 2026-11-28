#!/usr/bin/env python3
"""Nest VolytraFly inside the THM Highway Bot jar (Fabric jar-in-jar) -> one file to drop in mods/.

usage: bundle.py <bot.jar> <volytrafly.jar> <out.jar>
"""
import json, sys, zipfile

bot, volytra, out = sys.argv[1:4]
nested = "META-INF/jars/" + volytra.replace("\\", "/").split("/")[-1]

with zipfile.ZipFile(bot) as zin, zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as zout:
    for item in zin.infolist():
        data = zin.read(item.filename)
        if item.filename == "fabric.mod.json":
            mod = json.loads(data)
            jars = mod.setdefault("jars", [])
            if not any(j.get("file") == nested for j in jars):
                jars.append({"file": nested})
            mod.pop("suggests", None)  # VolytraFly is now inside
            data = json.dumps(mod, indent=2).encode()
        zout.writestr(item, data)
    zout.write(volytra, nested)

with zipfile.ZipFile(out) as z:
    assert nested in z.namelist() and "fabric.mod.json" in z.namelist()
    print("wrote", out, "with", nested)
