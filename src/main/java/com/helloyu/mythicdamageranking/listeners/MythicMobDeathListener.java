package com.helloyu.mythicdamageranking.listeners;

import com.helloyu.mythicdamageranking.MythicDamageRanking;
import com.helloyu.mythicdamageranking.damage.DamageEntry;
import com.helloyu.mythicdamageranking.damage.DamageTracker;
import io.lumine.mythic.api.mobs.MythicMob;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.events.MythicMobDeathEvent;
import io.lumine.mythic.core.mobs.ActiveMob;
import io.lumine.mythic.core.spawning.spawners.MythicSpawner;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * MythicMobs 死亡事件監聽器
 * 處理傷害排行榜顯示和掉落物分配
 */
public class MythicMobDeathListener implements Listener {

    private final MythicDamageRanking plugin;

    public MythicMobDeathListener(MythicDamageRanking plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMythicMobDeath(MythicMobDeathEvent event) {
        ActiveMob activeMob = event.getMob();
        MythicMob mythicMob = activeMob.getType();
        Entity entity = BukkitAdapter.adapt(activeMob.getEntity());
        UUID mobUuid = entity.getUniqueId();
        Location deathLocation = entity.getLocation();
        String mobInternalName = mythicMob.getInternalName();

        // 獲取生怪點名稱並檢查是否啟用完整功能
        String spawnerName = activeMob.getSpawner() != null ? activeMob.getSpawner().getName() : null;
        boolean isEnabledSpawner = spawnerName != null && plugin.getConfigManager().isSpawnerEnabled(spawnerName);

        if (isEnabledSpawner) {
            // ====== 啟用的生怪點：完整功能 ======
            handleEnabledMobDeath(event, mobUuid, mobInternalName, deathLocation, mythicMob);
        } else {
            // ====== 未啟用的生怪點/怪物：只套用專屬撿取 ======
            handleNonEnabledMobDeath(event, deathLocation);
        }
    }

    /**
     * 處理啟用的怪物死亡（完整功能：排行榜+掉落分配）
     */
    private void handleEnabledMobDeath(MythicMobDeathEvent event, UUID mobUuid,
            String mobInternalName, Location deathLocation, MythicMob mythicMob) {
        DamageTracker tracker = plugin.getDamageTracker();

        // 檢查是否有傷害記錄
        if (!tracker.hasDamageRecord(mobUuid)) {
            plugin.debug("怪物 " + mobInternalName + " 沒有傷害記錄，跳過處理");
            return;
        }

        double totalDamage = tracker.getTotalDamage(mobUuid);
        List<DamageEntry> ranking = tracker.getRanking(mobUuid);

        plugin.debug("怪物 " + mobInternalName + " 死亡，總傷害: " + totalDamage + "，參與者: " + ranking.size());

        // 1. 處理掉落物分配 (先做，才能在排行榜顯示)
        Map<UUID, List<ItemStack>> distributedLoot = new HashMap<>();

        if (plugin.getConfigManager().isCancelVanillaDrops()) {
            // 獲取原始掉落物
            List<ItemStack> originalDrops = new ArrayList<>(event.getDrops());

            // 取消原始掉落
            event.getDrops().clear();

            plugin.debug("取消原始掉落，共 " + originalDrops.size() + " 件物品將重新分配");

            // 分配掉落物
            if (!originalDrops.isEmpty()) {
                distributedLoot = plugin.getLootDistributor().distributeLoot(
                        mobInternalName,
                        deathLocation,
                        ranking,
                        totalDamage,
                        originalDrops);
            }
        }

        // 2. 顯示傷害排行榜浮字
        plugin.getHologramManager().createRankingHologram(
                deathLocation,
                mythicMob.getDisplayName().get(),
                ranking,
                totalDamage,
                distributedLoot);

        // 3. 清除傷害記錄
        tracker.clearMob(mobUuid);

        // 4. 重置生怪點冷卻 (如果啟用 cooldown-after-death) + 標記怪物已死亡
        if (event.getMob().getSpawner() != null) {
            MythicSpawner spawner = event.getMob().getSpawner();
            String spawnerName = spawner.getName();

            // ★ 標記該生怪點的怪物已死亡
            if (plugin.getRespawnTimerManager() != null) {
                plugin.getRespawnTimerManager().markMobDead(spawnerName);
            }

            // 重置冷卻時間
            if (plugin.getConfigManager().isRespawnTimerCooldownAfterDeath()) {
                try {
                    spawner.setRemainingCooldownSeconds(spawner.getCooldownSeconds());
                    plugin.debug("已重置生怪點 " + spawnerName + " 的冷卻時間: " + spawner.getCooldownSeconds() + " 秒");
                } catch (Exception e) {
                    plugin.getLogger().warning("重置生怪點冷卻時間時發生錯誤: " + e.getMessage());
                }
            }
        }
    }

    /**
     * 處理未啟用的怪物死亡（只套用專屬撿取給擊殺者）
     */
    private void handleNonEnabledMobDeath(MythicMobDeathEvent event, Location deathLocation) {
        // 只有啟用專屬撿取時才處理
        if (!plugin.getConfigManager().isPickupPriority()) {
            return;
        }

        // 獲取擊殺者
        Entity killerEntity = event.getKiller();
        if (!(killerEntity instanceof Player killer)) {
            return;
        }

        // 獲取原始掉落物，設定專屬撿取後重新掉落
        List<ItemStack> originalDrops = new ArrayList<>(event.getDrops());
        if (originalDrops.isEmpty()) {
            return;
        }

        // 清除原始掉落
        event.getDrops().clear();

        // 重新掉落並設定專屬撿取
        for (ItemStack item : originalDrops) {
            dropItemWithPickupPriority(killer, deathLocation, item);
        }

        plugin.debug("未啟用怪物死亡，掉落物設定專屬撿取給 " + killer.getName());
    }

    /**
     * 掉落物品並設定專屬撿取
     */
    private void dropItemWithPickupPriority(Player owner, Location location, ItemStack item) {
        org.bukkit.entity.Item droppedItem = location.getWorld().dropItemNaturally(location, item);

        // 設定物品名稱顯示和發光效果
        applyItemEffects(droppedItem, item);

        // 先設定較長的撿取延遲
        droppedItem.setPickupDelay(Integer.MAX_VALUE);

        // 設定擁有者標記
        droppedItem.setMetadata("mdr_owner",
                new org.bukkit.metadata.FixedMetadataValue(plugin, owner.getUniqueId().toString()));

        // 下一個 tick 開放撿取
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (droppedItem.isValid()) {
                droppedItem.setPickupDelay(0);
            }
        }, 1L);

        // 專屬撿取時間結束後清除標記
        int duration = plugin.getConfigManager().getPickupDuration();
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (droppedItem.isValid()) {
                droppedItem.removeMetadata("mdr_owner", plugin);
            }
        }, duration * 20L);
    }

    /**
     * 為掉落物套用視覺效果（名稱顯示+發光）
     */
    private void applyItemEffects(org.bukkit.entity.Item droppedItem, ItemStack item) {
        // 啟用發光效果
        if (plugin.getConfigManager().isDropGlowEnabled()) {
            droppedItem.setGlowing(true);
        }

        // 顯示物品名稱
        if (plugin.getConfigManager().isDropNameEnabled()) {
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
}
