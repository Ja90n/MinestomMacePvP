package io.github.togar2.pvp.test;

import io.github.togar2.pvp.enchantment.EntityGroup;
import io.github.togar2.pvp.entity.projectile.*;
import io.github.togar2.pvp.enums.ArmorMaterial;
import io.github.togar2.pvp.enums.Tool;
import io.github.togar2.pvp.feature.CombatFeatureSet;
import io.github.togar2.pvp.feature.CombatFeatures;
import io.github.togar2.pvp.feature.FeatureType;
import io.github.togar2.pvp.feature.attributes.VanillaEquipmentFeature;
import io.github.togar2.pvp.feature.cooldown.VanillaAttackCooldownFeature;
import io.github.togar2.pvp.feature.explosion.VanillaExplosionSupplier;
import io.github.togar2.pvp.feature.fall.VanillaFallFeature;
import io.github.togar2.pvp.feature.food.VanillaExhaustionFeature;
import io.github.togar2.pvp.feature.projectile.VanillaBowFeature;
import io.github.togar2.pvp.player.CombatPlayerImpl;
import io.github.togar2.pvp.utils.CombatVersion;
import io.github.togar2.pvp.utils.ExplosionKnockback;
import io.github.togar2.pvp.utils.KnownMovement;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.*;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.entity.damage.Damage;
import net.minestom.server.entity.damage.DamageType;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.entity.EntityAttackEvent;
import net.minestom.server.event.entity.EntityTickEvent;
import net.minestom.server.event.player.PlayerStabEvent;
import net.minestom.server.event.player.PlayerTickEvent;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.world.Difficulty;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.AttributeList;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.item.enchant.Enchantment;
import net.minestom.server.network.packet.server.SendablePacket;
import net.minestom.server.network.player.GameProfile;
import net.minestom.server.network.player.PlayerConnection;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import net.minestom.server.registry.RegistryKey;
import org.junit.jupiter.api.*;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Differential tests against the real vanilla 26.2 server.
 * <p>
 * The expected values in {@code src/test/resources/vanilla} are not calculated by hand: they were recorded by running
 * every scenario on Mojang's own server, see {@code vanilla-oracle/README.md}. Every test replays the same
 * scenarios using this library and compares all outcomes.
 */
public class VanillaParityTest {
	private static final double Y = 100;
	private static final double TPS = 20;
	
	private static InstanceContainer instance;
	private static CombatFeatureSet features;
	private static CombatFeatureSet easy, hard;
	private static InstanceContainer easyInstance, hardInstance, currentInstance;
	private static final List<Entity> spawned = new ArrayList<>();
	
