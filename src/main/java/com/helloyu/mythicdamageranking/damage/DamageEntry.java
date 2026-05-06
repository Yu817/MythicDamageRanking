package com.helloyu.mythicdamageranking.damage;

import java.util.UUID;

/**
 * 傷害記錄實體類
 * 儲存單個玩家對單個怪物的傷害資訊
 */
public class DamageEntry implements Comparable<DamageEntry> {

    private final UUID playerUuid;
    private final String playerName;
    private double totalDamage;
    private long lastDamageTime;

    public DamageEntry(UUID playerUuid, String playerName, double initialDamage) {
        this.playerUuid = playerUuid;
        this.playerName = playerName;
        this.totalDamage = initialDamage;
        this.lastDamageTime = System.currentTimeMillis();
    }

    /**
     * 增加傷害值
     */
    public void addDamage(double damage) {
        this.totalDamage += damage;
        this.lastDamageTime = System.currentTimeMillis();
    }

    /**
     * 計算此玩家的傷害百分比
     */
    public double getPercentage(double totalMobDamage) {
        if (totalMobDamage <= 0)
            return 0;
        return (totalDamage / totalMobDamage) * 100.0;
    }

    // Getters
    public UUID getPlayerUuid() {
        return playerUuid;
    }

    public String getPlayerName() {
        return playerName;
    }

    public double getTotalDamage() {
        return totalDamage;
    }

    public long getLastDamageTime() {
        return lastDamageTime;
    }

    /**
     * 按傷害值降序排序
     */
    @Override
    public int compareTo(DamageEntry other) {
        return Double.compare(other.totalDamage, this.totalDamage);
    }

    @Override
    public String toString() {
        return String.format("DamageEntry{player=%s, damage=%.2f}", playerName, totalDamage);
    }
}
