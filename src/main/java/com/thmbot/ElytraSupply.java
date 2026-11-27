package com.thmbot;

import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Predicate;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/**
 * Gets the bot more elytras, in this order:
 *   1. shulker boxes in the inventory that contain elytras (place, open, take, break, pick up)
 *   2. shulker boxes in the double ender chest (a nearby ender chest, or one placed from the inventory)
 *   3. the kit bots: "/w LegionKits ?kit elytra 3", 3 attempts per bot; either kit bot's tpa is accepted
 * Tick-driven: call tick() every game tick until it returns true.
 */
public final class ElytraSupply {
    private enum Phase { UNPACK, ENDER, ENDER_JOB, KIT, DONE }

    private final HighwayBot bot;
    private Phase phase = Phase.DONE;
    private Job job;
    private boolean triedEnder;
    private final Set<Integer> failedSlots = new HashSet<>();
    private int invSlotOfJob = -1;

    private int kitIndex, kitAttempt, kitState;
    private int now, kitDeadline;

    public ElytraSupply(HighwayBot bot) {
        this.bot = bot;
    }

    public boolean active() {
        return phase != Phase.DONE;
    }

    public void start() {
        phase = Phase.UNPACK;
        job = null;
        triedEnder = false;
        failedSlots.clear();
        kitIndex = 0;
        kitAttempt = 0;
        kitState = 0;
        now = 0;
    }

    /** @return true when finished (whether or not it got enough elytras). */
    public boolean tick() {
        now++;
        switch (phase) {
            case UNPACK -> {
                if (job != null) {
                    job.tick();
                    if (!job.finished()) return false;
                    if (job.failed()) failedSlots.add(invSlotOfJob);
                    job = null;
                }
                if (enough()) return finish();
                int slot = findShulkerSlot(true);
                if (slot >= 0) {
                    invSlotOfJob = slot;
                    job = new Job(slot, b -> b instanceof ShulkerBoxBlock, s -> s.getItem() == Items.ELYTRA, true, 27);
                    return false;
                }
                phase = triedEnder ? Phase.KIT : Phase.ENDER;
            }
            case ENDER -> {
                triedEnder = true;
                BlockPos chest = findNearbyEnderChest();
                int inv = findItemSlot(Items.ENDER_CHEST);
                if (chest != null) {
                    job = new Job(chest, s -> shulkerHasElytra(s), false, Cfg.shulkersPerPull);
                    phase = Phase.ENDER_JOB;
                } else if (inv >= 0) {
                    job = new Job(inv, b -> b == Blocks.ENDER_CHEST, s -> shulkerHasElytra(s), Cfg.mineEnderChestAfter, Cfg.shulkersPerPull);
                    phase = Phase.ENDER_JOB;
                } else {
                    bot.log("no ender chest nearby or in inventory");
                    phase = Phase.KIT;
                }
            }
            case ENDER_JOB -> {
                job.tick();
                if (job.finished()) { job = null; phase = Phase.UNPACK; }
            }
            case KIT -> {
                if (kitIndex >= Cfg.kitBots.size()) return finish();
                String kit = Cfg.kitBots.get(kitIndex);
                switch (kitState) {
                    case 0 -> {
                        if (kitAttempt >= Cfg.kitAttempts) { kitIndex++; kitAttempt = 0; return false; }
                        kitAttempt++;
                        bot.log("asking " + kit + " for elytras (attempt " + kitAttempt + "/" + Cfg.kitAttempts + ")");
                        Set<String> names = new HashSet<>(List.of(kit, "LegionKits", "LegionBackup")); // either may answer
                        bot.armTpaWait(names);
                        bot.queueChat(String.format(Cfg.kitCommand, kit));
                        kitDeadline = now + Cfg.kitReplyTicks;
                        kitState = 1;
                    }
                    case 1 -> {
                        if (bot.pollTpa()) { kitDeadline = now + Cfg.kitDropWaitTicks; kitState = 2; }
                        else if (now > kitDeadline) kitState = 0;
                    }
                    case 2 -> {
                        if (now > kitDeadline) { kitState = 0; phase = Phase.UNPACK; }
                    }
                    default -> {}
                }
            }
            case DONE -> { return true; }
        }
        return false;
    }

    private boolean enough() {
        return bot.usableElytra() >= Cfg.elytraWantAtStart;
    }

    private boolean finish() {
        phase = Phase.DONE;
        return true;
    }

    // ── inventory helpers ────────────────────────────────────────────────────

    public static boolean isShulker(ItemStack s) {
        return s.getItem() instanceof BlockItem bi && bi.getBlock() instanceof ShulkerBoxBlock;
    }

    public static boolean shulkerHasElytra(ItemStack s) {
        if (!isShulker(s)) return false;
        ItemStack[] contents = new ItemStack[27];
        Utils.getItemsInContainerItem(s, contents);
        for (ItemStack c : contents) if (c != null && c.getItem() == Items.ELYTRA) return true;
        return false;
    }

    private int findShulkerSlot(boolean mustHaveElytra) {
        for (int i = 0; i < 36; i++) {
            if (failedSlots.contains(i)) continue;
            ItemStack s = mc.player.getInventory().getItem(i);
            if (!s.isEmpty() && (mustHaveElytra ? shulkerHasElytra(s) : isShulker(s))) return i;
        }
        return -1;
    }

    private int findItemSlot(Item item) {
        for (int i = 0; i < 36; i++) if (mc.player.getInventory().getItem(i).getItem() == item) return i;
        return -1;
    }

