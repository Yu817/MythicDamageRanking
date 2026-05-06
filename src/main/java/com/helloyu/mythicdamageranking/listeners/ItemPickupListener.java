package com.helloyu.mythicdamageranking.listeners;

import com.helloyu.mythicdamageranking.MythicDamageRanking;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.metadata.MetadataValue;

import java.util.List;
import java.util.UUID;

/**
 * 物品撿取監聽器
 * 實現專屬撿取功能
 */
public class ItemPickupListener implements Listener {

    private final MythicDamageRanking plugin;

    public ItemPickupListener(MythicDamageRanking plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onItemPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        Item item = event.getItem();

        // 檢查是否有擁有者標記
        if (!item.hasMetadata("mdr_owner")) {
            return;
        }

        List<MetadataValue> metadata = item.getMetadata("mdr_owner");
        if (metadata.isEmpty()) {
            return;
        }

        String ownerUuidStr = metadata.get(0).asString();
        try {
            UUID ownerUuid = UUID.fromString(ownerUuidStr);

            // 如果撿取者不是擁有者，取消撿取
            if (!player.getUniqueId().equals(ownerUuid)) {
                event.setCancelled(true);
                plugin.debug("阻止撿取: " + player.getName() + " 嘗試撿取屬於 " + ownerUuidStr + " 的掉落物");
            } else {
                plugin.debug("允許撿取: " + player.getName() + " 撿取自己的掉落物");
            }
        } catch (IllegalArgumentException e) {
            // UUID 格式錯誤，允許撿取
            plugin.debug("掉落物擁有者 UUID 格式錯誤: " + ownerUuidStr);
        }
    }
}
