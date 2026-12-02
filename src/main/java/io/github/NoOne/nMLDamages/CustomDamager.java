package io.github.NoOne.nMLDamages;

import io.github.NoOne.nMLDamages.enums.DamageType;
import io.github.NoOne.nMLMobs.NMLMobSystem;
import io.github.NoOne.nMLMobs.mobstats.MobStats;
import io.github.NoOne.nMLMobs.mobstats.MobStatsYMLManager;
import io.github.NoOne.nMLPlayerStats.StatConfigManager;
import io.github.NoOne.nMLPlayerStats.statSystem.PlayerStat;
import io.github.NoOne.nMLPlayerStats.statSystem.Stats;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class CustomDamager {
    private static StatConfigManager statConfigManager = NMLDamages.getInstance().getStatConfigManager();
    private static MobStatsYMLManager mobStatsYMLManager = NMLDamages.getInstance().getMobStatsYMLManager();

    public static void playerDamagePlayer(Player damager, Player damaged, HashMap<DamageType, Double> damage, int noDamageTicks) {
        Stats damagerStats = statConfigManager.getStats(damager.getUniqueId());
        Stats damagedStats = statConfigManager.getStats(damaged.getUniqueId());
        boolean critHit = passesCritCheck(damagerStats.getIntStatValue(PlayerStat.CRIT_CHANCE));

        if (!failsEvasionCheck(damagedStats.getIntStatValue(PlayerStat.EVASION))) {
            return;
        }

        damage = applyElementalDamageStat(damage, damagerStats);
        damage = applyElementalResistances(damage, damagedStats);
        damage = applyCriticalDamage(damaged, damage, damagerStats, critHit);

        damaged.damage(DamageHelper.getTotalDamage(damage));
        damaged.setNoDamageTicks(noDamageTicks);
        damaged.setVelocity(calculateKnockbackVector(damager, damaged));
        DamageHologramGenerator.createDamageHologram(damager, damaged, damage, critHit);
    }

    public static void playerDamageMob(Player damager, LivingEntity mob, HashMap<DamageType, Double> damage, int noDamageTicks) {
        Stats damagerStats = statConfigManager.getStats(damager.getUniqueId());
        boolean critHit = passesCritCheck(damagerStats.getIntStatValue(PlayerStat.CRIT_CHANCE));

        damage = applyElementalDamageStat(damage, damagerStats);

        if (NMLMobSystem.isNMLMob(mob)) {
            MobStats mobStats = mobStatsYMLManager.getMobStatsFromYml(mob.getName());

            if (failsEvasionCheck(mobStats.getIntStatValue(PlayerStat.EVASION))) {
                return;
            }

            damage = applyElementalResistances(damage, mobStats);
        }

        damage = applyCriticalDamage(mob, damage, damagerStats, critHit);

        mob.damage(DamageHelper.getTotalDamage(damage));
        mob.setNoDamageTicks(noDamageTicks);
        mob.setVelocity(calculateKnockbackVector(damager, mob));
        DamageHologramGenerator.createDamageHologram(damager, mob, damage, critHit);
    }

    public static void mobDamagePlayer(LivingEntity mob, Player damaged, HashMap<DamageType, Double> damage, int noDamageTicks) {
        MobStats mobStats = mobStatsYMLManager.getMobStatsFromYml(mob.getName());
        Stats damagedStats = statConfigManager.getStats(damaged.getUniqueId());
        boolean critHit = passesCritCheck(damagedStats.getIntStatValue(PlayerStat.CRIT_CHANCE));

        if (failsEvasionCheck(damagedStats.getIntStatValue(PlayerStat.EVASION))) {
            return;
        }

        damage = applyElementalDamageStat(damage, mobStats);
        damage = applyElementalResistances(damage, damagedStats);
        damage = applyCriticalDamage(damaged, damage, mobStats, critHit);

        damaged.damage(DamageHelper.getTotalDamage(damage));
        damaged.setNoDamageTicks(noDamageTicks);
        damaged.setVelocity(calculateKnockbackVector(mob, damaged));
    }

    public static void mobDamageMob(LivingEntity damager, LivingEntity damaged, HashMap<DamageType, Double> damage, int noDamageTicks) {
        MobStats damagerStats = mobStatsYMLManager.getMobStatsFromYml(damager.getName());
        MobStats damagedStats = mobStatsYMLManager.getMobStatsFromYml(damaged.getName());
        boolean critHit = passesCritCheck(damagerStats.getIntStatValue(PlayerStat.CRIT_CHANCE));

        if (!failsEvasionCheck(damagedStats.getIntStatValue(PlayerStat.EVASION))) {
            return;
        }

        damage = applyElementalDamageStat(damage, damagerStats);
        damage = applyElementalResistances(damage, damagedStats);
        damage = applyCriticalDamage(damaged, damage, damagerStats, critHit);

        damaged.damage(DamageHelper.getTotalDamage(damage));
        damaged.setNoDamageTicks(noDamageTicks);
        damaged.setVelocity(calculateKnockbackVector(damager, damaged));
    }

    public static void damageLivingEntity(LivingEntity damaged, HashMap<DamageType, Double> damage, int noDamageTicks) {
        Stats damagedStats;

        if (damaged instanceof Player player) {
            damagedStats = statConfigManager.getStats(player.getUniqueId());
        } else {
            damagedStats = mobStatsYMLManager.getMobStatsFromYml(damaged.getName());
        }

        damage = applyElementalResistances(damage, damagedStats);
        damaged.damage(DamageHelper.getTotalDamage(damage));
        damaged.setNoDamageTicks(noDamageTicks);
    }

    // returns a map where the stats' elemental damage is applied to the highest damage type on the damage map (physical not included)
    private static HashMap<DamageType, Double> applyElementalDamageStat(HashMap<DamageType, Double> damage, Stats stats) {
        DamageType highestDamage = DamageHelper.sortDamagesByHighest(damage).keySet().stream().toList().getFirst();

        return new HashMap<>() {{
            for (Map.Entry<DamageType, Double> entry : damage.entrySet()) {
                if (highestDamage == entry.getKey() && highestDamage != DamageType.PHYSICAL) {
                    put(entry.getKey(), entry.getValue() + stats.getStatValue(PlayerStat.ELEMENTAL_DAMAGE));
                } else {
                    put(entry.getKey(), entry.getValue());
                }
            }
        }};
    }

    // returns a map where the stats' elemental resistances are applied to the given damage map
    private static HashMap<DamageType, Double> applyElementalResistances(HashMap<DamageType, Double> damage, Stats stats) {
        return new HashMap<>(){{
            double defense = stats.getStatValue(PlayerStat.DEFENSE);

            for (Map.Entry<DamageType, Double> entry : damage.entrySet()) {
                double resistanceMultiplier = 100.0;
                double elementalResist = switch (entry.getKey()) {
                    case PHYSICAL -> stats.getStatValue(PlayerStat.PHYSICAL_RESIST);
                    case FIRE -> stats.getStatValue(PlayerStat.FIRE_RESIST);
                    case COLD -> stats.getStatValue(PlayerStat.COLD_RESIST);
                    case EARTH -> stats.getStatValue(PlayerStat.EARTH_RESIST);
                    case LIGHTNING -> stats.getStatValue(PlayerStat.LIGHTNING_RESIST);
                    case AIR -> stats.getStatValue(PlayerStat.AIR_RESIST);
                    case RADIANT -> stats.getStatValue(PlayerStat.RADIANT_RESIST);
                    case NECROTIC -> stats.getStatValue(PlayerStat.NECROTIC_RESIST);
                    case PURE -> 0;
                };

                resistanceMultiplier -= (defense / 2) + elementalResist;
                put(entry.getKey(), entry.getValue() * resistanceMultiplier / 100);
            }
        }};
    }

    // returns a map where its damage is multiplied by the stats' crit damage, if critHit is true
    private static HashMap<DamageType, Double> applyCriticalDamage(LivingEntity damaged, HashMap<DamageType, Double> damage, Stats stats, boolean critHit) {
        double critMultiplier = 1;

        if (critHit) {
            critMultiplier += stats.getStatValue(PlayerStat.CRIT_DAMAGE) / 100;
            damaged.getWorld().playSound(damaged, Sound.ENTITY_PLAYER_ATTACK_CRIT, 2f, 1f);
            damaged.getWorld().playSound(damaged, Sound.ENTITY_PLAYER_ATTACK_CRIT, 2f, 1f);
        }

        return DamageHelper.multiplyDamageMap(damage, critMultiplier);
    }

    // returns true/false if a random roll is less than or equal to the given evasion stat
    private static boolean failsEvasionCheck(int evasionStat) {
        return ThreadLocalRandom.current().nextInt(100) < evasionStat;
    }

    // returns true/false if a random roll is greater than or equal to the given crit chance stat
    private static boolean passesCritCheck(int critChanceStat) {
        return ThreadLocalRandom.current().nextInt(100) < critChanceStat;
    }

    private static Vector calculateKnockbackVector(LivingEntity damager, LivingEntity damaged) {
        Vector knockbackDirection = damaged.getLocation().toVector().subtract(damager.getLocation().toVector()).normalize();

        return damaged.getVelocity().add(knockbackDirection.multiply(.4).setY(.35));
    }
}