    private BlockPos findNearbyEnderChest() {
        BlockPos feet = mc.player.blockPosition();
        for (int dx = -4; dx <= 4; dx++) for (int dy = -2; dy <= 2; dy++) for (int dz = -4; dz <= 4; dz++) {
            BlockPos p = feet.offset(dx, dy, dz);
            if (mc.level.getBlockState(p).is(Blocks.ENDER_CHEST)) return p;
        }
        return null;
    }

    private static BlockPos findSpot() {
        BlockPos feet = mc.player.blockPosition();
        BlockPos best = null;
        int bd = Integer.MAX_VALUE;
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            if (dx == 0 && dz == 0) continue;
            BlockPos p = feet.offset(dx, 0, dz);
            BlockState here = mc.level.getBlockState(p);
            BlockState above = mc.level.getBlockState(p.above());
            BlockState below = mc.level.getBlockState(p.below());
            if (here.isAir() && above.isAir() && !below.isAir() && below.getFluidState().isEmpty()) {
                int d = dx * dx + dz * dz;
                if (d < bd) { bd = d; best = p; }
            }
        }
        return best;
    }

    // ── container job: (place) -> open -> take wanted stacks -> close -> (break) ──

    private static final class Job {
        enum S { TO_HOTBAR, PLACE, WAIT_PLACE, OPEN, LOOT, CLOSE, BREAK, PICKUP, DONE, FAILED }

        S s;
        int wait, tries, timer, looted, stuck, lastIdx = -1, hotbarSlot;
        BlockPos pos;
        final int invSlot;
        final Predicate<Block> targetBlock;
        final Predicate<ItemStack> wanted;
        final boolean breakAfter;
        final int maxLoot;

        /** Place the container from the inventory first. */
        Job(int invSlot, Predicate<Block> targetBlock, Predicate<ItemStack> wanted, boolean breakAfter, int maxLoot) {
            this.invSlot = invSlot;
            this.targetBlock = targetBlock;
            this.wanted = wanted;
            this.breakAfter = breakAfter;
            this.maxLoot = maxLoot;
            this.s = S.TO_HOTBAR;
        }

        /** Use a container that is already in the world. */
        Job(BlockPos existing, Predicate<ItemStack> wanted, boolean breakAfter, int maxLoot) {
            this.invSlot = -1;
            this.targetBlock = b -> true;
            this.wanted = wanted;
            this.breakAfter = breakAfter;
            this.maxLoot = maxLoot;
            this.pos = existing;
            this.s = S.OPEN;
        }

        boolean finished() { return s == S.DONE || s == S.FAILED; }
        boolean failed() { return s == S.FAILED; }

        private boolean isOpen() {
            AbstractContainerMenu m = mc.player.containerMenu;
            return m != mc.player.inventoryMenu && (m instanceof ShulkerBoxMenu || m instanceof ChestMenu);
        }

        void tick() {
            if (wait > 0) { wait--; return; }
            switch (s) {
                case TO_HOTBAR -> {
                    if (invSlot <= 8) hotbarSlot = invSlot;
                    else { hotbarSlot = 8; InvUtils.move().from(invSlot).toHotbar(8); wait = 4; }
                    s = S.PLACE;
                }
                case PLACE -> {
                    pos = findSpot();
                    if (pos == null) { s = S.FAILED; return; }
                    if (BlockUtils.place(pos, new FindItemResult(hotbarSlot, 1), true, 50, true, true, true)) { s = S.WAIT_PLACE; timer = 0; }
                    else if (++tries > 15) s = S.FAILED;
                }
                case WAIT_PLACE -> {
                    if (targetBlock.test(mc.level.getBlockState(pos).getBlock())) { s = S.OPEN; wait = 3; tries = 0; }
                    else if (++timer > 30) { timer = 0; s = ++tries > 5 ? S.FAILED : S.PLACE; }
                }
                case OPEN -> {
                    if (isOpen()) { s = S.LOOT; wait = 4; return; }
                    if (++tries > 6) { s = S.FAILED; return; }
                    BlockUtils.interact(new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false), InteractionHand.MAIN_HAND, true);
                    wait = 12;
                }
                case LOOT -> {
                    if (!isOpen()) { s = breakAfter ? S.BREAK : S.DONE; return; }
                    AbstractContainerMenu m = mc.player.containerMenu;
                    int n = m.slots.size() - 36;
                    int idx = -1;
                    if (looted < maxLoot) {
                        for (int i = 0; i < n; i++) {
                            ItemStack st = m.getSlot(i).getItem();
                            if (!st.isEmpty() && wanted.test(st)) { idx = i; break; }
                        }
                    }
                    if (idx < 0) { s = S.CLOSE; return; }
                    if (idx == lastIdx) { if (++stuck > 3) { s = S.CLOSE; return; } } else stuck = 0;
                    lastIdx = idx;
                    mc.gameMode.handleContainerInput(m.containerId, idx, 0, ContainerInput.QUICK_MOVE, mc.player);
                    looted++;
                    wait = 3;
                }
                case CLOSE -> {
                    mc.player.closeContainer();
                    wait = 5;
                    timer = 0;
                    s = breakAfter ? S.BREAK : S.DONE;
                }
                case BREAK -> {
                    BlockState st = mc.level.getBlockState(pos);
                    if (st.isAir()) { s = S.PICKUP; wait = 25; return; }
                    FindItemResult tool = InvUtils.findFastestTool(st);
                    if (tool.found() && tool.isHotbar()) InvUtils.swap(tool.slot(), false);
                    BlockUtils.breakBlock(pos, true);
                    if (++timer > 400) s = S.FAILED;
                }
                case PICKUP -> s = S.DONE; // dropped items land on the player's feet and are picked up automatically
                default -> {}
            }
        }
    }
}
