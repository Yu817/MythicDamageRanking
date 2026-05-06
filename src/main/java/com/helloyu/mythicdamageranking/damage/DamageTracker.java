package com.helloyu.mythicdamageranking.damage;

import com.helloyu.mythicdamageranking.MythicDamageRanking;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 傷害追蹤核心類
 * 管理所有 MythicMobs 怪物的傷害記錄
 */
public class DamageTracker {

    private final MythicDamageRanking plugin;

    // 怪物UUID -> 玩家傷害記錄的Map
    private final Map<UUID, Map<UUID, DamageEntry>> mobDamageMap;

    // 怪物UUID -> MythicMobs 內部名稱
    private final Map<UUID, String> mobNameMap;

    // 怪物UUID -> 總傷害值
    private final Map<UUID, Double> mobTotalDamage;

    public DamageTracker(MythicDamageRanking plugin) {
        this.plugin = plugin;
        this.mobDamageMap = new ConcurrentHashMap<>();
        this.mobNameMap = new ConcurrentHashMap<>();
        this.mobTotalDamage = new ConcurrentHashMap<>();
    }

    /**
     * 記錄玩家對怪物的傷害
     * 
     * @param mobUuid         怪物的 UUID
     * @param mobInternalName MythicMobs 的內部名稱
     * @param playerUuid      玩家的 UUID
     * @param playerName      玩家名稱
     * @param damage          傷害值
     */
    public void addDamage(UUID mobUuid, String mobInternalName, UUID playerUuid, String playerName, double damage) {
        if (damage <= 0)
            return;

        // 儲存怪物名稱
        mobNameMap.putIfAbsent(mobUuid, mobInternalName);

        // 獲取或創建該怪物的傷害記錄
        Map<UUID, DamageEntry> playerDamages = mobDamageMap.computeIfAbsent(
                mobUuid, k -> new ConcurrentHashMap<>());

        // 獲取或創建該玩家的傷害記錄
        DamageEntry entry = playerDamages.computeIfAbsent(
                playerUuid, k -> new DamageEntry(playerUuid, playerName, 0));

        // 增加傷害
        entry.addDamage(damage);

        // 更新總傷害
        mobTotalDamage.merge(mobUuid, damage, Double::sum);

        plugin.debug("傷害記錄: " + playerName + " 對 " + mobInternalName + " 造成 " + String.format("%.2f", damage) + " 傷害");
    }

    /**
     * 獲取怪物的傷害排行榜（已排序）
     * 
     * @param mobUuid 怪物的 UUID
     * @return 按傷害降序排列的玩家傷害記錄列表
     */
    public List<DamageEntry> getRanking(UUID mobUuid) {
        Map<UUID, DamageEntry> playerDamages = mobDamageMap.get(mobUuid);
        if (playerDamages == null || playerDamages.isEmpty()) {
            return Collections.emptyList();
        }

        List<DamageEntry> ranking = new ArrayList<>(playerDamages.values());
        Collections.sort(ranking); // 使用 DamageEntry 的 compareTo 方法（降序）
        return ranking;
    }

    /**
     * 獲取怪物受到的總傷害
     */
    public double getTotalDamage(UUID mobUuid) {
        return mobTotalDamage.getOrDefault(mobUuid, 0.0);
    }

    /**
     * 獲取怪物的 MythicMobs 內部名稱
     */
    public String getMobInternalName(UUID mobUuid) {
        return mobNameMap.get(mobUuid);
    }

    /**
     * 獲取特定玩家對怪物的傷害記錄
     */
    public DamageEntry getPlayerDamage(UUID mobUuid, UUID playerUuid) {
        Map<UUID, DamageEntry> playerDamages = mobDamageMap.get(mobUuid);
        if (playerDamages == null)
            return null;
        return playerDamages.get(playerUuid);
    }

    /**
     * 檢查怪物是否有傷害記錄
     */
    public boolean hasDamageRecord(UUID mobUuid) {
        return mobDamageMap.containsKey(mobUuid) && !mobDamageMap.get(mobUuid).isEmpty();
    }

    /**
     * 獲取對怪物造成傷害的玩家數量
     */
    public int getParticipantCount(UUID mobUuid) {
        Map<UUID, DamageEntry> playerDamages = mobDamageMap.get(mobUuid);
        return playerDamages == null ? 0 : playerDamages.size();
    }

    /**
     * 清除特定怪物的傷害記錄
     */
    public void clearMob(UUID mobUuid) {
        mobDamageMap.remove(mobUuid);
        mobNameMap.remove(mobUuid);
        mobTotalDamage.remove(mobUuid);
        plugin.debug("已清除怪物傷害記錄: " + mobUuid);
    }

    /**
     * 清除所有傷害記錄
     */
    public void clearAll() {
        mobDamageMap.clear();
        mobNameMap.clear();
        mobTotalDamage.clear();
        plugin.debug("已清除所有傷害記錄");
    }

    /**
     * 獲取當前追蹤的怪物數量
     */
    public int getTrackedMobCount() {
        return mobDamageMap.size();
    }
}
