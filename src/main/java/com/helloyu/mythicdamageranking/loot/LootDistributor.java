package com.helloyu.mythicdamageranking.loot;

import com.helloyu.mythicdamageranking.MythicDamageRanking;
import com.helloyu.mythicdamageranking.config.ConfigManager;
import com.helloyu.mythicdamageranking.config.ConfigManager.ThresholdConfig;
import com.helloyu.mythicdamageranking.damage.DamageEntry;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.FixedMetadataValue;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 掉落物分配器
 * 根據傷害排行決定玩家獲得的掉落物
 */
public class LootDistributor {

    private final MythicDamageRanking plugin;

    public LootDistributor(MythicDamageRanking plugin) {
        this.plugin = plugin;
    }

    /**
     * 分配掉落物給所有參與者
     * 掉落物從共享池中分配，不會重複
     * 
     * @param mobInternalName MythicMobs 內部名稱
     * @param deathLocation   死亡位置
     * @param ranking         傷害排行榜
     * @param totalDamage     總傷害
     * @param originalDrops   原始掉落物列表
     */
    /**
     * 分配掉落物給所有參與者
     * 採用輪流分配機制（Round Robin）確保公平性
     * 
     * @param mobInternalName MythicMobs 內部名稱
     * @param deathLocation   死亡位置
     * @param ranking         傷害排行榜
     * @param totalDamage     總傷害
     * @param originalDrops   原始掉落物列表
     * @return 每個玩家獲得的掉落物列表
     */
    public Map<UUID, List<ItemStack>> distributeLoot(String mobInternalName, Location deathLocation,
            List<DamageEntry> ranking, double totalDamage,
            List<ItemStack> originalDrops) {

        if (ranking.isEmpty() || originalDrops.isEmpty()) {
            plugin.debug("排行榜或掉落物為空，跳過分配");
            return new HashMap<>();
        }

        ConfigManager cm = plugin.getConfigManager();
        Map<String, ThresholdConfig> thresholds = cm.getThresholdsForMob(mobInternalName);

        // 1. 建立掉落物池（可用的物品）
        List<ItemStack> lootPool = new ArrayList<>(originalDrops);
        Collections.shuffle(lootPool); // 打亂順序確保公平

        plugin.debug("開始分配掉落物，池中共 " + lootPool.size() + " 件物品");

        // 2. 計算每個玩家的獲取資格（最大可獲取數量）
        Map<UUID, Integer> playerCaps = new HashMap<>();
        Map<UUID, LootResult> playerResults = new HashMap<>();
        List<DamageEntry> qualifiedPlayers = new ArrayList<>();

        for (int i = 0; i < ranking.size(); i++) {
            DamageEntry entry = ranking.get(i);
            Player player = Bukkit.getPlayer(entry.getPlayerUuid());

            if (player == null || !player.isOnline()) {
                continue;
            }

            double damagePercent = entry.getPercentage(totalDamage);
            // 這裡傳入 Integer.MAX_VALUE 因為我們稍後才分配，不限制在池子大小
            LootResult result = calculateLoot(thresholds, damagePercent, i == 0, Integer.MAX_VALUE);

            playerResults.put(entry.getPlayerUuid(), result);

            if (result.shouldReceiveLoot() && result.getItemCount() > 0) {
                playerCaps.put(entry.getPlayerUuid(), result.getItemCount());
                qualifiedPlayers.add(entry);
                plugin.debug("玩家 " + entry.getPlayerName() + " 符合資格，最大可獲取: " + result.getItemCount());
            } else {
                // 發送失敗訊息
                if (result.getFailReason() == LootResult.FailReason.THRESHOLD) {
                    player.sendMessage(cm.getMessage("no-loot-threshold"));
                } else {
                    player.sendMessage(cm.getMessage("no-loot-unlucky"));
                }
            }
        }

        // 3. 輪流分配（Round Robin）
        Map<UUID, List<ItemStack>> distributedLoot = new HashMap<>();
        for (DamageEntry entry : qualifiedPlayers) {
            distributedLoot.put(entry.getPlayerUuid(), new ArrayList<>());
        }

        boolean itemDistributed = true;
        while (itemDistributed && !lootPool.isEmpty()) {
            itemDistributed = false;

            for (DamageEntry entry : qualifiedPlayers) {
                if (lootPool.isEmpty())
                    break;

                UUID uuid = entry.getPlayerUuid();
                List<ItemStack> currentLoot = distributedLoot.get(uuid);
                int cap = playerCaps.get(uuid);

                if (currentLoot.size() < cap) {
                    // 分配一個物品
                    currentLoot.add(lootPool.remove(0));
                    itemDistributed = true;
                }
            }
        }

        // 4. 發放物品和訊息
        for (DamageEntry entry : qualifiedPlayers) {
            UUID uuid = entry.getPlayerUuid();
            List<ItemStack> loot = distributedLoot.get(uuid);
            Player player = Bukkit.getPlayer(uuid);

            if (player != null && !loot.isEmpty()) {
                giveOrDropLoot(player, deathLocation, loot);

                String lootString = formatLootList(loot);
                player.sendMessage(cm.getMessage("loot-received")
                        .replace("{count}", String.valueOf(loot.size()))
                        .replace("{items}", lootString));

                plugin.debug("玩家 " + entry.getPlayerName() + " 最終獲得: " + lootString);
            } else if (player != null) {
                plugin.debug("玩家 " + entry.getPlayerName() + " 雖有資格但因池子耗盡未獲得物品");
                // 可以選擇發送一個訊息說明物品已分完
            }
        }

        // 5. 如果還有剩餘的掉落物（沒人搶到或沒人有資格），掉落在死亡位置讓任何人撿取
        if (!lootPool.isEmpty()) {
            plugin.debug("剩餘 " + lootPool.size() + " 件掉落物無人領取，公開掉落");
            for (ItemStack item : lootPool) {
                dropItemPublic(deathLocation, item);
            }
        }

        return distributedLoot;
    }

