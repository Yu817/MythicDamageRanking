package com.helloyu.mythicdamageranking.commands;

import com.helloyu.mythicdamageranking.MythicDamageRanking;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 插件主指令處理器
 */
public class MainCommand implements CommandExecutor, TabCompleter {

    private final MythicDamageRanking plugin;
    private final List<String> subCommands = Arrays.asList("reload", "stats", "help");

    public MainCommand(MythicDamageRanking plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            showHelp(sender);
            return true;
        }

        String subCommand = args[0].toLowerCase();

        switch (subCommand) {
            case "reload" -> handleReload(sender);
            case "stats" -> handleStats(sender);
            case "help" -> showHelp(sender);
            default -> {
                sender.sendMessage(ChatColor.RED + "未知的子指令。使用 /" + label + " help 查看幫助。");
            }
        }

        return true;
    }

    private void handleReload(CommandSender sender) {
        if (!sender.hasPermission("mythicdamageranking.admin")) {
            sender.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return;
        }

        plugin.reload();
        sender.sendMessage(plugin.getConfigManager().getMessage("reload-success"));
    }

    private void handleStats(CommandSender sender) {
        if (!sender.hasPermission("mythicdamageranking.stats")) {
            sender.sendMessage(plugin.getConfigManager().getMessage("no-permission"));
            return;
        }

        sender.sendMessage(ChatColor.GOLD + "=== MythicDamageRanking 統計 ===");
        sender.sendMessage(ChatColor.YELLOW + "追蹤中的怪物: " + ChatColor.WHITE +
                plugin.getDamageTracker().getTrackedMobCount());
        sender.sendMessage(ChatColor.YELLOW + "活躍的浮字: " + ChatColor.WHITE +
                plugin.getHologramManager().getActiveHologramCount());
        sender.sendMessage(ChatColor.YELLOW + "MythicMobs: " + ChatColor.WHITE +
                (plugin.isMythicMobsEnabled() ? ChatColor.GREEN + "已連接" : ChatColor.RED + "未連接"));
        sender.sendMessage(ChatColor.YELLOW + "DecentHolograms: " + ChatColor.WHITE +
                (plugin.isDecentHologramsEnabled() ? ChatColor.GREEN + "已連接"
                        : ChatColor.GRAY + "未安裝（使用原生 Text Display）"));
        sender.sendMessage(ChatColor.YELLOW + "除錯模式: " + ChatColor.WHITE +
                (plugin.isDebug() ? ChatColor.GREEN + "開啟" : ChatColor.GRAY + "關閉"));
    }

    private void showHelp(CommandSender sender) {
        sender.sendMessage(ChatColor.GOLD + "=== MythicDamageRanking 幫助 ===");
        sender.sendMessage(ChatColor.YELLOW + "/mdr reload" + ChatColor.GRAY + " - 重新載入設定檔");
        sender.sendMessage(ChatColor.YELLOW + "/mdr stats" + ChatColor.GRAY + " - 顯示插件統計");
        sender.sendMessage(ChatColor.YELLOW + "/mdr help" + ChatColor.GRAY + " - 顯示此幫助訊息");
        sender.sendMessage("");
        sender.sendMessage(ChatColor.GRAY + "版本: " + plugin.getDescription().getVersion());
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return subCommands.stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());
        }
        return new ArrayList<>();
    }
}
