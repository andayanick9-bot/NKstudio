package com.nkstudio;

import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public class NKstudio extends JavaPlugin implements Listener, TabExecutor {
    private final Map<String, Bot> bots = new LinkedHashMap<>();
    private Economy econ;

    public Economy economy() { return econ; }

    @Override public void onEnable() {
        saveDefaultConfig();
        if (Bukkit.getPluginManager().getPlugin("Vault") != null) {
            RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
            if (rsp != null) econ = rsp.getProvider();
        }
        getCommand("bot").setExecutor(this);
        getCommand("bot").setTabCompleter(this);
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, () -> bots.values().forEach(Bot::tick), 20L, 10L);
    }

    @Override public void onDisable() { removeAll(); }

    @EventHandler public void onPing(PaperServerListPingEvent e) {
        if (getConfig().getBoolean("show-in-server-list", true))
            e.setNumPlayers(e.getNumPlayers() + bots.size());
    }

    private Bot spawn(String name, Player at, Bot.Mode mode) {
        NPC npc = CitizensAPI.getNPCRegistry().createNPC(EntityType.PLAYER, name);
        npc.spawn(at.getLocation());
        Bot b = new Bot(this, name, npc, mode);
        bots.put(name.toLowerCase(), b);
        return b;
    }

    private void remove(Bot b) { b.npc.destroy(); bots.remove(b.name.toLowerCase()); }
    private void removeAll() { new ArrayList<>(bots.values()).forEach(this::remove); }

    private Bot.Mode parseMode(String s, Bot.Mode def) {
        try { return Bot.Mode.valueOf(s.toUpperCase()); } catch (Exception e) { return def; }
    }

    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 0) { s.sendMessage("§e/bot spawn <name> [miner|pvp|idle] | spawnmany <prefix> <count> [mode] | remove <name> | removeall | list | mode <name> <mode> | info <name>"); return true; }
        int max = getConfig().getInt("max-bots", 20);
        switch (a[0].toLowerCase()) {
            case "spawn" -> {
                if (!(s instanceof Player p) || a.length < 2) { s.sendMessage("§cPlayer lang ang pwede. /bot spawn <name> [mode]"); return true; }
                if (bots.size() >= max) { s.sendMessage("§cMax bots na (" + max + ")."); return true; }
                if (bots.containsKey(a[1].toLowerCase())) { s.sendMessage("§cMay bot na may ganyang pangalan."); return true; }
                spawn(a[1], p, a.length > 2 ? parseMode(a[2], Bot.Mode.MINER) : Bot.Mode.MINER);
                s.sendMessage("§aNag-spawn ang bot §f" + a[1]);
            }
            case "spawnmany" -> {
                if (!(s instanceof Player p) || a.length < 3) { s.sendMessage("§c/bot spawnmany <prefix> <count> [mode]"); return true; }
                int n; try { n = Integer.parseInt(a[2]); } catch (Exception e) { s.sendMessage("§cNumber ang count."); return true; }
                Bot.Mode m = a.length > 3 ? parseMode(a[3], Bot.Mode.MINER) : Bot.Mode.MINER;
                int made = 0;
                for (int i = 1; i <= n && bots.size() < max; i++) {
                    String nm = a[1] + i;
                    if (bots.containsKey(nm.toLowerCase())) continue;
                    spawn(nm, p, m); made++;
                }
                s.sendMessage("§aNag-spawn ng " + made + " bots.");
            }
            case "remove" -> {
                Bot b = a.length > 1 ? bots.get(a[1].toLowerCase()) : null;
                if (b == null) { s.sendMessage("§cWalang ganyang bot."); return true; }
                remove(b); s.sendMessage("§aTinanggal si " + b.name);
            }
            case "removeall" -> { int n = bots.size(); removeAll(); s.sendMessage("§aTinanggal lahat (" + n + ")."); }
            case "list" -> {
                if (bots.isEmpty()) s.sendMessage("§7Walang bots.");
                bots.values().forEach(b -> s.sendMessage("§f- " + b.info()));
            }
            case "mode" -> {
                Bot b = a.length > 2 ? bots.get(a[1].toLowerCase()) : null;
                if (b == null) { s.sendMessage("§c/bot mode <name> <miner|pvp|idle>"); return true; }
                b.mode = parseMode(a[2], b.mode);
                s.sendMessage("§a" + b.name + " ay " + b.mode + " na.");
            }
            case "info" -> {
                Bot b = a.length > 1 ? bots.get(a[1].toLowerCase()) : null;
                s.sendMessage(b == null ? "§cWalang ganyang bot." : "§f" + b.info());
            }
            default -> s.sendMessage("§cHindi kilalang subcommand.");
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 1) return List.of("spawn", "spawnmany", "remove", "removeall", "list", "mode", "info");
        if (a.length == 2 && List.of("remove", "mode", "info").contains(a[0].toLowerCase()))
            return bots.values().stream().map(b -> b.name).toList();
        if ((a.length == 3 && (a[0].equalsIgnoreCase("spawn") || a[0].equalsIgnoreCase("mode")))
            || (a.length == 4 && a[0].equalsIgnoreCase("spawnmany"))) return List.of("miner", "pvp", "idle");
        return List.of();
    }
                  }
