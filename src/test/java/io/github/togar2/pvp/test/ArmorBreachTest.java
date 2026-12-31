package io.github.togar2.pvp.test;

import io.github.togar2.pvp.feature.CombatFeatures;
import io.github.togar2.pvp.feature.FeatureType;
import io.github.togar2.pvp.feature.armor.ArmorFeature;
import io.github.togar2.pvp.feature.armor.VanillaArmorFeature;
import io.github.togar2.pvp.feature.config.CombatConfiguration;
import io.github.togar2.pvp.feature.provider.DifficultyProvider;
import io.github.togar2.pvp.utils.CombatVersion;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.entity.damage.Damage;
import net.minestom.server.entity.damage.DamageType;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.item.enchant.Enchantment;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ArmorBreachTest {
	
	@BeforeAll
	static void setup() {
		TestEnvironment.init();
	}
	
	@Test
	@DisplayName("Breach lowers the fraction of the damage absorbed by armor by 0.15 per level")
	void testBreachArmorCalculation() {
		CombatConfiguration configuration = CombatFeatures.getVanilla(CombatVersion.MODERN, DifficultyProvider.DEFAULT);
		ArmorFeature armorFeature = configuration.build().get(FeatureType.ARMOR);
		
		LivingEntity target = new LivingEntity(EntityType.ZOMBIE);
		target.getAttribute(Attribute.ARMOR).setBaseValue(20.0);
		target.getAttribute(Attribute.ARMOR_TOUGHNESS).setBaseValue(12.0);
		
		LivingEntity attacker = new LivingEntity(EntityType.ZOMBIE);
		float initialDamage = 20.0f;
		
		// 1. Without Breach (level 0)
		attacker.setEquipment(EquipmentSlot.MAIN_HAND, ItemStack.of(Material.MACE));
		Damage noBreachDamage = new Damage(DamageType.PLAYER_ATTACK, attacker, attacker, null, initialDamage);
		float damageTakenNoBreach = armorFeature.getDamageWithProtection(target, noBreachDamage);
		
		// Expected for armor=20, toughness=12, damage=20:
		// f = 2 + 12/4 = 5
		// g = clamp(20 - 20/5, 20*0.2, 20) = 16
		// damage = 20 * (1 - 16/25) = 7.2f
		assertEquals(7.2f, damageTakenNoBreach, 1e-4f, "Damage without breach should be 7.2");
		
		// 2. With Breach Level 1 
		attacker.setEquipment(EquipmentSlot.MAIN_HAND, ItemStack.of(Material.MACE)
				.with(DataComponents.ENCHANTMENTS, new EnchantmentList(Map.of(Enchantment.BREACH, 1))));
		Damage breach1Damage = new Damage(DamageType.PLAYER_ATTACK, attacker, attacker, null, initialDamage);
		float damageTakenBreach1 = armorFeature.getDamageWithProtection(target, breach1Damage);
		
		// Armor absorbs 16/25 = 64% of the damage, breach 1 lowers this to 49%
		assertEquals(20.0f * (1.0f - 0.49f), damageTakenBreach1, 1e-4f, "Breach 1 lowers the absorbed fraction by 0.15");
		assertTrue(damageTakenBreach1 > damageTakenNoBreach, "Breach 1 should result in higher damage taken than no breach");
		
		// 3. With Breach Level 4 
		attacker.setEquipment(EquipmentSlot.MAIN_HAND, ItemStack.of(Material.MACE)
				.with(DataComponents.ENCHANTMENTS, new EnchantmentList(Map.of(Enchantment.BREACH, 4))));
		Damage breach4Damage = new Damage(DamageType.PLAYER_ATTACK, attacker, attacker, null, initialDamage);
		float damageTakenBreach4 = armorFeature.getDamageWithProtection(target, breach4Damage);
		
		assertEquals(20.0f * (1.0f - 0.04f), damageTakenBreach4, 1e-4f, "Breach 4 lowers the absorbed fraction by 0.60");
		assertTrue(damageTakenBreach4 > damageTakenBreach1, "Breach 4 should result in higher damage taken than Breach 1");
		
		// Summary progression check: no breach < breach 1 < breach 2 < breach 3 < breach 4
		float prevDamage = damageTakenNoBreach;
		for (int level = 1; level <= 4; level++) {
			attacker.setEquipment(EquipmentSlot.MAIN_HAND, ItemStack.of(Material.MACE)
					.with(DataComponents.ENCHANTMENTS, new EnchantmentList(Map.of(Enchantment.BREACH, level))));
			Damage damage = new Damage(DamageType.PLAYER_ATTACK, attacker, attacker, null, initialDamage);
			float currentDamage = armorFeature.getDamageWithProtection(target, damage);
			assertTrue(currentDamage > prevDamage, "Damage with Breach " + level + " must be strictly greater than level " + (level - 1));
			prevDamage = currentDamage;
		}
	}
}
