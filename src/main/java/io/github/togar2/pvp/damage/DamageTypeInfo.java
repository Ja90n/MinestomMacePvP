package io.github.togar2.pvp.damage;

import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.damage.Damage;
import net.minestom.server.entity.damage.DamageType;
import net.minestom.server.registry.RegistryKey;

import java.util.HashMap;
import java.util.Map;

/**
 * Properties of damage types. The values are those of the damage type tags of vanilla 26.2,
 * VanillaParityTest checks every damage type against the vanilla server.
 *
 * @param outOfWorld whether the damage bypasses invulnerability and totems ({@code bypasses_invulnerability})
 * @param unblockable whether the damage ignores shields ({@code bypasses_shield})
 * @param bypassesEffects whether the damage ignores both resistance and protection enchantments
 */
public record DamageTypeInfo(boolean damagesHelmet, boolean bypassesArmor, boolean outOfWorld,
                             boolean unblockable, boolean fire, ScaleWithDifficulty scaleWithDifficulty,
                             boolean magic, boolean explosive, boolean fall, boolean thorns, boolean projectile,
                             boolean freeze, boolean noKnockback, boolean bypassesResistance,
                             boolean bypassesEnchantments, boolean bypassesEffects) {
	private static final DamageTypeInfo DEFAULT = new DamageTypeInfo();

	public DamageTypeInfo() {
		this(
				false, false, false,
				false, false, ScaleWithDifficulty.NEVER,
				false, false, false, false, false, false,
				false, false, false, false
		);
	}

	public static DamageTypeInfo of(RegistryKey<DamageType> type) {
		return INFO_MAP.getOrDefault(type, DEFAULT);
	}

	/**
	 * Finds the info of a damage type instance from the registry.
	 * The registry can only look up keys by equality, which returns the wrong key for damage types with the
	 * same contents ({@code mob_attack}, {@code mob_projectile} and {@code wind_charge} for example).
	 */
	public static DamageTypeInfo of(DamageType type) {
		for (Map.Entry<RegistryKey<DamageType>, DamageTypeInfo> entry : INFO_MAP.entrySet()) {
			if (MinecraftServer.getDamageTypeRegistry().get(entry.getKey()) == type) return entry.getValue();
		}
		RegistryKey<DamageType> key = MinecraftServer.getDamageTypeRegistry().getKey(type);
		return key == null ? DEFAULT : of(key);
	}

	public static final Map<RegistryKey<DamageType>, DamageTypeInfo> INFO_MAP = new HashMap<>() {
		{
			put(DamageType.ARROW, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).projectile(true));
			put(DamageType.BAD_RESPAWN_POINT, new DamageTypeInfo().scale(ScaleWithDifficulty.ALWAYS).explosive(true).noKnockback(true));
			put(DamageType.CACTUS, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).unblockable(true).noKnockback(true));
			put(DamageType.CAMPFIRE, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).unblockable(true).fire(true).noKnockback(true));
			put(DamageType.CRAMMING, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).noKnockback(true));
			put(DamageType.DRAGON_BREATH, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).noKnockback(true));
			put(DamageType.DROWN, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).noKnockback(true));
			put(DamageType.DRY_OUT, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).unblockable(true).noKnockback(true));
			put(DamageType.ENDER_PEARL, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).fall(true).noKnockback(true));
			put(DamageType.EXPLOSION, new DamageTypeInfo().scale(ScaleWithDifficulty.ALWAYS).explosive(true).noKnockback(true));
			put(DamageType.FALL, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).fall(true).noKnockback(true));
			put(DamageType.FALLING_ANVIL, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).damagesHelmet(true).unblockable(true));
			put(DamageType.FALLING_BLOCK, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).damagesHelmet(true));
			put(DamageType.FALLING_STALACTITE, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).damagesHelmet(true).unblockable(true));
			put(DamageType.FIREBALL, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).fire(true).projectile(true));
			put(DamageType.FIREWORKS, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).explosive(true));
			put(DamageType.FLY_INTO_WALL, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).noKnockback(true));
			put(DamageType.FREEZE, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).freeze(true).noKnockback(true));
			put(DamageType.GENERIC, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).noKnockback(true));
			put(DamageType.GENERIC_KILL, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).outOfWorld(true).unblockable(true).noKnockback(true).bypassesResistance(true));
			put(DamageType.HOT_FLOOR, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).unblockable(true).fire(true).noKnockback(true));
			put(DamageType.IN_FIRE, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).unblockable(true).fire(true).noKnockback(true));
			put(DamageType.IN_WALL, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).noKnockback(true));
			put(DamageType.INDIRECT_MAGIC, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).magic(true));
			put(DamageType.LAVA, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).unblockable(true).fire(true).noKnockback(true));
			put(DamageType.LIGHTNING_BOLT, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).unblockable(true).noKnockback(true));
			put(DamageType.MACE_SMASH, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER));
			put(DamageType.MAGIC, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).noKnockback(true).magic(true));
			put(DamageType.MOB_ATTACK, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER));
			put(DamageType.MOB_ATTACK_NO_AGGRO, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER));
			put(DamageType.MOB_PROJECTILE, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).projectile(true));
			put(DamageType.ON_FIRE, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).fire(true).noKnockback(true));
			put(DamageType.OUT_OF_WORLD, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).outOfWorld(true).unblockable(true).noKnockback(true).bypassesResistance(true));
			put(DamageType.OUTSIDE_BORDER, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).noKnockback(true));
			put(DamageType.PLAYER_ATTACK, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER));
			put(DamageType.PLAYER_EXPLOSION, new DamageTypeInfo().scale(ScaleWithDifficulty.ALWAYS).explosive(true).noKnockback(true));
			put(DamageType.SONIC_BOOM, new DamageTypeInfo().scale(ScaleWithDifficulty.ALWAYS).bypassesArmor(true).unblockable(true).bypassesEnchantments(true));
			put(DamageType.SPEAR, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).noKnockback(true));
			put(DamageType.SPIT, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER));
			put(DamageType.STALAGMITE, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).fall(true).noKnockback(true));
			put(DamageType.STARVE, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).noKnockback(true).bypassesEffects(true));
			put(DamageType.STING, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER));
			put(DamageType.SULFUR_CUBE_HOT, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).unblockable(true).fire(true).noKnockback(true));
			put(DamageType.SWEET_BERRY_BUSH, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).unblockable(true).noKnockback(true));
			put(DamageType.THORNS, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).magic(true).thorns(true));
			put(DamageType.THROWN, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).projectile(true));
			put(DamageType.TRIDENT, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).projectile(true));
			put(DamageType.UNATTRIBUTED_FIREBALL, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).fire(true).projectile(true));
			put(DamageType.WIND_CHARGE, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).projectile(true));
			put(DamageType.WITHER, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).bypassesArmor(true).unblockable(true).noKnockback(true));
			put(DamageType.WITHER_SKULL, new DamageTypeInfo().scale(ScaleWithDifficulty.WHEN_CAUSED_BY_LIVING_NON_PLAYER).projectile(true));
		}
	};

	public DamageTypeInfo damagesHelmet(boolean damagesHelmet) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo bypassesArmor(boolean bypassesArmor) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo outOfWorld(boolean outOfWorld) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo unblockable(boolean unblockable) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo fire(boolean fire) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo scale(ScaleWithDifficulty scale) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scale,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo magic(boolean magic) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo explosive(boolean explosive) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo fall(boolean fall) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo thorns(boolean thorns) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo projectile(boolean projectile) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo freeze(boolean freeze) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo noKnockback(boolean noKnockback) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo bypassesResistance(boolean bypassesResistance) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo bypassesEnchantments(boolean bypassesEnchantments) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public DamageTypeInfo bypassesEffects(boolean bypassesEffects) {
		return new DamageTypeInfo(
				damagesHelmet, bypassesArmor, outOfWorld,
				unblockable, fire, scaleWithDifficulty,
				magic, explosive, fall, thorns, projectile, freeze,
				noKnockback, bypassesResistance, bypassesEnchantments, bypassesEffects
		);
	}

	public enum ScaleWithDifficulty {
		ALWAYS,
		WHEN_CAUSED_BY_LIVING_NON_PLAYER,
		NEVER
	}

	public boolean shouldScaleWithDifficulty(Damage damage) {
		return switch (scaleWithDifficulty) {
			case ALWAYS -> true;
			case WHEN_CAUSED_BY_LIVING_NON_PLAYER -> damage.getAttacker() instanceof LivingEntity living && !(living instanceof Player);
			case NEVER -> false;
		};
	}
}