    /**
     * 格式化掉落物列表為字串
     * 例如：鑽石 x2, 黃金 x5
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
            parts.add(entry.getKey() + " x" + entry.getValue());
        }

        return String.join(", ", parts);
    }

    /**
     * 從池中取出指定數量的物品
     */
    private List<ItemStack> takeFromPool(List<ItemStack> pool, int count) {
        List<ItemStack> taken = new ArrayList<>();
        for (int i = 0; i < count && !pool.isEmpty(); i++) {
            taken.add(pool.remove(0));
        }
        return taken;
    }

    /**
     * 公開掉落物品（無擁有者限制）
     */
    private void dropItemPublic(Location location, ItemStack item) {
        Item droppedItem = location.getWorld().dropItemNaturally(location, item);
        applyItemEffects(droppedItem, item);
    }

    /**
     * 計算玩家應得的掉落物數量
     */
    private LootResult calculateLoot(Map<String, ThresholdConfig> thresholds,
            double damagePercent, boolean isTopDamager,
            int maxDrops) {
        ConfigManager cm = plugin.getConfigManager();

        // 找到玩家符合的最高門檻
        ThresholdConfig matchedThreshold = null;
        for (ThresholdConfig tc : thresholds.values()) {
            if (damagePercent >= tc.getMinDamagePercent()) {
                if (matchedThreshold == null || tc.getMinDamagePercent() > matchedThreshold.getMinDamagePercent()) {
                    matchedThreshold = tc;
                }
            }
        }

        if (matchedThreshold == null) {
            // 未達任何門檻
            return new LootResult(false, 0, LootResult.FailReason.THRESHOLD);
        }

        // 計算基礎獲取數量
        int baseItems = matchedThreshold.getMaxItems();
        double dropChance = matchedThreshold.getDropChance();

        // 第一名額外獎勵
        if (isTopDamager && cm.isTopDamagerBonusEnabled()) {
            baseItems += cm.getTopDamagerBonusItems();
            if (cm.isTopDamagerGuaranteedDrop()) {
                dropChance = 100.0;
            }
        }

        // 機率判定
        if (!roll(dropChance)) {
            return new LootResult(false, 0, LootResult.FailReason.PROBABILITY);
        }

        // 確保不超過最大掉落物數量
        int finalItems = Math.min(baseItems, maxDrops);

        return new LootResult(true, finalItems, LootResult.FailReason.NONE);
    }

    /**
     * 從掉落物列表中隨機選取指定數量
     */
    private List<ItemStack> selectRandomLoot(List<ItemStack> originalDrops, int count) {
        if (count >= originalDrops.size()) {
            // 全拿
            return new ArrayList<>(originalDrops);
        }

        List<ItemStack> available = new ArrayList<>(originalDrops);
        Collections.shuffle(available);

        List<ItemStack> selected = new ArrayList<>();
        for (int i = 0; i < count && i < available.size(); i++) {
            selected.add(available.get(i).clone());
        }

        return selected;
    }

