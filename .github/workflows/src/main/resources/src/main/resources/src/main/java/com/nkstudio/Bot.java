package com.nkstudio;

import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.api.trait.trait.Equipment;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

public class Bot {
    public enum Mode { MINER, PVP, IDLE }

    private static final Material[] PICKS = {
        Material.WOODEN_PICKAXE, Material.STONE_PICKAXE, Material.IRON_PICKAXE, Material.DIAMOND_PICKAXE };

    private final NKstudio plugin;
    public final String name;
    public final NPC npc;
    public Mode mode;
    private Block target;
    private int stuck = 0, tier = 0, broken = 0;
    private long lastAttack = 0;
    public double balance = 0;
    private final Map<Material, Integer> stash = new HashMap<>();
    private final Random rng = new Random();

    public Bot(NKstudio plugin, String name, NPC npc, Mode mode) {
        this.plugin = plugin; this.name = name; this.npc = npc; this.mode = mode;
        equip();
    }

    private void equip() {
        npc.getOrAddTrait(Equipment.class).set(Equipment.EquipmentSlot.HAND, new ItemStack(PICKS[tier]));
    }

    public int tier() { return tier; }

    public void tick() {
        if (!npc.isSpawned()) return;
        switch (mode) {
            case MINER -> mine();
            case PVP -> pvp();
            default -> {}
        }
    }

    // ---------- MINING ----------
    private void mine() {
        Location loc = npc.getEntity().getLocation();
        if (target == null || target.getType().isAir()) {
            target = findTarget(loc);
            stuck = 0;
            if (target == null) { wander(loc); return; }
        }
        Location tl = target.getLocation().add(0.5, 0, 0.5);
        if (loc.getWorld() != tl.getWorld()) { target = null; return; }
        if (loc.distanceSquared(tl) <= 9) {
            breakTarget();
        } else {
            if (!npc.getNavigator().isNavigating()) {
                npc.getNavigator().setTarget(tl);
                stuck++;
            }
            if (stuck > 8) {
                npc.teleport(tl.clone().add(0, 1, 0), org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN);
                stuck = 0;
            }
        }
    }

    private Block findTarget(Location c) {
        int r = plugin.getConfig().getInt("mining.radius", 12);
        Block bestOre = null, bestStone = null;
        double oreD = Double.MAX_VALUE, stoneD = Double.MAX_VALUE;
        for (int x = -r; x <= r; x++) for (int y = -6; y <= 6; y++) for (int z = -r; z <= r; z++) {
            Block b = c.getWorld().getBlockAt(c.getBlockX() + x, c.getBlockY() + y, c.getBlockZ() + z);
            Material m = b.getType();
            double d = x * x + y * y + z * z;
            if (m.name().endsWith("_ORE")) { if (d < oreD) { oreD = d; bestOre = b; } }
            else if (m == Material.STONE || m == Material.DEEPSLATE) { if (d < stoneD) { stoneD = d; bestStone = b; } }
        }
        return bestOre != null ? bestOre : bestStone;
    }

    private void breakTarget() {
        ItemStack tool = new ItemStack(PICKS[tier]);
        for (ItemStack drop : target.getDrops(tool)) stash.merge(drop.getType(), drop.getAmount(), Integer::sum);
        target.getWorld().playSound(target.getLocation(), Sound.BLOCK_STONE_BREAK, 1f, 1f);
        target.setType(Material.AIR);
        if (npc.getEntity() instanceof Player p) p.swingMainHand();
        target = null;
        if (++broken % plugin.getConfig().getInt("mining.sell-every-blocks", 15) == 0) { sellAll(); shop(); }
    }

    private void wander(Location from) {
        if (npc.getNavigator().isNavigating()) return;
        int dx = rng.nextInt(31) - 15, dz = rng.nextInt(31) - 15;
        Location t = from.clone().add(dx, 0, dz);
        t.setY(from.getWorld().getHighestBlockYAt(t) + 1);
        npc.getNavigator().setTarget(t);
    }

    // ---------- SELL / SHOP ----------
    public void sellAll() {
        ConfigurationSection prices = plugin.getConfig().getConfigurationSection("prices");
        double total = 0;
        for (var e : stash.entrySet()) total += prices == null ? 0 : prices.getDouble(e.getKey().name(), 0) * e.getValue();
        stash.clear();
        if (total <= 0) return;
        balance += total;
        if (plugin.economy() != null) plugin.economy().depositPlayer(name, total);
    }

    public void shop() {
        ConfigurationSection costs = plugin.getConfig().getConfigurationSection("pickaxe-costs");
        if (costs == null || tier >= PICKS.length - 1) return;
        double cost = costs.getDouble(PICKS[tier + 1].name(), Double.MAX_VALUE);
        if (balance >= cost) {
            balance -= cost;
            if (plugin.economy() != null) plugin.economy().withdrawPlayer(name, cost);
            tier++;
            equip();
        }
    }

    // ---------- PVP ----------
    private void pvp() {
        double range = plugin.getConfig().getDouble("pvp.range", 20);
        Entity self = npc.getEntity();
        Player nearest = null; double best = range * range;
        for (Player p : self.getWorld().getPlayers()) {
            if (net.citizensnpcs.api.CitizensAPI.getNPCRegistry().isNPC(p)) continue;
            if (p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE) continue;
            double d = p.getLocation().distanceSquared(self.getLocation());
            if (d < best) { best = d; nearest = p; }
        }
        if (nearest == null) { wander(self.getLocation()); return; }
        npc.getNavigator().setTarget(nearest, true);
        long now = System.currentTimeMillis();
        if (best <= 9 && now - lastAttack >= plugin.getConfig().getLong("pvp.attack-delay-ms", 600)) {
            lastAttack = now;
            nearest.damage(plugin.getConfig().getDouble("pvp.damage", 4.0), self);
            if (self instanceof Player p) p.swingMainHand();
        }
    }

    public String info() {
        return name + " | mode=" + mode + " | pickaxe=" + PICKS[tier].name() + " | money=" + String.format("%.1f", balance);
    }
    }
