package io.github.togar2.pvp.feature.armor;

import io.github.togar2.pvp.damage.DamageTypeInfo;
import io.github.togar2.pvp.feature.FeatureType;
import io.github.togar2.pvp.feature.config.DefinedFeature;
import io.github.togar2.pvp.feature.config.FeatureConfiguration;
import io.github.togar2.pvp.feature.enchantment.EnchantmentFeature;
import io.github.togar2.pvp.utils.CombatVersion;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.entity.damage.Damage;
import net.minestom.server.entity.damage.DamageType;
import net.minestom.server.potion.PotionEffect;
import net.minestom.server.potion.TimedPotion;
import net.minestom.server.utils.MathUtils;

/**
 * Vanilla implementation of {@link ArmorFeature}
 */
public class VanillaArmorFeature implements ArmorFeature {
	public static final DefinedFeature<VanillaArmorFeature> DEFINED = new DefinedFeature<>(
			FeatureType.ARMOR, VanillaArmorFeature::new,
			FeatureType.ENCHANTMENT, FeatureType.VERSION
	);
	
	private final FeatureConfiguration configuration;
	private EnchantmentFeature enchantmentFeature;
	private CombatVersion version;
	
	public VanillaArmorFeature(FeatureConfiguration configuration) {
		this.configuration = configuration;
	}
	
	@Override
	public void initDependencies() {
		this.enchantmentFeature = configuration.get(FeatureType.ENCHANTMENT);
		this.version = configuration.get(FeatureType.VERSION);
	}
	
	@Override
	public float getDamageWithProtection(LivingEntity entity, Damage damage) {
		DamageType damageType = MinecraftServer.getDamageTypeRegistry().get(damage.getType());
		DamageTypeInfo info = DamageTypeInfo.of(damage.getType());
		int breachLevel = 0;
		if (damage.getAttacker() instanceof LivingEntity attacker) {
			breachLevel = enchantmentFeature.getBreach(attacker);
		}
		float amount = getDamageWithArmor(entity, info, damage.getAmount(), breachLevel);
		return getDamageWithEnchantments(entity, damageType, amount);
	}
	
	@Override
	public float getDamageWithProtection(LivingEntity entity, DamageType type, float amount) {
		DamageTypeInfo info = DamageTypeInfo.of(type);
		amount = getDamageWithArmor(entity, info, amount, 0);
		return getDamageWithEnchantments(entity, type, amount);
	}
	
	protected float getDamageWithArmor(LivingEntity entity, DamageTypeInfo typeInfo, float amount) {
		return getDamageWithArmor(entity, typeInfo, amount, 0);
	}
	
	protected float getDamageWithArmor(LivingEntity entity, DamageTypeInfo typeInfo, float amount, int breachLevel) {
		if (typeInfo.bypassesArmor()) return amount;
		
		double armorValue = entity.getAttributeValue(Attribute.ARMOR);
		if (version.legacy()) {
			int armorMultiplier = 25 - (int) armorValue;
			return (amount * (float) armorMultiplier) / 25;
		} else {
			float armor = (float) armorValue;
			float armorToughness = (float) entity.getAttributeValue(Attribute.ARMOR_TOUGHNESS);
			return getDamageLeft(amount, (float) Math.floor(armor), armorToughness, breachLevel);
		}
	}
	
	protected float getDamageWithEnchantments(LivingEntity entity, DamageType damageType, float amount) {
		DamageTypeInfo damageTypeInfo = DamageTypeInfo.of(damageType);
		if (damageTypeInfo.bypassesEffects()) return amount;
		
		int k;
		TimedPotion effect = entity.getEffect(PotionEffect.RESISTANCE);
		if (effect != null && !damageTypeInfo.bypassesResistance()) {
			k = (effect.potion().amplifier() + 1) * 5;
			int j = 25 - k;
			float f = amount * (float) j;
			amount = Math.max(f / 25, 0);
		}
		
		if (amount <= 0) {
			return 0;
		} else if (damageTypeInfo.bypassesEnchantments()) {
			return amount;
		} else {
			k = enchantmentFeature.getProtectionAmount(entity, damageType);
			if (version.modern()) {
				if (k > 0) {
					amount = getDamageAfterProtectionEnchantment(amount, (float) k);
				}
			} else {
				if (k > 20) {
					k = 20;
				}
				
				if (k > 0) {
					int j = 25 - k;
					float f = amount * (float) j;
					amount = f / 25;
				}
			}
			
			return amount;
		}
	}
	
	protected float getDamageLeft(float damage, float armor, float armorToughness) {
		return getDamageLeft(damage, armor, armorToughness, 0);
	}
	
	/**
	 * Vanilla {@code CombatRules#getDamageAfterAbsorb}. Breach is subtracted from the fraction of the damage
	 * which is absorbed by the armor, it does not lower the armor points themselves.
	 */
	protected float getDamageLeft(float damage, float armor, float armorToughness, int breachLevel) {
		float f = 2.0f + armorToughness / 4.0f;
		float g = MathUtils.clamp(armor - damage / f, armor * 0.2f, 20.0f);
		float absorbed = MathUtils.clamp(g / 25.0F - 0.15F * breachLevel, 0.0F, 1.0F);
		return damage * (1.0F - absorbed);
	}
	
	protected float getDamageAfterProtectionEnchantment(float damageDealt, float protection) {
		float f = MathUtils.clamp(protection, 0.0f, 20.0f);
		return damageDealt * (1.0f - f / 25.0f);
	}
}