    /**
     * 給予玩家掉落物或掉落在地上
     */
    private void giveOrDropLoot(Player player, Location dropLocation, List<ItemStack> loot) {
        ConfigManager cm = plugin.getConfigManager();

        for (ItemStack item : loot) {
            if (cm.isDirectToInventory()) {
                // 直接加入背包
                Map<Integer, ItemStack> remaining = player.getInventory().addItem(item);
                // 如果背包滿了，掉落在玩家位置
                for (ItemStack leftover : remaining.values()) {
                    dropItemWithPriority(player, player.getLocation(), leftover);
                }
            } else {
                // 掉落在怪物死亡位置
                dropItemWithPriority(player, dropLocation, item);
            }
        }
    }

    /**
     * 掉落物品並設定專屬撿取
     */
    private void dropItemWithPriority(Player owner, Location location, ItemStack item) {
        ConfigManager cm = plugin.getConfigManager();

        Item droppedItem = location.getWorld().dropItemNaturally(location, item);

        // 設定物品名稱顯示和發光效果
        applyItemEffects(droppedItem, item);

        if (cm.isPickupPriority()) {
            // 先設定較長的撿取延遲，防止在設定 metadata 前被撿取
            droppedItem.setPickupDelay(Integer.MAX_VALUE);

            // 設定擁有者標記
            droppedItem.setMetadata("mdr_owner", new FixedMetadataValue(plugin, owner.getUniqueId().toString()));

            plugin.debug("設定掉落物擁有者: " + owner.getName() + " UUID: " + owner.getUniqueId());

            // 下一個 tick 再開放撿取（確保 metadata 已設定）
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (droppedItem.isValid()) {
                    droppedItem.setPickupDelay(0);
                }
            }, 1L);

            // 設定專屬撿取時間結束後清除標記
            int duration = cm.getPickupDuration();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (droppedItem.isValid()) {
                    droppedItem.removeMetadata("mdr_owner", plugin);
                    plugin.debug("掉落物擁有者標記已移除，現在任何人都可以撿取");
                }
            }, duration * 20L);
        }
    }

    /**
     * 為掉落物套用視覺效果（名稱顯示+發光）
     */
    private void applyItemEffects(Item droppedItem, ItemStack item) {
        ConfigManager cm = plugin.getConfigManager();

        // 啟用發光效果
        if (cm.isDropGlowEnabled()) {
            droppedItem.setGlowing(true);
        }

        // 顯示物品名稱
        if (cm.isDropNameEnabled()) {
            String itemName = getItemDisplayName(item);
            droppedItem.setCustomName(itemName);
            droppedItem.setCustomNameVisible(true);
        }
    }

    /**
     * 獲取物品的顯示名稱
     */
    private String getItemDisplayName(ItemStack item) {
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            return item.getItemMeta().getDisplayName();
        }
        // 如果沒有自訂名稱，使用物品類型名稱
        String typeName = item.getType().name().toLowerCase().replace("_", " ");
        // 首字母大寫
        return org.bukkit.ChatColor.WHITE + capitalize(typeName);
    }

    /**
     * 首字母大寫
     */
    private String capitalize(String str) {
        if (str == null || str.isEmpty())
            return str;
        String[] words = str.split(" ");
        StringBuilder result = new StringBuilder();
        for (String word : words) {
            if (!word.isEmpty()) {
                result.append(Character.toUpperCase(word.charAt(0)))
                        .append(word.substring(1))
                        .append(" ");
            }
        }
        return result.toString().trim();
    }

    /**
     * 機率判定
     */
    private boolean roll(double chance) {
        return ThreadLocalRandom.current().nextDouble() * 100.0 < chance;
    }

    /**
     * 掉落物計算結果
     */
    private static class LootResult {
        private final boolean shouldReceive;
        private final int itemCount;
        private final FailReason failReason;

        public enum FailReason {
            NONE, // 沒有失敗
            THRESHOLD, // 未達門檻
            PROBABILITY // 機率判定失敗
        }

        public LootResult(boolean shouldReceive, int itemCount, FailReason failReason) {
            this.shouldReceive = shouldReceive;
            this.itemCount = itemCount;
            this.failReason = failReason;
        }

        public boolean shouldReceiveLoot() {
            return shouldReceive;
        }

        public int getItemCount() {
            return itemCount;
        }

        public FailReason getFailReason() {
            return failReason;
        }
    }
}