	@BeforeAll
	static void setup() {
		TestEnvironment.init();
		instance = MinecraftServer.getInstanceManager().createInstanceContainer();
		features = CombatFeatures.modernVanilla();
		instance.eventNode().addChild(features.createNode());
		instance.setExplosionSupplier(features.get(FeatureType.EXPLOSION).getExplosionSupplier());
		easy = CombatFeatures.getVanilla(CombatVersion.MODERN, player -> Difficulty.EASY).build();
		hard = CombatFeatures.getVanilla(CombatVersion.MODERN, player -> Difficulty.HARD).build();
		easyInstance = MinecraftServer.getInstanceManager().createInstanceContainer();
		easyInstance.eventNode().addChild(easy.createNode());
		hardInstance = MinecraftServer.getInstanceManager().createInstanceContainer();
		hardInstance.eventNode().addChild(hard.createNode());
		currentInstance = instance;
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) instance.loadChunk(x, z).join();
		for (int x = -20; x <= 20; x++) for (int z = -20; z <= 20; z++) instance.setBlock(x, 99, z, Block.STONE);
	}
	
	@AfterEach
	void cleanup() {
		clear();
	}
	
	@Test
	@DisplayName("Melee attacks: damage, knockback, sweeping, durability, exhaustion and fire")
	void attacks() {
		compare("attack", 0.002, row -> {
			Player attacker = player(0, Y, 0, row.f("yaw"), 0);
			attacker.setItemInMainHand(item(row.s("weapon"), row.s("ench")));
			effect(attacker, PotionEffect.STRENGTH, row.i("strength"));
			effect(attacker, PotionEffect.WEAKNESS, row.i("weakness"));
			effect(attacker, PotionEffect.BLINDNESS, row.b("blind") ? 1 : 0);
			settle(attacker);
			double rad = Math.toRadians(row.f("yaw"));
			Vec at = new Vec(-Math.sin(rad) * 2, Y, Math.cos(rad) * 2);
			LivingEntity target = living(row.s("target"), at);
			armor(target, row.s("armor"), row.i("prot"), "protection");
			effect(target, PotionEffect.RESISTANCE, row.i("resistance"));
			settle(target);
			target.getAttribute(Attribute.KNOCKBACK_RESISTANCE).clearModifiers();
			target.getAttribute(Attribute.KNOCKBACK_RESISTANCE).setBaseValue(row.d("kbres")
					+ (row.s("armor").equals("netherite") ? 0.4 : 0));
			LivingEntity bystander = living("zombie", at.add(Math.cos(rad), 0, Math.sin(rad)));
			settle(bystander);
			
			ticker(attacker, row.i("ticker"));
			fallDistance(attacker, row.d("fall"));
			ground(attacker, row.b("ground"));
			attacker.setSprinting(row.b("sprint"));
			velocity(attacker, 0.1, row.b("ground") ? 0 : -0.3, 0.2);
			ground(target, row.b("tground"));
			velocity(target, row.d("tvx"), row.d("tvy"), row.d("tvz"));
			ground(bystander, true);
			velocity(bystander, 0, 0, 0);
			float h = target.getHealth(), bh = bystander.getHealth();
			features.get(FeatureType.ATTACK).performAttack(attacker, target);
			
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("damage", h - target.getHealth());
			velocity(out, "v", target);
			velocity(out, "av", attacker);
			out.put("sprinting", attacker.isSprinting());
			out.put("fallAfter", features.get(FeatureType.FALL).getFallDistance(attacker));
			out.put("weaponDamage", attacker.getItemInMainHand().get(DataComponents.DAMAGE, 0));
			out.put("armorDamage", target.getChestplate().get(DataComponents.DAMAGE, 0));
			out.put("exhaustion", attacker.getTag(VanillaExhaustionFeature.EXHAUSTION));
			out.put("targetExhaustion", target instanceof Player p ? p.getTag(VanillaExhaustionFeature.EXHAUSTION) : 0);
			out.put("fire", target.getFireTicks());
			out.put("sideDamage", bh - bystander.getHealth());
			velocity(out, "sv", bystander);
			return out;
		});
	}
	
	@Test
	@DisplayName("Attribute swapping: every combination of items and ticks around the swap")
	void swaps() {
		compare("swap", 0.002, row -> {
			Player attacker = player(0, Y, 0, 0, 0);
			attacker.setItemInMainHand(item(row.s("first"), ""));
			for (int i = 0; i < row.i("before"); i++) tick(attacker);
			attacker.setItemInMainHand(item(row.s("second"), ""));
			for (int i = 0; i < row.i("after"); i++) tick(attacker);
			LivingEntity target = living("cow", new Vec(0, Y, 2));
			boolean falling = row.d("fall") > 0;
			ground(attacker, !falling);
			velocity(attacker, 0, falling ? -0.3 : 0, 0);
			fallDistance(attacker, row.d("fall"));
			float h = target.getHealth();
			features.get(FeatureType.ATTACK).performAttack(attacker, target);
			return Map.of("damage", h - target.getHealth());
		});
	}
	
	@Test
	@DisplayName("Two hits in a row: invulnerability ticks, damage difference and knockback")
	void hurtSequences() {
		compare("hurt_sequence", 0.002, row -> {
			LivingEntity target = living(row.s("target"), new Vec(0, Y, 0));
			armor(target, row.s("armor"), 0, "protection");
			settle(target);
			LivingEntity source = living("zombie", new Vec(2, Y, 0));
			float h0 = target.getHealth();
			ground(target, true);
			boolean s1 = target.damage(new Damage(DamageType.PLAYER_ATTACK, source, source, null, row.f("a")));
			float h1 = target.getHealth();
			advance(target, row.i("gap"));
			velocity(target, 0, 0, 0);
			boolean s2 = target.damage(new Damage(DamageType.PLAYER_ATTACK, source, source, null, row.f("b")));
			// The return value is not compared: Minestom can not report success for a hit without hurt animation
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("first", h0 - h1);
			out.put("second", h1 - target.getHealth());
			out.put("knocked", target.getVelocity().lengthSquared() > 1e-6);
			out.put("armorDamage", target.getChestplate().get(DataComponents.DAMAGE, 0));
			return out;
		});
	}
	
	@Test
	@DisplayName("Shields: angle, warm-up, damage types, durability, disabling and knockback")
	void shields() {
		compare("shield", 0.002, row -> {
			Player defender = player(0, Y, 0, 0, row.f("pitch"));
			defender.setItemInOffHand(ItemStack.of(Material.SHIELD));
			settle(defender);
			defender.refreshActiveHand(true, true, false);
			useTime(defender, PlayerHand.OFF, row.i("use"));
			double rad = Math.toRadians(row.i("angle"));
			Player attacker = player(-Math.sin(rad) * 2, Y, Math.cos(rad) * 2, 0, 0);
			attacker.setItemInMainHand(item(row.s("weapon"), ""));
			settle(attacker);
			velocity(attacker, 0, 0, 0);
			velocity(defender, 0, 0, 0);
			float h = defender.getHealth();
			boolean success = defender.damage(new Damage(constant(DamageType.class, row.s("type")), attacker, attacker, null, row.f("amount")));
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("damage", h - defender.getHealth());
			out.put("success", success);
			out.put("shieldDamage", defender.getItemInOffHand().get(DataComponents.DAMAGE, 0));
			out.put("disabled", features.get(FeatureType.ITEM_COOLDOWN).hasCooldown(defender, ItemStack.of(Material.SHIELD)));
			velocity(out, "dv", defender);
			velocity(out, "av", attacker);
			return out;
		});
	}
	
	@Test
	@DisplayName("Complete attacks against a raised shield, including mace smashes")
	void shieldAttacks() {
		compare("shield_attack", 0.002, row -> {
			Player defender = player(0, Y, 2, 180, 0);
			defender.setItemInOffHand(ItemStack.of(Material.SHIELD));
			settle(defender);
			defender.refreshActiveHand(true, true, false);
			useTime(defender, PlayerHand.OFF, 100);
			Player attacker = player(0, Y, 0, 0, 0);
			attacker.setItemInMainHand(item(row.s("weapon"), row.i("knockback") > 0 ? "knockback:" + row.i("knockback") : ""));
			settle(attacker);
			ticker(attacker, row.i("ticker"));
			attacker.setSprinting(row.b("sprint"));
			boolean falling = row.d("fall") > 0;
			ground(attacker, !falling);
			fallDistance(attacker, row.d("fall"));
			velocity(attacker, 0, falling ? -0.5 : 0, 0.2);
			float h = defender.getHealth();
			features.get(FeatureType.ATTACK).performAttack(attacker, defender);
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("damage", h - defender.getHealth());
			out.put("fallAfter", features.get(FeatureType.FALL).getFallDistance(attacker));
			out.put("avy", attacker.getVelocity().y() / TPS);
			out.put("avz", attacker.getVelocity().z() / TPS);
			out.put("sprinting", attacker.isSprinting());
			out.put("weaponDamage", attacker.getItemInMainHand().get(DataComponents.DAMAGE, 0));
			out.put("exhaustion", attacker.getTag(VanillaExhaustionFeature.EXHAUSTION));
			out.put("shieldDamage", defender.getItemInOffHand().get(DataComponents.DAMAGE, 0));
			out.put("blocking", ((net.minestom.server.entity.metadata.LivingEntityMeta) defender.getEntityMeta()).isHandActive());
			return out;
		});
	}
	
	@Test
	@DisplayName("Fall damage with feather falling, protection and jump boost")
	void falls() {
		compare("fall", 0.002, row -> {
			Player player = player(0, Y, 0, 0, 0);
			armor(player, row.s("armor"), row.i("prot"), "protection");
			if (row.i("feather") > 0) player.setBoots(item("iron_boots",
					(row.i("prot") > 0 ? "protection:" + row.i("prot") + "+" : "") + "feather_falling:" + row.i("feather")));
			effect(player, PotionEffect.JUMP_BOOST, row.i("jump"));
			settle(player);
			float h = player.getHealth();
			int damage = features.get(FeatureType.FALL).getFallDamage(player, row.d("distance"));
			if (damage > 0) player.damage(DamageType.FALL, damage);
			return Map.of("damage", h - player.getHealth(), "armorDamage", player.getChestplate().get(DataComponents.DAMAGE, 0));
		});
	}
	
	@Test
	@DisplayName("Explosions (TNT, anchors, crystals): damage and knockback")
	void explosions() {
		compare("explosion", 0.01, row -> {
			LivingEntity target = living(row.s("target"), new Vec(row.d("dx"), Y + 10 + row.d("dy"), row.d("dz")));
			armor(target, row.s("armor"), row.i("blast"), "blast_protection");
			settle(target);
			velocity(target, 0, 0, 0);
			ground(target, true);
			float h = target.getHealth();
			instance.explode(0, (float) Y + 10, 0, row.f("power"), CompoundBinaryTag.builder().putBoolean("breakBlocks", false).build());
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("damage", h - target.getHealth());
			velocity(out, "v", target);
			return out;
		});
	}
	
	@Test
	@DisplayName("Wind charge explosion knockback")
	void windCharges() {
		compare("wind_charge", 0.002, row -> {
			LivingEntity target = living(row.s("target"), new Vec(row.d("dx"), Y + 10 + row.d("dy"), row.d("dz")));
			target.getAttribute(Attribute.EXPLOSION_KNOCKBACK_RESISTANCE).setBaseValue(row.d("res"));
			velocity(target, 0, 0, 0);
			float h = target.getHealth();
			ExplosionKnockback.apply(instance, new Pos(0, Y + 10, 0), 1.2f, 1.22f, null, null, null);
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("damage", h - target.getHealth());
			velocity(out, "v", target);
			return out;
		});
	}
	
	@Test
	@DisplayName("Mace smash: knockback of nearby entities")
	void smashAoe() {
		compare("smash_aoe", 0.002, row -> {
			Player attacker = player(0, Y, -2, 0, 0);
			attacker.setItemInMainHand(ItemStack.of(Material.MACE));
			settle(attacker);
			LivingEntity target = living("zombie", new Vec(0, Y, 0));
			LivingEntity nearby = living("zombie", new Vec(row.d("dx"), Y + row.d("dy"), row.d("dz")));
			nearby.getAttribute(Attribute.KNOCKBACK_RESISTANCE).setBaseValue(row.d("res"));
			velocity(nearby, 0.1, 0, -0.1);
			fallDistance(attacker, row.d("fall"));
			ground(attacker, false);
			ground(target, true);
			features.get(FeatureType.ATTACK).performAttack(attacker, target);
			Map<String, Object> out = new LinkedHashMap<>();
			velocity(out, "v", nearby);
			return out;
		});
	}
	
	@Test
	@DisplayName("Wind burst: launch of the attacker and knockback of the target")
	void windBurst() {
		compare("wind_burst", 0.01, row -> {
			Player attacker = player(0, Y + 5 + row.d("dy"), 0, 0, 0);
			attacker.setItemInMainHand(item("mace", "wind_burst:" + row.i("level")));
			settle(attacker);
			LivingEntity target = living("zombie", new Vec(0, Y + 5, row.d("dist")));
			fallDistance(attacker, row.d("fall"));
			ground(attacker, false);
			velocity(attacker, 0, -0.5, 0);
			ground(target, false);
			velocity(target, 0, 0, 0);
			features.get(FeatureType.ATTACK).performAttack(attacker, target);
			Map<String, Object> out = new LinkedHashMap<>();
			velocity(out, "av", attacker);
			velocity(out, "v", target);
			return out;
		});
	}
	
	@Test
	@DisplayName("Spear jab: reach, hit margin, piercing, damage and knockback")
	void spearJabs() {
		compare("spear_jab", 0.002, row -> {
			Player attacker = player(0, Y, 0, 0, row.f("pitch"));
			StringJoiner ench = new StringJoiner("+");
			if (row.i("sharpness") > 0) ench.add("sharpness:" + row.i("sharpness"));
			if (row.i("knockback") > 0) ench.add("knockback:" + row.i("knockback"));
			attacker.setItemInMainHand(item(row.s("spear"), ench.toString()));
			settle(attacker);
			ticker(attacker, 100);
			LivingEntity target = living("zombie", new Vec(row.d("side"), Y, row.d("dist")));
			LivingEntity behind = living("zombie", new Vec(row.d("side"), Y, row.d("dist") + 0.7));
			for (LivingEntity e : List.of(target, behind)) {
				ground(e, true);
				velocity(e, 0, 0, 0);
			}
			attacker.setSprinting(row.b("sprint"));
			velocity(attacker, 0, 0, 0.2);
			KnownMovement.set(attacker, new Vec(0, 0, row.d("move")));
			float h = target.getHealth(), hb = behind.getHealth();
			EventDispatcher.call(new PlayerStabEvent(attacker));
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("damage", h - target.getHealth());
			out.put("behindDamage", hb - behind.getHealth());
			velocity(out, "v", target);
			out.put("avz", attacker.getVelocity().z() / TPS);
			out.put("sprinting", attacker.isSprinting());
			out.put("weaponDamage", attacker.getItemInMainHand().get(DataComponents.DAMAGE, 0));
			out.put("exhaustion", attacker.getTag(VanillaExhaustionFeature.EXHAUSTION));
			return out;
		});
	}
	
	@Test
	@DisplayName("Spear charge: speed and duration conditions, kinetic damage, knockback and dismounting")
	void spearCharges() {
		compare("spear_charge", 0.002, row -> {
			Player attacker = player(0, Y, 0, 0, 0);
			attacker.setItemInMainHand(item(row.s("spear"), row.i("sharpness") > 0 ? "sharpness:" + row.i("sharpness") : ""));
			settle(attacker);
			LivingEntity target = living("zombie", new Vec(0, Y, 3));
			LivingEntity horse = null;
			if (row.b("mounted")) {
				horse = living("horse", new Vec(0, Y - 0.6, 3));
				horse.addPassenger(target);
			}
			ground(target, true);
			velocity(target, 0, 0, 0);
			useTime(attacker, PlayerHand.MAIN, row.i("used"));
			KnownMovement.set(attacker, new Vec(0, 0, row.d("speed")));
			KnownMovement.set(horse != null ? horse : target, new Vec(0, 0, row.d("tspeed")));
			float h = target.getHealth();
			EventDispatcher.call(new PlayerTickEvent(attacker));
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("damage", h - target.getHealth());
			out.put("dismounted", horse != null && target.getVehicle() == null);
			out.put("vy", target.getVelocity().y() / TPS);
			out.put("vz", target.getVelocity().z() / TPS);
			out.put("weaponDamage", attacker.getItemInMainHand().get(DataComponents.DAMAGE, 0));
			return out;
		});
	}
	
	@Test
	@DisplayName("Lunge: impulse, food requirement, durability and exhaustion")
	void lunges() {
		compare("lunge", 0.002, row -> {
			Player attacker = player(0, Y, 0, row.f("yaw"), row.f("pitch"));
			attacker.setItemInMainHand(item("iron_spear", "lunge:" + row.i("level")));
			settle(attacker);
			ticker(attacker, 100);
			attacker.setFood(row.i("food"));
			velocity(attacker, 0, 0.1, 0);
			EventDispatcher.call(new PlayerStabEvent(attacker));
			Map<String, Object> out = new LinkedHashMap<>();
			velocity(out, "v", attacker);
			out.put("weaponDamage", attacker.getItemInMainHand().get(DataComponents.DAMAGE, 0));
			out.put("exhaustion", attacker.getTag(VanillaExhaustionFeature.EXHAUSTION));
			return out;
		});
	}
	
	@Test
	@DisplayName("Fireball trajectory")
	void fireballs() {
		LargeFireball[] ball = new LargeFireball[1];
		compare("fireball", 0.0005, row -> {
			if (row.i("tick") == 1) {
				ball[0] = new LargeFireball(null);
				spawned.add(ball[0]);
				ball[0].launch(instance, new Pos(0, Y + 20, 0), new Vec(row.d("dx"), row.d("dy"), row.d("dz")));
			}
			ball[0].tick(row.i("tick"));
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("x", ball[0].getPosition().x());
			out.put("y", ball[0].getPosition().y() - Y - 20);
			out.put("z", ball[0].getPosition().z());
			velocity(out, "v", ball[0]);
			return out;
		}, row -> row.i("tick") == 1);
	}
	
	@Test
	@DisplayName("Distance from which the server accepts attacks")
	void reach() {
		compare("reach", 0, row -> {
			Player attacker = player(0, Y + 5, 0, 0, 0);
			settle(attacker);
			LivingEntity target = living(row.s("target"), new Vec(0, Y + 5 + row.d("dy"), row.d("dist")));
			float h = target.getHealth();
			EventDispatcher.call(new EntityAttackEvent(attacker, target));
			return Map.of("hit", target.getHealth() < h);
		});
	}
	
	@Test
	@DisplayName("Natural regeneration, saturation and starvation over time")
	void food() {
		Player[] player = new Player[1];
		compare("food", 0.002, row -> {
			if (row.i("tick") == 5) {
				player[0] = player(0, Y, 0, 0, 0);
				settle(player[0]);
				player[0].setHealth(12);
				player[0].setFood(row.i("food"));
				player[0].setFoodSaturation(row.f("saturation"));
				player[0].setTag(VanillaExhaustionFeature.EXHAUSTION, row.f("exhaustion"));
			}
			for (int i = 0; i < 5; i++) {
				EventDispatcher.call(new PlayerTickEvent(player[0]));
				advance(player[0], 1);
			}
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("health", player[0].getHealth());
			out.put("foodAfter", player[0].getFood());
			out.put("saturationAfter", player[0].getFoodSaturation());
			out.put("exhaustionAfter", player[0].getTag(VanillaExhaustionFeature.EXHAUSTION));
			return out;
		}, row -> row.i("tick") == 5);
	}
	
	@Test
	@DisplayName("Every damage type against every kind of protection")
	void damageTypes() {
		compare("damage_type", 0.002, row -> {
			String config = row.s("config");
			CombatFeatureSet set = switch (config) {
				case "easy" -> easy;
				case "hard" -> hard;
				default -> features;
			};
			currentInstance = config.equals("easy") ? easyInstance : config.equals("hard") ? hardInstance : instance;
			try {
				Player target = player(0, Y, 0, 0, 0);
				switch (config) {
					case "armor" -> armor(target, "iron", 0, "protection");
					case "helmet" -> target.setHelmet(ItemStack.of(Material.IRON_HELMET));
					case "protection", "fire_protection", "blast_protection", "projectile_protection" -> armor(target, "iron", 2, config);
					case "feather_falling" -> target.setBoots(item("iron_boots", "feather_falling:3"));
					case "resistance" -> effect(target, PotionEffect.RESISTANCE, 2);
					case "fire_resistance" -> effect(target, PotionEffect.FIRE_RESISTANCE, 1);
					case "shield" -> {
						target.setItemInOffHand(ItemStack.of(Material.SHIELD));
						target.refreshActiveHand(true, true, false);
						useTime(target, PlayerHand.OFF, 100);
					}
				}
				((VanillaEquipmentFeature) set.get(FeatureType.EQUIPMENT)).syncEquipment(target);
				LivingEntity source = row.s("cause").equals("none") ? null : living(row.s("cause"), new Vec(0, Y, 2));
				if (config.equals("invulnerable_time")) {
					target.damage(new Damage(DamageType.GENERIC, null, null, null, 5));
					target.setHealth(1024);
					target.setTag(VanillaExhaustionFeature.EXHAUSTION, 0f);
				}
				velocity(target, 0, 0, 0);
				float h = target.getHealth();
				boolean success = target.damage(new Damage(constant(DamageType.class, row.s("type")), source, source, null, 8));
				Map<String, Object> out = new LinkedHashMap<>();
				out.put("damage", h - target.getHealth());
				if (!config.equals("invulnerable_time")) out.put("success", success);
				out.put("knocked", target.getVelocity().lengthSquared() > 1e-6);
				out.put("helmetDamage", target.getHelmet().get(DataComponents.DAMAGE, 0));
				out.put("chestDamage", target.getChestplate().get(DataComponents.DAMAGE, 0));
				out.put("shieldDamage", target.getItemInOffHand().get(DataComponents.DAMAGE, 0));
				out.put("exhaustion", target.getTag(VanillaExhaustionFeature.EXHAUSTION));
				return out;
			} finally {
				currentInstance = instance;
			}
		});
	}
	
	@Test
	@DisplayName("A second attack during the invulnerability time of the first one")
	void combos() {
		compare("combo", 0.002, row -> {
			Player first = player(0, Y, 0, 0, 0), second = player(0, Y, 0, 0, 0);
			first.setItemInMainHand(item(row.s("first"), ""));
			second.setItemInMainHand(item(row.s("second"), row.i("knockback") > 0 ? "knockback:" + row.i("knockback") : ""));
			settle(first);
			settle(second);
			ticker(first, 100);
			ticker(second, 100);
			LivingEntity target = living("cow", new Vec(0, Y, 2)), bystander = living("cow", new Vec(1.2, Y, 2));
			ground(first, false);
			features.get(FeatureType.ATTACK).performAttack(first, target);
			advance(target, row.i("gap"));
			ground(target, true);
			velocity(target, 0, 0, 0);
			boolean falling = row.d("fall") > 0;
			second.setSprinting(row.b("sprint"));
			ground(second, !falling);
			fallDistance(second, row.d("fall"));
			velocity(second, 0.1, falling ? -0.3 : 0, 0.1);
			float h = target.getHealth(), bh = bystander.getHealth();
			features.get(FeatureType.ATTACK).performAttack(second, target);
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("damage", h - target.getHealth());
			out.put("vy", target.getVelocity().y() / TPS);
			out.put("vz", target.getVelocity().z() / TPS);
			out.put("avz", second.getVelocity().z() / TPS);
			out.put("sprinting", second.isSprinting());
			out.put("fallAfter", features.get(FeatureType.FALL).getFallDistance(second));
			out.put("weaponDamage", second.getItemInMainHand().get(DataComponents.DAMAGE, 0));
			out.put("exhaustion", second.getTag(VanillaExhaustionFeature.EXHAUSTION));
			out.put("sideDamage", bh - bystander.getHealth());
			return out;
		});
	}
	
	@Test
	@DisplayName("Conditions for critical hits and mace smashes")
	void critConditions() {
		compare("crit", 0.002, row -> {
			String state = row.s("state");
			Vec pos = new Vec(0, Y + 5, 0);
			instance.setBlock(pos, switch (state) {
				case "water" -> Block.WATER;
				case "ladder" -> Block.LADDER;
				case "cobweb" -> Block.COBWEB;
				default -> Block.AIR;
			});
			Player attacker = player(0.5, Y + 5, 0.5, 0, 0);
			attacker.setItemInMainHand(ItemStack.of(row.s("weapon").equals("mace") ? Material.MACE : Material.DIAMOND_SWORD));
			settle(attacker);
			ticker(attacker, 100);
			switch (state) {
				case "gliding" -> attacker.setFlyingWithElytra(true);
				case "slow_falling" -> effect(attacker, PotionEffect.SLOW_FALLING, 1);
				case "levitation" -> effect(attacker, PotionEffect.LEVITATION, 1);
				case "blindness" -> effect(attacker, PotionEffect.BLINDNESS, 1);
				case "darkness" -> effect(attacker, PotionEffect.DARKNESS, 1);
				case "riding" -> living("horse", new Vec(0.5, Y + 5, 0.5)).addPassenger(attacker);
				case "sprinting" -> attacker.setSprinting(true);
			}
			ground(attacker, state.equals("ground"));
			velocity(attacker, 0, row.d("vy"), 0);
			fallDistance(attacker, row.d("fall"));
			LivingEntity target = living("cow", new Vec(0.5, Y + 5, 2.5));
			float h = target.getHealth();
			features.get(FeatureType.ATTACK).performAttack(attacker, target);
			instance.setBlock(pos, Block.AIR);
			return Map.of("damage", h - target.getHealth());
		});
	}
	
	@Test
	@DisplayName("Fire aspect and fire protection")
	void burning() {
		compare("burning", 0, row -> {
			Player attacker = player(0, Y, 0, 0, 0);
			attacker.setItemInMainHand(item("diamond_sword", "fire_aspect:" + row.i("aspect")));
			settle(attacker);
			ticker(attacker, 0);
			Player target = player(0, Y, 2, 0, 0);
			String ench = row.i("prot") > 0 ? "fire_protection:" + row.i("prot") : "";
			target.setHelmet(item("iron_helmet", ench));
			if (row.i("pieces") == 4) {
				target.setChestplate(item("iron_chestplate", ench));
				target.setLeggings(item("iron_leggings", ench));
				target.setBoots(item("iron_boots", ench));
			}
			settle(target);
			set(LivingEntity.class, target, "remainingFireTicks", row.i("already"));
			features.get(FeatureType.ATTACK).performAttack(attacker, target);
			return Map.of("fire", target.getFireTicks());
		});
	}
	
	@Test
	@DisplayName("Arrow hits: speed, power, punch, armor and knockback resistance")
	void arrowHits() {
		compare("arrow_hit", 0.002, row -> {
			Player shooter = player(-10, Y, -10, 0, 0);
			LivingEntity target = living("zombie", new Vec(0, Y, 2));
			armor(target, row.s("armor"), 0, "protection");
			settle(target);
			target.getAttribute(Attribute.KNOCKBACK_RESISTANCE).setBaseValue(row.d("res"));
			ground(target, true);
			velocity(target, 0, 0, 0);
			Arrow arrow = new Arrow(shooter, features.get(FeatureType.EFFECT), features.get(FeatureType.ENCHANTMENT));
			VanillaBowFeature.applyBowEnchantments(arrow, item("bow", row.i("power") > 0 || row.i("punch") > 0
					? (row.i("power") > 0 ? "power:" + row.i("power") : "") + (row.i("power") > 0 && row.i("punch") > 0 ? "+" : "")
					+ (row.i("punch") > 0 ? "punch:" + row.i("punch") : "") : ""));
			arrow.setInstance(instance, new Pos(0, Y + 1, 1.5)).join();
			spawned.add(arrow);
			Vec v = new Vec(0.3, -0.1, 1).normalize().mul(row.d("speed"));
			velocity(arrow, v.x(), v.y(), v.z());
			float h = target.getHealth();
			arrow.onHit(target);
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("damage", h - target.getHealth());
			velocity(out, "v", target);
			return out;
		});
	}
	
	@Test
	@DisplayName("Projectile trajectories: arrows, snowballs, eggs, ender pearls, tridents and wind charges")
	void trajectories() {
		Entity[] projectile = new Entity[1];
		compare("trajectory", 0.001, row -> {
			if (row.i("tick") == 1) {
				projectile[0] = switch (row.s("type")) {
					case "arrow" -> new Arrow(null, features.get(FeatureType.EFFECT), features.get(FeatureType.ENCHANTMENT));
					case "snowball" -> new Snowball(null);
					case "egg" -> new ThrownEgg(null);
					case "ender_pearl" -> new ThrownEnderpearl(null, features.get(FeatureType.FALL));
					case "trident" -> new ThrownTrident(null, ItemStack.of(Material.TRIDENT), features.get(FeatureType.ENCHANTMENT));
					case "wind_charge" -> new WindCharge(null, features.get(FeatureType.FALL));
					default -> throw new IllegalArgumentException(row.s("type"));
				};
				spawned.add(projectile[0]);
				projectile[0].setInstance(instance, new Pos(0, Y + 40, 0)).join();
				velocity(projectile[0], row.d("vx"), row.d("vy"), row.d("vz"));
			}
			projectile[0].tick(row.i("tick"));
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("x", projectile[0].getPosition().x());
			out.put("y", projectile[0].getPosition().y() - Y - 40);
			out.put("z", projectile[0].getPosition().z());
			return out;
		}, row -> row.i("tick") == 1);
	}
	
	@Test
	@DisplayName("Potion effects over time")
	void effects() {
		LivingEntity[] entity = new LivingEntity[1];
		compare("effect", 0.002, row -> {
			if (row.i("tick") == 4) {
				entity[0] = living(row.s("target"), new Vec(0, Y, 0));
				entity[0].getAttribute(Attribute.MAX_HEALTH).setBaseValue(100);
				entity[0].setHealth(50);
				entity[0].addEffect(new Potion(Objects.requireNonNull(PotionEffect.fromKey("minecraft:" + row.s("effect"))), row.i("level") - 1, row.i("duration")));
			}
			for (int i = 0; i < 4; i++) {
				advance(entity[0], 1);
				EventDispatcher.call(new EntityTickEvent(entity[0]));
			}
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("health", entity[0].getHealth());
			if (entity[0] instanceof Player player) out.put("exhaustion", player.getTag(VanillaExhaustionFeature.EXHAUSTION));
			return out;
		}, row -> row.i("tick") == 4);
	}
	
	@Test
	@DisplayName("Absorption hearts")
	void absorption() {
		compare("absorption", 0.002, row -> {
			Player target = player(0, Y, 0, 0, 0);
			effect(target, PotionEffect.ABSORPTION, 5);
			target.setAdditionalHearts(row.f("amount"));
			LivingEntity source = living("zombie", new Vec(0, Y, 2));
			if (row.f("first") > 0) target.damage(new Damage(DamageType.PLAYER_ATTACK, source, source, null, row.f("first")));
			target.damage(new Damage(DamageType.PLAYER_ATTACK, source, source, null, row.f("damage")));
			return Map.of("health", target.getHealth(), "absorption", target.getAdditionalHearts(),
					"exhaustion", target.getTag(VanillaExhaustionFeature.EXHAUSTION));
		});
	}
	
	@Test
	@DisplayName("Mobs with special rules: smite, bane of arthropods, impaling, inverted healing and poison immunity")
	void entityTypes() {
		compare("entity_type", 0.002, row -> {
			LivingEntity target = living(row.s("target"), new Vec(0, Y, 3));
			ItemStack weapon = item(row.s("ench").equals("impaling") ? "trident" : "diamond_sword", row.s("ench") + ":5");
			Map<String, Object> out = new LinkedHashMap<>();
			out.put("bonus", features.get(FeatureType.ENCHANTMENT).getAttackDamage(weapon, EntityGroup.ofEntity(target)));
			target.setHealth(500);
			target.addEffect(new Potion(PotionEffect.INSTANT_DAMAGE, 0, 1));
			EventDispatcher.call(new EntityTickEvent(target));
			out.put("inverted", target.getHealth() > 500);
			target.setHealth(500);
			advance(target, 100);
			target.addEffect(new Potion(PotionEffect.POISON, 0, 100));
			for (int i = 0; i < 60; i++) EventDispatcher.call(new EntityTickEvent(target));
			out.put("poison", target.getHealth() < 500);
			return out;
		});
	}
	
	@Test
	@DisplayName("Explosion exposure behind blocks")
	void cover() {
		Map<String, int[][]> layouts = Map.of(
				"floor", new int[0][],
				"low_wall", new int[][]{{1, 0, -1}, {1, 0, 0}, {1, 0, 1}},
				"high_wall", new int[][]{{1, 0, -1}, {1, 0, 0}, {1, 0, 1}, {1, 1, -1}, {1, 1, 0}, {1, 1, 1}},
				"pillar", new int[][]{{1, 0, 0}, {1, 1, 0}, {1, 2, 0}},
				"obsidian", new int[][]{{0, -1, 0}, {0, 0, 1}}
		);
		compare("cover", 0.0001, row -> {
			int[][] layout = layouts.get(row.s("layout"));
			for (int[] b : layout) instance.setBlock(b[0], (int) Y + b[1], b[2], Block.OBSIDIAN);
			LivingEntity target = living(row.s("target"), new Vec(row.d("x"), Y + row.d("y"), row.d("z")));
			double exposure = VanillaExplosionSupplier.getExposure(new Vec(row.d("fx"), Y + row.d("fy"), row.d("fz")), target);
			for (int[] b : layout) instance.setBlock(b[0], (int) Y + b[1], b[2], b[1] < 0 ? Block.STONE : Block.AIR);
			return Map.of("exposure", exposure);
		});
	}
	
	@Test
	@DisplayName("The tool and armor tables match the item components of the game")
	void itemTables() {
		for (Material material : Material.values()) {
			String name = material.key().value();
			AttributeList components = ItemStack.of(material).get(DataComponents.ATTRIBUTE_MODIFIERS);
			Tool tool = Tool.fromMaterial(material);
			if (name.matches(".*_(sword|axe|pickaxe|shovel|hoe|spear)|mace|trident")) {
				assertNotNull(tool, name + " is missing in Tool");
				for (var modifier : components.modifiers()) {
					assertEquals(modifier.modifier().amount(), tool.getAttributeModifiers().get(modifier.attribute()).amount(), 1e-4, name + " " + modifier.attribute().key());
				}
			}
			if (name.matches(".*_(helmet|chestplate|leggings|boots)")) {
				ArmorMaterial armor = ArmorMaterial.fromMaterial(material);
				assertNotNull(armor, name + " is missing in ArmorMaterial");
				EquipmentSlot slot = ArmorMaterial.getRequiredSlot(material);
				for (var modifier : components.modifiers()) {
					double expected = modifier.modifier().amount();
					if (modifier.attribute() == Attribute.ARMOR) assertEquals(expected, armor.getProtectionAmount(slot, CombatVersion.MODERN), 1e-4, name + " armor");
					if (modifier.attribute() == Attribute.ARMOR_TOUGHNESS) assertEquals(expected, armor.getToughness(), 1e-4, name + " toughness");
					if (modifier.attribute() == Attribute.KNOCKBACK_RESISTANCE) assertEquals(expected, armor.getKnockbackResistance(), 1e-4, name + " knockback resistance");
				}
			}
		}
	}
	
	// ---- Comparing ----
	
	private interface Scenario {
		Map<String, Object> run(Row row);
	}
	
	private static void compare(String name, double tolerance, Scenario scenario) {
		compare(name, tolerance, scenario, row -> true);
	}
	
	/** Replays all scenarios of a file. Entities are cleared before every scenario for which {@code fresh} is true. */
	private static void compare(String name, double tolerance, Scenario scenario, java.util.function.Predicate<Row> fresh) {
		List<Row> rows = read(name);
		assertFalse(rows.isEmpty(), "No recorded scenarios in " + name);
		Map<String, List<String>> mismatches = new TreeMap<>();
		int failed = 0;
		for (Row row : rows) {
			if (fresh.test(row)) clear();
			Map<String, Object> actual = scenario.run(row);
			boolean ok = true;
			for (Map.Entry<String, Object> entry : actual.entrySet()) {
				String expected = row.values.get("out." + entry.getKey());
				assertNotNull(expected, "No recorded value " + entry.getKey());
				if (expected.isEmpty() || matches(expected, entry.getValue(), tolerance)) continue;
				ok = false;
				mismatches.computeIfAbsent(entry.getKey(), k -> new ArrayList<>())
						.add("vanilla " + expected + ", actual " + entry.getValue() + " for " + row.inputs());
			}
			if (!ok) failed++;
		}
		if (failed == 0) return;
		StringBuilder message = new StringBuilder(name + ": " + failed + " of " + rows.size() + " scenarios differ from vanilla");
		mismatches.forEach((field, list) -> {
			message.append("\n  ").append(field).append(" (").append(list.size()).append("x)");
			list.stream().limit(6).forEach(line -> message.append("\n    ").append(line));
		});
		fail(message.toString());
	}
	
	private static boolean matches(String expected, Object actual, double tolerance) {
		if (actual instanceof Boolean) return expected.equals(actual.toString());
		return Math.abs(Double.parseDouble(expected) - ((Number) actual).doubleValue()) <= tolerance + 1e-5;
	}
	
	private static List<Row> read(String name) {
		try (var reader = new BufferedReader(new InputStreamReader(Objects.requireNonNull(
				VanillaParityTest.class.getResourceAsStream("/vanilla/" + name + ".csv")), StandardCharsets.UTF_8))) {
			String[] header = reader.readLine().split(",", -1);
			List<Row> rows = new ArrayList<>();
			for (String line; (line = reader.readLine()) != null; ) {
				String[] cells = line.split(",", -1);
				Map<String, String> values = new LinkedHashMap<>();
				for (int i = 0; i < header.length; i++) values.put(header[i], cells[i]);
				rows.add(new Row(values));
			}
			return rows;
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}
	
	private record Row(Map<String, String> values) {
		String s(String key) { return Objects.requireNonNull(values.get("in." + key), key); }
		double d(String key) { return Double.parseDouble(s(key)); }
		float f(String key) { return Float.parseFloat(s(key)); }
		int i(String key) { return Integer.parseInt(s(key)); }
		boolean b(String key) { return Boolean.parseBoolean(s(key)); }
		
		String inputs() {
			StringJoiner joiner = new StringJoiner(" ");
			values.forEach((k, v) -> {
				if (k.startsWith("in.")) joiner.add(k.substring(3) + "=" + v.replaceAll("(\\.\\d*?)0+$", "$1").replaceAll("\\.$", ""));
			});
			return joiner.toString();
		}
	}
	
	// ---- Setting up entities ----
	
	private static Player player(double x, double y, double z, float yaw, float pitch) {
		PlayerConnection connection = new PlayerConnection() {
			@Override
			public void sendPacket(SendablePacket packet) {}
			
			@Override
			public SocketAddress getRemoteAddress() {
				return new InetSocketAddress("127.0.0.1", 12345);
			}
		};
		Player player = new CombatPlayerImpl(connection, new GameProfile(UUID.randomUUID(), "parity"));
		player.setInstance(currentInstance, new Pos(x, y, z, yaw, pitch)).join();
		spawned.add(player);
		player.setGameMode(GameMode.SURVIVAL);
		player.getAttribute(Attribute.MAX_HEALTH).setBaseValue(1024);
		player.setHealth(1024);
		player.setTag(VanillaExhaustionFeature.EXHAUSTION, 0f);
		ground(player, true);
		VanillaAttackCooldownFeature.initPlayer(player, true); // done by CombatPlayer when a player joins
		return player;
	}
	
	private static LivingEntity living(String type, Vec at) {
		if (type.equals("player")) return player(at.x(), at.y(), at.z(), 0, 0);
		LivingEntity entity = new LivingEntity(Objects.requireNonNull(EntityType.fromKey("minecraft:" + type)));
		entity.getAttribute(Attribute.MAX_HEALTH).setBaseValue(1024);
		entity.setHealth(1024);
		entity.setInstance(currentInstance, at.asPos()).join();
		spawned.add(entity);
		return entity;
	}
	
	private static void clear() {
		spawned.forEach(Entity::remove);
		spawned.clear();
	}
	
	private static void settle(LivingEntity entity) {
		((VanillaEquipmentFeature) features.get(FeatureType.EQUIPMENT)).syncEquipment(entity);
	}
	
	private static void armor(LivingEntity entity, String material, int level, String enchantment) {
		if (material.equals("none")) return;
		String ench = level > 0 ? enchantment + ":" + level : "";
		entity.setHelmet(item(material + "_helmet", ench));
		entity.setChestplate(item(material + "_chestplate", ench));
		entity.setLeggings(item(material + "_leggings", ench));
		entity.setBoots(item(material + "_boots", ench));
	}
	
	private static ItemStack item(String name, String enchantments) {
		if (name.equals("air")) return ItemStack.AIR;
		ItemStack stack = ItemStack.of(Objects.requireNonNull(Material.fromKey("minecraft:" + name), name));
		if (enchantments.isEmpty()) return stack;
		Map<RegistryKey<Enchantment>, Integer> map = new HashMap<>();
		for (String part : enchantments.split("\\+")) {
			String[] split = part.split(":");
			map.put(constant(Enchantment.class, split[0]), Integer.parseInt(split[1]));
		}
		return stack.with(DataComponents.ENCHANTMENTS, new EnchantmentList(map));
	}
	
	@SuppressWarnings("unchecked")
	private static <T> RegistryKey<T> constant(Class<T> registry, String name) {
		try {
			Field field = registry.getField(name.toUpperCase(Locale.ROOT));
			field.setAccessible(true); // the constants are inherited from a package private interface
			return (RegistryKey<T>) field.get(null);
		} catch (ReflectiveOperationException e) {
			throw new IllegalArgumentException(name, e);
		}
	}
	
	private static void effect(LivingEntity entity, PotionEffect effect, int level) {
		if (level > 0) entity.addEffect(new Potion(effect, level - 1, 10000));
	}
	
	private static void velocity(Entity entity, double x, double y, double z) {
		entity.setVelocity(new Vec(x, y, z).mul(TPS));
	}
	
	private static void velocity(Map<String, Object> out, String prefix, Entity entity) {
		out.put(prefix + "x", entity.getVelocity().x() / TPS);
		out.put(prefix + "y", entity.getVelocity().y() / TPS);
		out.put(prefix + "z", entity.getVelocity().z() / TPS);
	}
	
	private static void ticker(Player player, int ticks) {
		player.setTag(VanillaAttackCooldownFeature.LAST_ATTACKED_TICKS, player.getAliveTicks() - ticks);
	}
	
	private static void fallDistance(Player player, double distance) {
		player.setTag(VanillaFallFeature.FALL_DISTANCE, distance);
	}
	
	private static void tick(Player player) {
		player.tick(System.currentTimeMillis());
	}
	
	private static void useTime(Player player, PlayerHand hand, long ticks) {
		player.refreshItemUse(hand, 72000L);
		set(Player.class, player, "startItemUseTime", player.getAliveTicks() - ticks);
	}
	
	private static void ground(Entity entity, boolean onGround) {
		set(Entity.class, entity, "onGround", onGround);
	}
	
	private static void advance(Entity entity, int ticks) {
		set(Entity.class, entity, "ticks", entity.getAliveTicks() + ticks);
	}
	
	private static void set(Class<?> owner, Object target, String name, Object value) {
		try {
			Field field = owner.getDeclaredField(name);
			field.setAccessible(true);
			field.set(target, value);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}
}
