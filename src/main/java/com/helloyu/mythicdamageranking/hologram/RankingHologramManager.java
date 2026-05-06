package com.helloyu.mythicdamageranking.hologram;

import com.helloyu.mythicdamageranking.MythicDamageRanking;
import com.helloyu.mythicdamageranking.config.ConfigManager;
import com.helloyu.mythicdamageranking.damage.DamageEntry;
import eu.decentsoftware.holograms.api.DHAPI;
import eu.decentsoftware.holograms.api.holograms.Hologram;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

/**
 * 排行榜浮字管理器
 * 支援 DecentHolograms 和原生 Text Display
 */
public class RankingHologramManager {

    private final MythicDamageRanking plugin;

    // 活躍的浮字 (使用 DecentHolograms)
    private final Map<String, Hologram> activeHolograms;

    // 活躍的原生 Text Display
    private final Map<UUID, TextDisplay> activeTextDisplays;

    // 移除任務
    private final Map<String, BukkitTask> removalTasks;

    public RankingHologramManager(MythicDamageRanking plugin) {
        this.plugin = plugin;
        this.activeHolograms = new HashMap<>();
        this.activeTextDisplays = new HashMap<>();
        this.removalTasks = new HashMap<>();
    }

    /**
     * 在指定位置創建傷害排行榜浮字
     * 
     * @param location    顯示位置
     * @param mobName     怪物名稱
     * @param ranking     傷害排行榜
     * @param totalDamage 總傷害值
     */
    /**
     * 在指定位置創建傷害排行榜浮字
     * 
     * @param location        顯示位置
     * @param mobName         怪物名稱
     * @param ranking         傷害排行榜
     * @param totalDamage     總傷害值
     * @param distributedLoot 分配的掉落物（如果有的話）
     */
    public void createRankingHologram(Location location, String mobName, List<DamageEntry> ranking,
            double totalDamage, Map<UUID, List<ItemStack>> distributedLoot) {
        ConfigManager cm = plugin.getConfigManager();

        if (!cm.isHologramEnabled())
            return;

        // 調整位置高度
        Location holoLocation = location.clone().add(0, cm.getHologramYOffset(), 0);

        // 構建浮字內容
        List<String> lines = buildHologramLines(mobName, ranking, totalDamage, distributedLoot);

        if (plugin.isDecentHologramsEnabled()) {
            createDecentHologram(holoLocation, mobName, lines);
        } else {
            createTextDisplay(holoLocation, mobName, lines);
        }
    }

    /**
     * 構建浮字內容行
     */
    private List<String> buildHologramLines(String mobName, List<DamageEntry> ranking, double totalDamage,
            Map<UUID, List<ItemStack>> distributedLoot) {
        ConfigManager cm = plugin.getConfigManager();
        List<String> lines = new ArrayList<>();

        // 標題
        lines.add(cm.getHologramHeader().replace("{mob}", mobName));
        lines.add(""); // 空行

        // 排行榜內容
        int maxDisplay = Math.min(ranking.size(), cm.getHologramMaxDisplay());
        for (int i = 0; i < maxDisplay; i++) {
            DamageEntry entry = ranking.get(i);
            double percent = entry.getPercentage(totalDamage);

            // 獲取掉落物顯示字串
            String lootDisplay = "";
            if (distributedLoot != null && distributedLoot.containsKey(entry.getPlayerUuid())) {
                lootDisplay = formatLootList(distributedLoot.get(entry.getPlayerUuid()));
            }

            String line = cm.getHologramFormat()
                    .replace("{rank}", String.valueOf(i + 1))
                    .replace("{player}", entry.getPlayerName())
                    .replace("{damage}", formatDamage(entry.getTotalDamage()))
                    .replace("{percent}", String.format("%.1f", percent))
                    .replace("{loot}", lootDisplay);

            lines.add(line);
        }

        // 如果有更多玩家
        if (ranking.size() > maxDisplay) {
            lines.add("§7... 還有 " + (ranking.size() - maxDisplay) + " 位玩家");
        }

        return lines;
    }

    /**
     * 格式化掉落物列表
     */
    private String formatLootList(List<ItemStack> loot) {
        if (loot == null || loot.isEmpty())
            return "";

        Map<String, Integer> counts = new HashMap<>();
        for (ItemStack item : loot) {
            String name = getItemDisplayName(item);
            int amount = item.getAmount();
            counts.put(name, counts.getOrDefault(name, 0) + amount);
        }

        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            // 簡化顯示：只顯示物品名稱和數量，用括號包起來，例如 (鑽石x2)
            parts.add(entry.getKey() + "x" + entry.getValue());
        }

