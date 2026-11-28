package com.thmbot;

import com.mojang.logging.LogUtils;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.gui.tabs.Tabs;
import meteordevelopment.meteorclient.systems.modules.Modules;
import org.slf4j.Logger;

public class ThmBotAddon extends MeteorAddon {
    public static final Logger LOG = LogUtils.getLogger();

    @Override
    public void onInitialize() {
        LOG.info("Initializing THM Highway Bot");
        Modules.get().add(new HighwayBot());
        Tabs.add(new ThmBotTab()); // "THM Bot" tab in the Right Shift menu
        MeteorClient.EVENT_BUS.subscribe(new Autostart());
        MeteorClient.EVENT_BUS.subscribe(new QuitFix()); // Quit Game closes the process right away
    }

    @Override
    public String getPackage() {
        return "com.thmbot";
    }
}