        return "§e" + String.join(", ", parts);
    }

    private String getItemDisplayName(org.bukkit.inventory.ItemStack item) {
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            return item.getItemMeta().getDisplayName();
        }
        String typeName = item.getType().name().toLowerCase().replace("_", " ");
        // 簡單的首字母大寫處理
        StringBuilder sb = new StringBuilder();
        for (String s : typeName.split(" ")) {
            if (s.length() > 0) {
                sb.append(Character.toUpperCase(s.charAt(0))).append(s.substring(1)).append(" ");
            }
        }
        return "§f" + sb.toString().trim();
    }

    /**
     * 使用 DecentHolograms 創建浮字
     */
    private void createDecentHologram(Location location, String mobName, List<String> lines) {
        String holoId = "mdr_" + System.currentTimeMillis();

        try {
            Hologram hologram = DHAPI.createHologram(holoId, location, false, lines);
            activeHolograms.put(holoId, hologram);

            // 設定自動移除
            scheduleRemoval(holoId, plugin.getConfigManager().getHologramDuration());

            plugin.debug("已創建 DecentHolograms 浮字: " + holoId);
        } catch (Exception e) {
            plugin.getLogger().warning("創建 DecentHolograms 浮字失敗: " + e.getMessage());
        }
    }

    /**
     * 使用原生 Text Display 創建浮字
     */
    private void createTextDisplay(Location location, String mobName, List<String> lines) {
        try {
            TextDisplay textDisplay = location.getWorld().spawn(location, TextDisplay.class, display -> {
                // 合併所有行為單一文字
                String text = String.join("\n", lines);
                display.setText(text);
                display.setBillboard(Display.Billboard.CENTER);
                display.setAlignment(TextDisplay.TextAlignment.CENTER);
                display.setSeeThrough(false);
                display.setShadowed(true);
                display.setBackgroundColor(org.bukkit.Color.fromARGB(180, 0, 0, 0));
            });

            UUID displayId = textDisplay.getUniqueId();
            activeTextDisplays.put(displayId, textDisplay);

            // 設定自動移除
            String taskId = "text_" + displayId.toString();
            scheduleRemoval(taskId, plugin.getConfigManager().getHologramDuration(), displayId);

            plugin.debug("已創建原生 Text Display: " + displayId);
        } catch (Exception e) {
            plugin.getLogger().warning("創建 Text Display 失敗: " + e.getMessage());
        }
    }

    /**
     * 排程移除 DecentHolograms 浮字
     */
    private void scheduleRemoval(String holoId, int seconds) {
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            removeHologram(holoId);
        }, seconds * 20L);

        removalTasks.put(holoId, task);
    }

    /**
     * 排程移除原生 Text Display
     */
    private void scheduleRemoval(String taskId, int seconds, UUID displayId) {
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            removeTextDisplay(displayId);
        }, seconds * 20L);

        removalTasks.put(taskId, task);
    }

    /**
     * 移除 DecentHolograms 浮字
     */
    public void removeHologram(String holoId) {
        Hologram hologram = activeHolograms.remove(holoId);
        if (hologram != null) {
            try {
                DHAPI.removeHologram(holoId);
                plugin.debug("已移除 DecentHolograms 浮字: " + holoId);
            } catch (Exception e) {
                plugin.getLogger().warning("移除浮字失敗: " + e.getMessage());
            }
        }

        BukkitTask task = removalTasks.remove(holoId);
        if (task != null) {
            task.cancel();
        }
    }

    /**
     * 移除原生 Text Display
     */
    public void removeTextDisplay(UUID displayId) {
        TextDisplay display = activeTextDisplays.remove(displayId);
        if (display != null && display.isValid()) {
            display.remove();
            plugin.debug("已移除 Text Display: " + displayId);
        }

        String taskId = "text_" + displayId.toString();
        BukkitTask task = removalTasks.remove(taskId);
        if (task != null) {
            task.cancel();
        }
    }

    /**
     * 移除所有浮字
     */
    public void removeAllHolograms() {
        // 移除所有 DecentHolograms
        for (String holoId : new ArrayList<>(activeHolograms.keySet())) {
            try {
                DHAPI.removeHologram(holoId);
            } catch (Exception ignored) {
            }
        }
        activeHolograms.clear();

        // 移除所有 Text Display
        for (TextDisplay display : activeTextDisplays.values()) {
            if (display != null && display.isValid()) {
                display.remove();
            }
        }
        activeTextDisplays.clear();

        // 取消所有移除任務
        for (BukkitTask task : removalTasks.values()) {
            if (task != null) {
                task.cancel();
            }
        }
        removalTasks.clear();

        plugin.debug("已清除所有浮字");
    }

    /**
     * 格式化傷害值顯示
     */
    private String formatDamage(double damage) {
        if (damage >= 1000000) {
            return String.format("%.1fM", damage / 1000000);
        } else if (damage >= 1000) {
            return String.format("%.1fK", damage / 1000);
        } else {
            return String.format("%.0f", damage);
        }
    }

    /**
     * 獲取活躍的浮字數量
     */
    public int getActiveHologramCount() {
        return activeHolograms.size() + activeTextDisplays.size();
    }
}
