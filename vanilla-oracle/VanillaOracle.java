import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelHandler;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.*;

/**
 * Runs combat scenarios on the real vanilla server (its headless GameTest server) and records the outcomes as CSV.
 * The CSV files are the expected values of VanillaParityTest. No Minecraft code is part of this repository,
 * see run.sh for how the server jar is obtained.
 */
public class VanillaOracle {
	static ServerLevel level;
	static MinecraftServer server;
	static Path outDir;
	static final double Y = 100;

	public static void main(String[] args) throws Exception {
		outDir = Path.of(args[0]);
		Files.createDirectories(outDir);
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		Path universe = Files.createTempDirectory("vanilla-oracle");
		var storage = LevelStorageSource.createDefault(universe).createAccess("world");
		var packs = ServerPacksSource.createPackRepository(storage);
		server = MinecraftServer.spin(thread -> GameTestServer.create(thread, storage, packs, Optional.empty(), false, 0));
		server.execute(() -> {
			int code = 0;
			try {
				run();
			} catch (Throwable t) {
				t.printStackTrace();
				code = 1;
			}
			System.out.flush();
			Runtime.getRuntime().halt(code);
		});
	}

	static void run() throws Exception {
		level = server.overworld();
		server.setDifficulty(Difficulty.NORMAL, true);
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) level.setChunkForced(x, z, true);
		for (int i = 0; i < 40; i++) level.tick(() -> true);
		for (int x = -20; x <= 20; x++) for (int z = -20; z <= 20; z++) level.setBlockAndUpdate(new BlockPos(x, 99, z), Blocks.STONE.defaultBlockState());
		clear();

		attacks();
		swaps();
		hurtSequences();
		shields();
		shieldAttacks();
		falls();
		explosions();
		windCharges();
		smashAoe();
		windBurst();
		spearJabs();
		spearCharges();
		lunges();
		fireballs();
		reach();
		food();
		damageTypes();
		combos();
		critConditions();
		burning();
		arrowHits();
		trajectories();
		effects();
		absorption();
		entityTypes();
		cover();
	}

	// ---------------------------------------------------------------- scenarios

	static final String[] WEAPONS = {"air", "wooden_sword", "stone_sword", "copper_sword", "iron_sword", "golden_sword", "diamond_sword", "netherite_sword",
			"wooden_axe", "stone_axe", "copper_axe", "iron_axe", "golden_axe", "diamond_axe", "netherite_axe",
			"mace", "mace", "mace", "trident", "stick", "iron_pickaxe", "diamond_shovel", "netherite_hoe", "wooden_hoe"};
	static final String[] ARMOR = {"none", "leather", "chainmail", "copper", "iron", "golden", "diamond", "netherite"};
	static final String[] TARGETS = {"zombie", "zombie", "spider", "cow", "player"};

	static void attacks() throws Exception {
		Random r = new Random(26_2);
		Csv csv = new Csv("attack");
		for (int i = 0; i < 1500; i++) {
			String weapon = pick(r, WEAPONS);
			boolean mace = weapon.equals("mace");
			Map<String, Integer> ench = new TreeMap<>();
			if (!weapon.equals("air") && !weapon.equals("stick")) {
				if (mace) {
					int k = r.nextInt(3);
					if (k == 1) ench.put("density", 1 + r.nextInt(5));
					if (k == 2) ench.put("breach", 1 + r.nextInt(4));
				} else {
					int k = r.nextInt(5);
					if (k == 1 || k == 2) ench.put("sharpness", 1 + r.nextInt(5));
					if (k == 3) ench.put("smite", 1 + r.nextInt(5));
					if (k == 4) ench.put("bane_of_arthropods", 1 + r.nextInt(5));
				}
				if (r.nextInt(4) == 0) ench.put("knockback", 1 + r.nextInt(2));
				if (r.nextInt(5) == 0) ench.put("fire_aspect", 1 + r.nextInt(2));
				if (weapon.endsWith("sword") && r.nextInt(2) == 0) ench.put("sweeping_edge", 1 + r.nextInt(3));
			}
			int ticker = r.nextInt(3) == 0 ? r.nextInt(30) : 100;
			double fall = r.nextInt(2) == 0 ? 0 : pickD(r, 0.3, 1.4, 1.5, 1.6, 2.7, 3.0, 4.9, 5.0, 5.1, 8.0, 9.5, 20.0);
			boolean ground = fall == 0 && r.nextInt(5) != 0;
			boolean sprint = r.nextInt(3) == 0;
			float yaw = r.nextInt(8) * 45 - 180;
			String targetType = pick(r, TARGETS);
			String armor = r.nextInt(3) == 0 ? "none" : pick(r, ARMOR);
			if (targetType.equals("spider") || targetType.equals("cow")) armor = "none";
			int prot = armor.equals("none") ? 0 : r.nextInt(5);
			boolean tground = r.nextInt(4) != 0;
			Vec3 tvel = r.nextInt(2) == 0 ? Vec3.ZERO : new Vec3(r.nextInt(5) * 0.1 - 0.2, r.nextInt(5) * 0.1 - 0.2, r.nextInt(5) * 0.1 - 0.2);
			int strength = r.nextInt(4) == 0 ? 1 + r.nextInt(2) : 0, weakness = r.nextInt(8) == 0 ? 1 : 0;
			int resistance = r.nextInt(6) == 0 ? 1 + r.nextInt(3) : 0;
			boolean blind = r.nextInt(12) == 0;
			double kbres = r.nextInt(6) == 0 ? pickD(r, 0.3, 0.5, 1.0) : 0;

			clear();
			ServerPlayer attacker = player(0, Y, 0, yaw, 0);
			ItemStack stack = item(weapon, ench);
			attacker.setItemInHand(InteractionHand.MAIN_HAND, stack);
			if (strength > 0) effect(attacker, MobEffects.STRENGTH, strength);
			if (weakness > 0) effect(attacker, MobEffects.WEAKNESS, weakness);
			if (blind) effect(attacker, MobEffects.BLINDNESS, 1);
			settle(attacker);
			double rad = Math.toRadians(yaw);
			Vec3 at = new Vec3(-Math.sin(rad) * 2, Y, Math.cos(rad) * 2);
			LivingEntity target = living(targetType, at);
			armor(target, armor, prot);
			if (resistance > 0) effect(target, MobEffects.RESISTANCE, resistance);
			settle(target);
			target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(kbres);
			// A bystander one block beside the target, for sweeping
			LivingEntity bystander = living("zombie", at.add(Math.cos(rad), 0, Math.sin(rad)));
			settle(bystander);

			ticker(attacker, ticker);
			attacker.fallDistance = fall;
			attacker.setOnGround(ground);
			attacker.setSprinting(sprint);
			attacker.setDeltaMovement(0.1, ground ? 0 : -0.3, 0.2);
			target.setOnGround(tground);
			target.setDeltaMovement(tvel);
			bystander.setOnGround(true);
			bystander.setDeltaMovement(Vec3.ZERO);
			float h = total(target), bh = total(bystander);
			attacker.attack(target);

			csv.in("weapon", weapon).in("ench", enchString(ench)).in("ticker", ticker).in("fall", fall).in("ground", ground).in("sprint", sprint)
					.in("yaw", yaw).in("target", targetType).in("armor", armor).in("prot", prot).in("tground", tground)
					.in("tvx", tvel.x).in("tvy", tvel.y).in("tvz", tvel.z).in("strength", strength).in("weakness", weakness)
					.in("resistance", resistance).in("blind", blind).in("kbres", kbres);
			csv.out("damage", h - total(target));
			boolean isPlayer = targetType.equals("player"); // the server restores the velocity of players after sending it
			csv.out("vx", isPlayer ? "" : num(target.getDeltaMovement().x)).out("vy", isPlayer ? "" : num(target.getDeltaMovement().y)).out("vz", isPlayer ? "" : num(target.getDeltaMovement().z));
			csv.out("avx", attacker.getDeltaMovement().x).out("avy", attacker.getDeltaMovement().y).out("avz", attacker.getDeltaMovement().z);
			csv.out("sprinting", attacker.isSprinting()).out("fallAfter", attacker.fallDistance);
			csv.out("weaponDamage", attacker.getMainHandItem().getDamageValue());
			csv.out("armorDamage", target.getItemBySlot(EquipmentSlot.CHEST).getDamageValue());
			csv.out("exhaustion", exhaustion(attacker)).out("targetExhaustion", target instanceof ServerPlayer p ? num(exhaustion(p)) : "");
			csv.out("fire", target.getRemainingFireTicks() > 0 ? target.getRemainingFireTicks() : 0);
			csv.out("sideDamage", bh - total(bystander));
			csv.out("svx", bystander.getDeltaMovement().x).out("svy", bystander.getDeltaMovement().y).out("svz", bystander.getDeltaMovement().z);
			csv.end();
		}
		csv.write();
	}

	/** Swapping items (attribute swapping): wait with one item, swap, wait a few ticks and attack. */
	static void swaps() throws Exception {
		Csv csv = new Csv("swap");
		String[] items = {"air", "diamond_sword", "netherite_axe", "mace", "iron_spear", "diamond_pickaxe", "wooden_hoe"};
		for (String first : items) for (String second : items) for (int before : new int[]{3, 10, 40}) for (int after : new int[]{0, 1, 2, 5, 12, 30}) for (double fall : new double[]{0, 4}) {
			if (second.endsWith("spear")) continue; // spears do not attack using Player#attack
			if (fall > 0 && !second.equals("mace")) continue;
			clear();
			ServerPlayer attacker = player(0, Y, 0, 0, 0);
			attacker.setItemInHand(InteractionHand.MAIN_HAND, item(first, Map.of()));
			for (int i = 0; i < before; i++) attacker.doTick();
			attacker.setItemInHand(InteractionHand.MAIN_HAND, item(second, Map.of()));
			for (int i = 0; i < after; i++) attacker.doTick();
			LivingEntity target = living("cow", new Vec3(0, Y, 2));
			settle(target);
			attacker.setOnGround(fall == 0);
			attacker.fallDistance = fall;
			float h = total(target);
			attacker.attack(target);
			csv.in("first", first).in("second", second).in("before", before).in("after", after).in("fall", fall);
			csv.out("damage", h - total(target)).end();
		}
		csv.write();
	}

	/** Two hits on the same target within a number of ticks: invulnerability, damage difference and knockback. */
	static void hurtSequences() throws Exception {
		Csv csv = new Csv("hurt_sequence");
		for (String type : new String[]{"zombie", "player"}) for (float a : new float[]{0, 2, 6}) for (float b : new float[]{0, 1, 2, 5, 6, 9}) for (int gap : new int[]{0, 1, 5, 9, 10, 11, 20}) for (String armor : new String[]{"none", "diamond"}) {
			clear();
			LivingEntity target = living(type, new Vec3(0, Y, 0));
			armor(target, armor, 0);
			settle(target);
			LivingEntity source = living("zombie", new Vec3(2, Y, 0));
			DamageSource ds = damageSource("player_attack", source);
			float h0 = total(target);
			target.setOnGround(true);
			boolean s1 = target.hurtServer(level, ds, a);
			float h1 = total(target);
			for (int i = 0; i < gap; i++) invulnerabilityTick(target);
			target.setOnGround(true);
			target.setDeltaMovement(Vec3.ZERO);
			boolean s2 = target.hurtServer(level, ds, b);
			csv.in("target", type).in("armor", armor).in("a", a).in("b", b).in("gap", gap);
			csv.out("first", h0 - h1).out("second", h1 - total(target)).out("success1", s1).out("success2", s2);
			csv.out("knocked", target.getDeltaMovement().lengthSqr() > 1e-6);
			csv.out("armorDamage", target.getItemBySlot(EquipmentSlot.CHEST).getDamageValue()).end();
		}
		csv.write();
	}

	static void shields() throws Exception {
		Csv csv = new Csv("shield");
		for (int angle = -180; angle < 180; angle += 15) for (int use : new int[]{0, 4, 5, 20}) for (String weapon : new String[]{"diamond_sword", "netherite_axe"}) for (float pitch : new float[]{0, 80}) {
			if (use != 20 && (angle % 45 != 0 || pitch != 0)) continue;
			shield(csv, angle, use, weapon, pitch, "player_attack", 6);
		}
		for (String type : new String[]{"player_attack", "mob_attack", "arrow", "explosion", "player_explosion", "magic", "indirect_magic", "sonic_boom", "fall", "thorns", "fireball", "mace_smash", "spear", "wind_charge", "trident", "mob_projectile", "lightning_bolt", "in_fire", "cactus", "generic"})
			for (float amount : new float[]{1, 2.9f, 3, 3.1f, 12.5f}) shield(csv, 0, 20, "diamond_sword", 0, type, amount);
		csv.write();
	}

	static void shield(Csv csv, int angle, int use, String weapon, float pitch, String type, float amount) throws Exception {
		clear();
		ServerPlayer defender = player(0, Y, 0, 0, pitch);
		defender.setItemInHand(InteractionHand.OFF_HAND, item("shield", Map.of()));
		settle(defender);
		defender.startUsingItem(InteractionHand.OFF_HAND);
		field(LivingEntity.class, "useItemRemaining").setInt(defender, defender.getUseItem().getUseDuration(defender) - use);
		double rad = Math.toRadians(angle);
		ServerPlayer attacker = player(-Math.sin(rad) * 2, Y, Math.cos(rad) * 2, 0, 0);
		attacker.setItemInHand(InteractionHand.MAIN_HAND, item(weapon, Map.of()));
		settle(attacker);
		attacker.setOnGround(true);
		attacker.setDeltaMovement(Vec3.ZERO);
		defender.setOnGround(true);
		defender.setDeltaMovement(Vec3.ZERO);
		DamageSource ds = damageSource(type, attacker);
		float h = total(defender);
		boolean success = defender.hurtServer(level, ds, amount);
		csv.in("angle", angle).in("use", use).in("weapon", weapon).in("pitch", pitch).in("type", type).in("amount", amount);
		csv.out("damage", h - total(defender)).out("success", success).out("shieldDamage", defender.getOffhandItem().getDamageValue());
		csv.out("disabled", defender.getCooldowns().isOnCooldown(defender.getOffhandItem()));
		csv.out("dvx", defender.getDeltaMovement().x).out("dvy", defender.getDeltaMovement().y).out("dvz", defender.getDeltaMovement().z);
		csv.out("avx", attacker.getDeltaMovement().x).out("avy", attacker.getDeltaMovement().y).out("avz", attacker.getDeltaMovement().z).end();
	}

	/** Complete attacks against a raised shield. */
	static void shieldAttacks() throws Exception {
		Csv csv = new Csv("shield_attack");
		for (String weapon : new String[]{"air", "diamond_sword", "netherite_axe", "mace"}) for (double fall : new double[]{0, 6}) for (boolean sprint : new boolean[]{false, true}) for (int ticker : new int[]{4, 100}) for (int kb : new int[]{0, 2}) {
			clear();
			ServerPlayer defender = player(0, Y, 2, 180, 0);
			defender.setItemInHand(InteractionHand.OFF_HAND, item("shield", Map.of()));
			settle(defender);
			defender.startUsingItem(InteractionHand.OFF_HAND);
			field(LivingEntity.class, "useItemRemaining").setInt(defender, 71900);
			ServerPlayer attacker = player(0, Y, 0, 0, 0);
			attacker.setItemInHand(InteractionHand.MAIN_HAND, item(weapon, kb > 0 && !weapon.equals("air") ? Map.of("knockback", kb) : Map.of()));
			settle(attacker);
			ticker(attacker, ticker);
			attacker.setSprinting(sprint);
			attacker.setOnGround(fall == 0);
			attacker.fallDistance = fall;
			attacker.setDeltaMovement(0, fall > 0 ? -0.5 : 0, 0.2);
			float h = total(defender);
			attacker.attack(defender);
			csv.in("weapon", weapon).in("fall", fall).in("sprint", sprint).in("ticker", ticker).in("knockback", kb);
			csv.out("damage", h - total(defender)).out("fallAfter", attacker.fallDistance).out("avy", attacker.getDeltaMovement().y).out("avz", attacker.getDeltaMovement().z);
			csv.out("sprinting", attacker.isSprinting()).out("weaponDamage", attacker.getMainHandItem().getDamageValue()).out("exhaustion", exhaustion(attacker));
			csv.out("shieldDamage", defender.getOffhandItem().getDamageValue()).out("blocking", defender.isUsingItem()).end();
		}
		csv.write();
	}

	static void falls() throws Exception {
		Csv csv = new Csv("fall");
		for (double distance : new double[]{0.5, 1, 2.9, 3, 3.01, 3.5, 4, 4.5, 7.3, 10, 15.9, 23, 40}) for (int feather : new int[]{0, 1, 2, 4}) for (int prot : new int[]{0, 4}) for (int jump : new int[]{0, 1, 2}) for (String armor : new String[]{"none", "iron"}) {
			if (armor.equals("none") && (feather > 0 || prot > 0)) continue;
			clear();
			ServerPlayer p = player(0, Y, 0, 0, 0);
			armor(p, armor, prot);
			if (feather > 0) {
				ItemStack boots = p.getItemBySlot(EquipmentSlot.FEET);
				boots.enchant(ench("feather_falling"), feather);
			}
			if (jump > 0) effect(p, MobEffects.JUMP_BOOST, jump);
			settle(p);
			float h = total(p);
			p.causeFallDamage(distance, 1.0f, level.damageSources().fall());
			csv.in("distance", distance).in("feather", feather).in("prot", prot).in("jump", jump).in("armor", armor);
			csv.out("damage", h - total(p)).out("armorDamage", p.getItemBySlot(EquipmentSlot.CHEST).getDamageValue()).end();
		}
		csv.write();
	}

	static final double[][] OFFSETS = {{0, 0, 0}, {1, 0, 0}, {0.5, 0, 0.5}, {2, 0, 1}, {0, 1.5, 0}, {0, 0.4, 0}, {-3, 0.5, 2}, {4, 0, 0}, {5.5, 0, 0}, {0, 3, 4}, {7, 0, 0}, {11, 0, 0}, {-1, 0, -1.2}, {0, -0.5, 0}};

	/** TNT (4), end crystals (6) and respawn anchors (5): damage and knockback. */
	static void explosions() throws Exception {
		Csv csv = new Csv("explosion");
		for (float power : new float[]{1, 4, 5, 6}) for (double[] o : OFFSETS) for (String armor : new String[]{"none", "iron", "netherite"}) for (int blast : new int[]{0, 4}) for (String type : new String[]{"zombie", "player"}) {
			if (blast > 0 && !armor.equals("iron")) continue;
			clear();
			LivingEntity target = living(type, new Vec3(o[0], Y + 10 + o[1], o[2]));
			armor(target, armor, 0);
			if (blast > 0) for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) target.getItemBySlot(s).enchant(ench("blast_protection"), blast);
			settle(target);
			target.setDeltaMovement(Vec3.ZERO);
			target.setOnGround(true);
			float h = total(target);
			Vec3 push = capturePush(target, () -> level.explode(null, 0, Y + 10, 0, power, net.minecraft.world.level.Level.ExplosionInteraction.NONE));
			csv.in("power", power).in("dx", o[0]).in("dy", o[1]).in("dz", o[2]).in("armor", armor).in("blast", blast).in("target", type);
			csv.out("damage", h - total(target)).out("vx", push.x).out("vy", push.y).out("vz", push.z).end();
		}
		csv.write();
	}

	static void windCharges() throws Exception {
		Csv csv = new Csv("wind_charge");
		for (double[] o : OFFSETS) for (String type : new String[]{"zombie", "player"}) for (double res : new double[]{0, 0.4}) {
			clear();
			LivingEntity target = living(type, new Vec3(o[0], Y + 10 + o[1], o[2]));
			settle(target);
			target.getAttribute(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE).setBaseValue(res);
			target.setDeltaMovement(Vec3.ZERO);
			WindCharge charge = new WindCharge(level, 0, Y + 10, 0, Vec3.ZERO);
			var explode = WindCharge.class.getDeclaredMethod("explode", Vec3.class);
			explode.setAccessible(true);
			float h = total(target);
			explode.invoke(charge, new Vec3(0, Y + 10, 0));
			csv.in("dx", o[0]).in("dy", o[1]).in("dz", o[2]).in("target", type).in("res", res);
			csv.out("damage", h - total(target)).out("vx", target.getDeltaMovement().x).out("vy", target.getDeltaMovement().y).out("vz", target.getDeltaMovement().z).end();
		}
		csv.write();
	}

	static void smashAoe() throws Exception {
		Csv csv = new Csv("smash_aoe");
		for (double fall : new double[]{1.6, 5, 5.1, 12}) for (double[] o : new double[][]{{1, 0, 0}, {0, 0, 2}, {2, 0, 2}, {0, 1.5, 1}, {3.4, 0, 0}, {3.6, 0, 0}, {-1, -0.5, 2}, {0, 0, 0}}) for (double res : new double[]{0, 0.4, 1}) {
			clear();
			ServerPlayer attacker = player(0, Y, -2, 0, 0);
			attacker.setItemInHand(InteractionHand.MAIN_HAND, item("mace", Map.of()));
			settle(attacker);
			LivingEntity target = living("zombie", new Vec3(0, Y, 0));
			settle(target);
			LivingEntity nearby = living("zombie", new Vec3(o[0], Y + o[1], o[2]));
			settle(nearby);
			nearby.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(res);
			nearby.setDeltaMovement(0.1, 0, -0.1);
			attacker.fallDistance = fall;
			attacker.setOnGround(false);
			target.setOnGround(true);
			attacker.attack(target);
			csv.in("fall", fall).in("dx", o[0]).in("dy", o[1]).in("dz", o[2]).in("res", res);
			csv.out("vx", nearby.getDeltaMovement().x).out("vy", nearby.getDeltaMovement().y).out("vz", nearby.getDeltaMovement().z).end();
		}
		csv.write();
	}

	static void windBurst() throws Exception {
		Csv csv = new Csv("wind_burst");
		for (int lvl = 1; lvl <= 3; lvl++) for (double fall : new double[]{1, 1.6, 4, 10}) for (double dy : new double[]{0, 0.6, 1.5}) for (double dist : new double[]{0.8, 2}) {
			clear();
			ServerPlayer attacker = player(0, Y + 5 + dy, 0, 0, 0);
			attacker.setItemInHand(InteractionHand.MAIN_HAND, item("mace", Map.of("wind_burst", lvl)));
			settle(attacker);
			LivingEntity target = living("zombie", new Vec3(0, Y + 5, dist));
			settle(target);
			attacker.fallDistance = fall;
			attacker.setOnGround(false);
			attacker.setDeltaMovement(0, -0.5, 0);
			target.setOnGround(false);
			target.setDeltaMovement(Vec3.ZERO);
			attacker.attack(target);
			csv.in("level", lvl).in("fall", fall).in("dy", dy).in("dist", dist);
			csv.out("avx", attacker.getDeltaMovement().x).out("avy", attacker.getDeltaMovement().y).out("avz", attacker.getDeltaMovement().z);
			csv.out("vx", target.getDeltaMovement().x).out("vy", target.getDeltaMovement().y).out("vz", target.getDeltaMovement().z).end();
		}
		csv.write();
	}

	static final String[] SPEARS = {"wooden_spear", "stone_spear", "copper_spear", "iron_spear", "golden_spear", "diamond_spear", "netherite_spear"};

	static void spearJabs() throws Exception {
		Csv csv = new Csv("spear_jab");
		Random r = new Random(7);
		for (int i = 0; i < 350; i++) {
			String spear = pick(r, SPEARS);
			double dist = pickD(r, 0.5, 1.5, 1.7, 1.9, 2.5, 3.5, 4.5, 4.7, 4.8, 4.95, 5.1, 6);
			double side = pickD(r, 0, 0, 0, 0.29, 0.35, 0.41, 0.45, 0.6);
			float pitch = (float) pickD(r, 0, 0, 0, 15, -15, 40);
			int sharp = r.nextInt(3) == 0 ? 1 + r.nextInt(5) : 0, kb = r.nextInt(4) == 0 ? 1 + r.nextInt(2) : 0;
			boolean sprint = r.nextBoolean();
			double move = pickD(r, 0, 0, 0.3);
			clear();
			ServerPlayer attacker = player(0, Y, 0, 0, pitch);
			Map<String, Integer> ench = new TreeMap<>();
			if (sharp > 0) ench.put("sharpness", sharp);
			if (kb > 0) ench.put("knockback", kb);
			attacker.setItemInHand(InteractionHand.MAIN_HAND, item(spear, ench));
			settle(attacker);
			ticker(attacker, 100);
			LivingEntity target = living("zombie", new Vec3(side, Y, dist)), behind = living("zombie", new Vec3(side, Y, dist + 0.7));
			settle(target);
			settle(behind);
			for (LivingEntity e : List.of(target, behind)) {
				e.setOnGround(true);
				e.setDeltaMovement(Vec3.ZERO);
			}
			attacker.setSprinting(sprint);
			attacker.setOnGround(true);
			attacker.setDeltaMovement(0, 0, 0.2);
			known(attacker, new Vec3(0, 0, move));
			float h = total(target), hb = total(behind);
			PiercingWeapon piercing = attacker.getMainHandItem().get(DataComponents.PIERCING_WEAPON);
			piercing.attack(attacker, EquipmentSlot.MAINHAND);
			csv.in("spear", spear).in("dist", dist).in("side", side).in("pitch", pitch).in("sharpness", sharp).in("knockback", kb).in("sprint", sprint).in("move", move);
			csv.out("damage", h - total(target)).out("behindDamage", hb - total(behind));
			csv.out("vx", target.getDeltaMovement().x).out("vy", target.getDeltaMovement().y).out("vz", target.getDeltaMovement().z);
			csv.out("avz", attacker.getDeltaMovement().z).out("sprinting", attacker.isSprinting());
			csv.out("weaponDamage", attacker.getMainHandItem().getDamageValue()).out("exhaustion", exhaustion(attacker)).end();
		}
		csv.write();
	}

	static void spearCharges() throws Exception {
		Csv csv = new Csv("spear_charge");
		Random r = new Random(8);
		for (int i = 0; i < 700; i++) {
			String spear = pick(r, SPEARS);
			int used = (int) pickD(r, 0, 5, 7, 8, 9, 11, 12, 13, 14, 15, 20, 40, 58, 63, 80, 120, 170, 260, 330);
			double speed = pickD(r, 0, 0.1, 0.2, 0.23, 0.2549, 0.26, 0.3, 0.45, 0.5, 0.55, 0.6, 0.7, 1.2);
			double tspeed = pickD(r, 0, 0, 0, 0.1, -0.2, 0.5);
			boolean mounted = r.nextInt(3) == 0;
			int sharp = r.nextInt(4) == 0 ? 3 : 0;
			clear();
			ServerPlayer attacker = player(0, Y, 0, 0, 0);
			attacker.setItemInHand(InteractionHand.MAIN_HAND, item(spear, sharp > 0 ? Map.of("sharpness", sharp) : Map.of()));
			settle(attacker);
			attacker.startUsingItem(InteractionHand.MAIN_HAND);
			LivingEntity target = living("zombie", new Vec3(0, Y, 3));
			settle(target);
			LivingEntity horse = null;
			if (mounted) {
				horse = living("horse", new Vec3(0, Y - 0.6, 3));
				settle(horse);
				target.startRiding(horse, true, false);
			}
			target.setOnGround(true);
			target.setDeltaMovement(Vec3.ZERO);
			known(attacker, new Vec3(0, 0, speed));
			known(mounted ? horse : target, new Vec3(0, 0, tspeed));
			float h = total(target);
			ItemStack stack = attacker.getUseItem();
			stack.get(DataComponents.KINETIC_WEAPON).damageEntities(stack, stack.getUseDuration(attacker) - used, attacker, EquipmentSlot.MAINHAND);
			csv.in("spear", spear).in("used", used).in("speed", speed).in("tspeed", tspeed).in("mounted", mounted).in("sharpness", sharp);
			csv.out("damage", h - total(target)).out("dismounted", mounted && !target.isPassenger());
			csv.out("vy", target.getDeltaMovement().y).out("vz", target.getDeltaMovement().z).out("weaponDamage", stack.getDamageValue()).end();
		}
		csv.write();
	}

	static void lunges() throws Exception {
		Csv csv = new Csv("lunge");
		for (int lvl = 1; lvl <= 3; lvl++) for (float yaw : new float[]{0, 45, -120}) for (float pitch : new float[]{0, 30, -60, 90}) for (int food : new int[]{6, 7, 20}) {
			clear();
			ServerPlayer attacker = player(0, Y, 0, yaw, pitch);
			attacker.setItemInHand(InteractionHand.MAIN_HAND, item("iron_spear", Map.of("lunge", lvl)));
			settle(attacker);
			ticker(attacker, 100);
			attacker.getFoodData().setFoodLevel(food);
			attacker.setDeltaMovement(0, 0.1, 0);
			attacker.getMainHandItem().get(DataComponents.PIERCING_WEAPON).attack(attacker, EquipmentSlot.MAINHAND);
			csv.in("level", lvl).in("yaw", yaw).in("pitch", pitch).in("food", food);
			csv.out("vx", attacker.getDeltaMovement().x).out("vy", attacker.getDeltaMovement().y).out("vz", attacker.getDeltaMovement().z);
			csv.out("weaponDamage", attacker.getMainHandItem().getDamageValue()).out("exhaustion", exhaustion(attacker)).end();
		}
		csv.write();
	}

	static void fireballs() throws Exception {
		Csv csv = new Csv("fireball");
		for (double[] d : new double[][]{{0, 0, 1}, {1, 0, 1}, {0.3, 0.8, -0.2}}) {
			clear();
			LargeFireball ball = new LargeFireball(EntityTypes.FIREBALL, level);
			ball.setPos(0, Y + 20, 0);
			ball.setDeltaMovement(new Vec3(d[0], d[1], d[2]).normalize().scale(0.1));
			for (int t = 1; t <= 12; t++) {
				ball.tick();
				csv.in("dx", d[0]).in("dy", d[1]).in("dz", d[2]).in("tick", t);
				csv.out("x", ball.getX()).out("y", ball.getY() - Y - 20).out("z", ball.getZ());
				csv.out("vx", ball.getDeltaMovement().x).out("vy", ball.getDeltaMovement().y).out("vz", ball.getDeltaMovement().z).end();
			}
		}
		csv.write();
	}

	/** Whether the server accepts an attack packet from a distance (ServerGamePacketListenerImpl#handleAttack). */
	static void reach() throws Exception {
		Csv csv = new Csv("reach");
		for (double dist = 1; dist <= 9; dist += 0.25) for (double dy : new double[]{0, 2.5, -3}) for (String type : new String[]{"zombie", "spider"}) {
			clear();
			ServerPlayer attacker = player(0, Y + 5, 0, 0, 0);
			settle(attacker);
			LivingEntity target = living(type, new Vec3(0, Y + 5 + dy, dist));
			settle(target);
			float h = total(target);
			attacker.connection.handleAttack(new net.minecraft.network.protocol.game.ServerboundAttackPacket(target.getId()));
			csv.in("dist", dist).in("dy", dy).in("target", type).out("hit", total(target) < h).end();
		}
		csv.write();
	}

	/** Natural regeneration and starvation over time. */
	static void food() throws Exception {
		Csv csv = new Csv("food");
		for (int[] f : new int[][]{{20, 5}, {20, 20}, {20, 0}, {18, 0}, {17, 0}, {0, 0}, {19, 6}}) for (float exhaustion : new float[]{0, 3.9f, 12}) {
			clear();
			ServerPlayer p = player(0, Y, 0, 0, 0);
			settle(p);
			p.setHealth(12);
			p.getFoodData().setFoodLevel(f[0]);
			p.getFoodData().setSaturation(f[1]);
			field(p.getFoodData().getClass(), "exhaustionLevel").setFloat(p.getFoodData(), exhaustion);
			for (int t = 1; t <= 400; t++) {
				p.getFoodData().tick(p);
				invulnerabilityTick(p);
				if (t % 5 != 0) continue;
				csv.in("food", f[0]).in("saturation", f[1]).in("exhaustion", exhaustion).in("tick", t);
				csv.out("health", p.getHealth()).out("foodAfter", p.getFoodData().getFoodLevel()).out("saturationAfter", p.getFoodData().getSaturationLevel()).out("exhaustionAfter", exhaustion(p)).end();
			}
		}
		csv.write();
	}

	/** Every damage type of the game against every kind of protection. */
	static void damageTypes() throws Exception {
		Csv csv = new Csv("damage_type");
		List<String> types = new ArrayList<>();
		level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).keySet().forEach(k -> types.add(k.getPath()));
		Collections.sort(types);
		String[] configs = {"plain", "armor", "protection", "fire_protection", "blast_protection", "projectile_protection", "feather_falling",
				"helmet", "resistance", "fire_resistance", "shield", "invulnerable_time", "easy", "hard"};
		for (String type : types) for (String config : configs) for (String cause : new String[]{"none", "zombie", "player"}) {
			if (cause.equals("player") && !config.equals("plain") && !config.equals("hard")) continue;
			clear();
			server.setDifficulty(config.equals("easy") ? Difficulty.EASY : config.equals("hard") ? Difficulty.HARD : Difficulty.NORMAL, true);
			ServerPlayer target = player(0, Y, 0, 0, 0);
			switch (config) {
				case "armor" -> armor(target, "iron", 0);
				case "helmet" -> target.setItemSlot(EquipmentSlot.HEAD, item("iron_helmet", Map.of()));
				case "protection", "fire_protection", "blast_protection", "projectile_protection" -> {
					armor(target, "iron", 0);
					for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) target.getItemBySlot(s).enchant(ench(config), 2);
				}
				case "feather_falling" -> target.setItemSlot(EquipmentSlot.FEET, item("iron_boots", Map.of("feather_falling", 3)));
				case "resistance" -> effect(target, MobEffects.RESISTANCE, 2);
				case "fire_resistance" -> effect(target, MobEffects.FIRE_RESISTANCE, 1);
				case "shield" -> {
					target.setItemInHand(InteractionHand.OFF_HAND, item("shield", Map.of()));
					target.startUsingItem(InteractionHand.OFF_HAND);
					field(LivingEntity.class, "useItemRemaining").setInt(target, 71900);
				}
			}
			settle(target);
			LivingEntity source = cause.equals("none") ? null : living(cause, new Vec3(0, Y, 2));
			DamageSource ds = damageSource(type, source);
			if (config.equals("invulnerable_time")) {
				target.hurtServer(level, damageSource("generic", null), 5);
				target.setHealth(1024);
				target.getFoodData().tick(target);
				field(target.getFoodData().getClass(), "exhaustionLevel").setFloat(target.getFoodData(), 0);
			}
			target.setOnGround(true);
			target.setDeltaMovement(Vec3.ZERO);
			float h = total(target);
			boolean success = target.hurtServer(level, ds, 8);
			csv.in("type", type).in("config", config).in("cause", cause);
			csv.out("damage", h - total(target)).out("success", success).out("knocked", target.getDeltaMovement().lengthSqr() > 1e-6);
			csv.out("helmetDamage", target.getItemBySlot(EquipmentSlot.HEAD).getDamageValue()).out("chestDamage", target.getItemBySlot(EquipmentSlot.CHEST).getDamageValue());
			csv.out("shieldDamage", target.getOffhandItem().getDamageValue()).out("exhaustion", exhaustion(target)).end();
		}
		server.setDifficulty(Difficulty.NORMAL, true);
		csv.write();
	}

	/** A second attack within the invulnerability time of the first one. */
	static void combos() throws Exception {
		Csv csv = new Csv("combo");
		for (String[] w : new String[][]{{"wooden_hoe", "netherite_axe"}, {"netherite_axe", "wooden_hoe"}, {"diamond_sword", "diamond_sword"}, {"air", "diamond_sword"}, {"stick", "mace"}})
			for (int gap : new int[]{0, 1, 9, 10, 15}) for (boolean sprint : new boolean[]{false, true}) for (int kb : new int[]{0, 2}) for (double fall : new double[]{0, 4}) {
				clear();
				ServerPlayer first = player(0, Y, 0, 0, 0), second = player(0, Y, 0, 0, 0);
				first.setItemInHand(InteractionHand.MAIN_HAND, item(w[0], Map.of()));
				second.setItemInHand(InteractionHand.MAIN_HAND, item(w[1], kb > 0 ? Map.of("knockback", kb) : Map.of()));
				settle(first);
				settle(second);
				ticker(first, 100);
				ticker(second, 100);
				LivingEntity target = living("cow", new Vec3(0, Y, 2)), bystander = living("cow", new Vec3(1.2, Y, 2));
				first.setOnGround(false); // no sweeping
				first.attack(target);
				for (int i = 0; i < gap; i++) invulnerabilityTick(target);
				target.setOnGround(true);
				target.setDeltaMovement(Vec3.ZERO);
				second.setSprinting(sprint);
				second.setOnGround(fall == 0);
				second.fallDistance = fall;
				second.setDeltaMovement(0.1, fall > 0 ? -0.3 : 0, 0.1);
				float h = total(target), bh = total(bystander);
				second.attack(target);
				csv.in("first", w[0]).in("second", w[1]).in("gap", gap).in("sprint", sprint).in("knockback", kb).in("fall", fall);
				csv.out("damage", h - total(target)).out("vy", target.getDeltaMovement().y).out("vz", target.getDeltaMovement().z);
				csv.out("avz", second.getDeltaMovement().z).out("sprinting", second.isSprinting()).out("fallAfter", second.fallDistance);
				csv.out("weaponDamage", second.getMainHandItem().getDamageValue()).out("exhaustion", exhaustion(second)).out("sideDamage", bh - total(bystander)).end();
			}
		csv.write();
	}

	static void critConditions() throws Exception {
		Csv csv = new Csv("crit");
		for (String state : new String[]{"none", "gliding", "slow_falling", "levitation", "blindness", "darkness", "riding", "water", "cobweb", "ladder", "sprinting", "ground"})
			for (String weapon : new String[]{"diamond_sword", "mace"}) for (double fall : new double[]{0, 0.1, 3}) for (double vy : new double[]{-0.3, 0.2}) {
				clear();
				BlockPos pos = new BlockPos(0, (int) Y + 5, 0);
				if (state.equals("water")) level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
				if (state.equals("ladder")) level.setBlock(pos, Blocks.LADDER.defaultBlockState(), 2);
				if (state.equals("cobweb")) level.setBlock(pos, Blocks.COBWEB.defaultBlockState(), 2);
				ServerPlayer attacker = player(0.5, Y + 5, 0.5, 0, 0);
				attacker.setItemInHand(InteractionHand.MAIN_HAND, item(weapon, Map.of()));
				settle(attacker);
				ticker(attacker, 100);
				switch (state) {
					case "gliding" -> attacker.startFallFlying();
					case "slow_falling" -> effect(attacker, MobEffects.SLOW_FALLING, 1);
					case "levitation" -> effect(attacker, MobEffects.LEVITATION, 1);
					case "blindness" -> effect(attacker, MobEffects.BLINDNESS, 1);
					case "darkness" -> effect(attacker, MobEffects.DARKNESS, 1);
					case "riding" -> attacker.startRiding(living("horse", new Vec3(0.5, Y + 5, 0.5)), true, false);
					case "sprinting" -> attacker.setSprinting(true);
					case "water" -> {
						var m = Entity.class.getDeclaredMethod("updateFluidInteraction");
						m.setAccessible(true);
						m.invoke(attacker);
					}
				}
				attacker.setOnGround(state.equals("ground"));
				attacker.setDeltaMovement(0, vy, 0);
				attacker.fallDistance = fall;
				LivingEntity target = living("cow", new Vec3(0.5, Y + 5, 2.5));
				float h = total(target);
				attacker.attack(target);
				csv.in("state", state).in("weapon", weapon).in("fall", fall).in("vy", vy).out("damage", h - total(target)).end();
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
			}
		csv.write();
	}

	static void burning() throws Exception {
		Csv csv = new Csv("burning");
		for (int aspect : new int[]{1, 2}) for (int prot : new int[]{0, 1, 2, 4}) for (int pieces : new int[]{1, 4}) for (int already : new int[]{0, 60, 300}) {
			clear();
			ServerPlayer attacker = player(0, Y, 0, 0, 0);
			attacker.setItemInHand(InteractionHand.MAIN_HAND, item("diamond_sword", Map.of("fire_aspect", aspect)));
			settle(attacker);
			ServerPlayer target = player(0, Y, 2, 0, 0);
			EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
			String[] parts = {"helmet", "chestplate", "leggings", "boots"};
			for (int i = 0; i < pieces; i++) target.setItemSlot(slots[i], item("iron_" + parts[i], prot > 0 ? Map.of("fire_protection", prot) : Map.of()));
			settle(target);
			target.setRemainingFireTicks(already);
			attacker.attack(target);
			csv.in("aspect", aspect).in("prot", prot).in("pieces", pieces).in("already", already).out("fire", target.getRemainingFireTicks()).end();
		}
		csv.write();
	}

	static void arrowHits() throws Exception {
		Csv csv = new Csv("arrow_hit");
		var hit = net.minecraft.world.entity.projectile.arrow.AbstractArrow.class.getDeclaredMethod("onHitEntity", net.minecraft.world.phys.EntityHitResult.class);
		hit.setAccessible(true);
		for (double speed : new double[]{0.3, 1, 1.7, 3, 3.15}) for (int power : new int[]{0, 1, 3, 5}) for (int punch : new int[]{0, 1, 2}) for (String armor : new String[]{"none", "diamond"}) for (double res : new double[]{0, 0.5}) {
			clear();
			ServerPlayer shooter = player(-10, Y, -10, 0, 0);
			ItemStack bow = item("bow", Map.of());
			if (power > 0) bow.enchant(ench("power"), power);
			if (punch > 0) bow.enchant(ench("punch"), punch);
			LivingEntity target = living("zombie", new Vec3(0, Y, 2));
			armor(target, armor, 0);
			settle(target);
			target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(res);
			target.setOnGround(true);
			target.setDeltaMovement(Vec3.ZERO);
			var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(level, shooter, item("arrow", Map.of()), bow);
			arrow.setPos(0, Y + 1, 1.5);
			arrow.setDeltaMovement(new Vec3(0.3, -0.1, 1).normalize().scale(speed));
			float h = total(target);
			hit.invoke(arrow, new net.minecraft.world.phys.EntityHitResult(target));
			csv.in("speed", speed).in("power", power).in("punch", punch).in("armor", armor).in("res", res);
			csv.out("damage", h - total(target)).out("vx", target.getDeltaMovement().x).out("vy", target.getDeltaMovement().y).out("vz", target.getDeltaMovement().z).end();
		}
		csv.write();
	}

	static void trajectories() throws Exception {
		Csv csv = new Csv("trajectory");
		for (String type : new String[]{"arrow", "snowball", "egg", "ender_pearl", "trident", "wind_charge"}) for (double[] v : new double[][]{{0, 0, 1.5}, {1, 1.2, -2}, {0, -0.5, 0.2}}) {
			clear();
			Entity e = BuiltInRegistries.ENTITY_TYPE.getValue(id(type)).create(level, EntitySpawnReason.COMMAND);
			e.setPos(0, Y + 40, 0);
			e.setDeltaMovement(v[0], v[1], v[2]);
			for (int t = 1; t <= 15; t++) {
				e.tick();
				csv.in("type", type).in("vx", v[0]).in("vy", v[1]).in("vz", v[2]).in("tick", t);
				csv.out("x", e.getX()).out("y", e.getY() - Y - 40).out("z", e.getZ()).end();
			}
		}
		csv.write();
	}

	static void effects() throws Exception {
		Csv csv = new Csv("effect");
		var tickEffects = LivingEntity.class.getDeclaredMethod("tickEffects");
		tickEffects.setAccessible(true);
		Map<String, Holder<net.minecraft.world.effect.MobEffect>> effects = new LinkedHashMap<>();
		effects.put("poison", MobEffects.POISON);
		effects.put("wither", MobEffects.WITHER);
		effects.put("regeneration", MobEffects.REGENERATION);
		effects.put("hunger", MobEffects.HUNGER);
		effects.put("instant_health", MobEffects.INSTANT_HEALTH);
		effects.put("instant_damage", MobEffects.INSTANT_DAMAGE);
		for (var entry : effects.entrySet()) for (int lvl = 1; lvl <= 3; lvl++) for (String type : new String[]{"player", "zombie"}) for (int duration : entry.getKey().startsWith("instant") ? new int[]{1} : new int[]{90, 133}) {
			clear();
			LivingEntity e = living(type, new Vec3(0, Y, 0));
			settle(e);
			e.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
			e.setHealth(50);
			e.addEffect(new MobEffectInstance(entry.getValue(), duration, lvl - 1));
			for (int t = 1; t <= 140; t++) {
				invulnerabilityTick(e);
				tickEffects.invoke(e);
				if (t % 4 != 0) continue;
				csv.in("effect", entry.getKey()).in("level", lvl).in("target", type).in("duration", duration).in("tick", t);
				csv.out("health", e.getHealth()).out("exhaustion", e instanceof ServerPlayer p ? num(exhaustion(p)) : "").end();
			}
		}
		csv.write();
	}

	static void absorption() throws Exception {
		Csv csv = new Csv("absorption");
		for (float amount : new float[]{2, 4, 7, 20}) for (float first : new float[]{0, 1, 3, 6}) for (float damage : new float[]{1, 5, 9, 25}) for (String type : new String[]{"player"}) {
			clear();
			ServerPlayer target = player(0, Y, 0, 0, 0);
			settle(target);
			effect(target, MobEffects.ABSORPTION, 5);
			target.setAbsorptionAmount(amount);
			DamageSource ds = damageSource("player_attack", living("zombie", new Vec3(0, Y, 2)));
			if (first > 0) target.hurtServer(level, ds, first);
			target.hurtServer(level, ds, damage);
			csv.in("amount", amount).in("first", first).in("damage", damage);
			csv.out("health", target.getHealth()).out("absorption", target.getAbsorptionAmount()).out("exhaustion", exhaustion(target)).end();
		}
		csv.write();
	}

	/** Enchantments and potions which work differently on certain mobs. */
	static void entityTypes() throws Exception {
		Csv csv = new Csv("entity_type");
		List<String> types = new ArrayList<>();
		for (var type : BuiltInRegistries.ENTITY_TYPE) {
			if (type.create(level, EntitySpawnReason.COMMAND) instanceof LivingEntity) types.add(BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath());
		}
		types.removeAll(List.of("armor_stand", "ender_dragon", "mannequin")); // no regular mobs
		Collections.sort(types);
		ServerPlayer attacker = null;
		for (String type : types) for (String ench : new String[]{"smite", "bane_of_arthropods", "impaling"}) {
			clear();
			attacker = player(0, Y, 0, 0, 0);
			attacker.setItemInHand(InteractionHand.MAIN_HAND, item(ench.equals("impaling") ? "trident" : "diamond_sword", Map.of(ench, 5)));
			settle(attacker);
			LivingEntity target = living(type, new Vec3(0, Y, 3));
			float base = (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
			float enchanted = net.minecraft.world.item.enchantment.EnchantmentHelper.modifyDamage(level, attacker.getMainHandItem(), target, damageSource("player_attack", attacker), base);
			csv.in("target", type).in("ench", ench).out("bonus", enchanted - base);
			csv.out("inverted", target.isInvertedHealAndHarm()).out("poison", target.canBeAffected(new MobEffectInstance(MobEffects.POISON, 100))).end();
		}
		csv.write();
	}

	/** Explosions with blocks in between: the exposure of an entity. */
	static void cover() throws Exception {
		Csv csv = new Csv("cover");
		var layouts = new LinkedHashMap<String, int[][]>();
		layouts.put("floor", new int[0][]);
		layouts.put("low_wall", new int[][]{{1, 0, -1}, {1, 0, 0}, {1, 0, 1}});
		layouts.put("high_wall", new int[][]{{1, 0, -1}, {1, 0, 0}, {1, 0, 1}, {1, 1, -1}, {1, 1, 0}, {1, 1, 1}});
		layouts.put("pillar", new int[][]{{1, 0, 0}, {1, 1, 0}, {1, 2, 0}});
		layouts.put("obsidian", new int[][]{{0, -1, 0}, {0, 0, 1}});
		for (var layout : layouts.entrySet()) for (double[] at : new double[][]{{2.5, 0, 0.5}, {3.3, 0, 0.9}, {2.3, 1, -0.3}, {0.5, 0, 2.5}, {-1.2, 0, 0.5}}) for (double[] from : new double[][]{{0.5, 0, 0.5}, {0.5, 1, 0.5}, {0.2, 0.0625, 0.7}}) for (String type : new String[]{"player", "spider"}) {
			clear();
			for (int[] b : layout.getValue()) level.setBlock(new BlockPos(b[0], (int) Y + b[1], b[2]), Blocks.OBSIDIAN.defaultBlockState(), 2);
			LivingEntity target = living(type, new Vec3(at[0], Y + at[1], at[2]));
			csv.in("layout", layout.getKey()).in("x", at[0]).in("y", at[1]).in("z", at[2]).in("fx", from[0]).in("fy", from[1]).in("fz", from[2]).in("target", type);
			csv.out("exposure", net.minecraft.world.level.ServerExplosion.getSeenPercent(new Vec3(from[0], Y + from[1], from[2]), target)).end();
			for (int[] b : layout.getValue()) level.setBlock(new BlockPos(b[0], (int) Y + b[1], b[2]), (b[1] < 0 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
		}
		csv.write();
	}

	// ---------------------------------------------------------------- helpers

	static ServerPlayer player(double x, double y, double z, float yaw, float pitch) throws Exception {
		var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "oracle"), false);
		ServerPlayer player = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(new ChannelHandler[]{connection});
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		var loaded = player.connection.getClass().getDeclaredMethod("markClientLoaded");
		loaded.setAccessible(true);
		loaded.invoke(player.connection);
		player.setGameMode(GameType.SURVIVAL);
		player.snapTo(x, y, z, yaw, pitch);
		player.setYHeadRot(yaw);
		player.setOldPosAndRot();
		player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1024);
		player.setHealth(1024);
		player.setOnGround(true);
		player.fallDistance = 0;
		player.setDeltaMovement(Vec3.ZERO);
		return player;
	}

	static LivingEntity living(String type, Vec3 at) throws Exception {
		if (type.equals("player")) return player(at.x, at.y, at.z, 0, 0);
		LivingEntity e = (LivingEntity) BuiltInRegistries.ENTITY_TYPE.getValue(id(type)).create(level, EntitySpawnReason.COMMAND);
		if (e instanceof Mob mob) mob.setNoAi(true);
		e.snapTo(at.x, at.y, at.z, 0, 0);
		e.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1024);
		e.setHealth(1024);
		e.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
		if (!level.addFreshEntity(e)) throw new IllegalStateException("could not add " + type);
		return e;
	}

	/** Applies equipment attributes and resets everything a tick may have changed. */
	static void settle(LivingEntity e) throws Exception {
		var m = LivingEntity.class.getDeclaredMethod("detectEquipmentUpdates");
		m.setAccessible(true);
		m.invoke(e);
		e.setHealth(1024);
	}

	static void invulnerabilityTick(LivingEntity e) {
		if (e.invulnerableTime > 0) e.invulnerableTime--;
	}

	static void armor(LivingEntity e, String material, int prot) {
		if (material.equals("none")) return;
		String[] parts = {"helmet", "chestplate", "leggings", "boots"};
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		for (int i = 0; i < 4; i++) e.setItemSlot(slots[i], item(material + "_" + parts[i], prot > 0 ? Map.of("protection", prot) : Map.of()));
	}

	static ItemStack item(String name, Map<String, Integer> enchantments) {
		if (name.equals("air")) return ItemStack.EMPTY;
		var item = BuiltInRegistries.ITEM.getValue(id(name));
		ItemStack stack = new ItemStack(item);
		if (stack.isEmpty()) throw new IllegalArgumentException(name);
		enchantments.forEach((k, v) -> stack.enchant(ench(k), v));
		return stack;
	}

	static Holder<net.minecraft.world.item.enchantment.Enchantment> ench(String name) {
		return level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(ResourceKey.create(Registries.ENCHANTMENT, id(name)));
	}

	static DamageSource damageSource(String type, Entity entity) {
		return new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(ResourceKey.create(Registries.DAMAGE_TYPE, id(type))), entity);
	}

	static void effect(LivingEntity e, Holder<net.minecraft.world.effect.MobEffect> effect, int lvl) {
		e.addEffect(new MobEffectInstance(effect, 10000, lvl - 1));
	}

	static Vec3 capturePush(LivingEntity e, Runnable action) {
		action.run();
		return e.getDeltaMovement();
	}

	static void known(Entity e, Vec3 movement) throws Exception {
		if (e instanceof ServerPlayer p) p.setKnownMovement(movement);
		else {
			for (String name : new String[]{"lastKnownSpeed", "lastKnownPosition"}) {
				try {
					Field f = field(Entity.class, name);
					f.set(e, name.endsWith("Speed") ? movement : e.position());
				} catch (NoSuchFieldException ignored) {}
			}
		}
	}

	static void clear() {
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) server.getPlayerList().remove(p);
		List<Entity> all = new ArrayList<>();
		level.getAllEntities().forEach(all::add);
		all.forEach(Entity::discard);
	}

	static float total(LivingEntity e) { return e.getHealth(); }
	static void ticker(LivingEntity e, int v) throws Exception { field(LivingEntity.class, "attackStrengthTicker").setInt(e, v); }
	static float exhaustion(ServerPlayer p) throws Exception { return field(p.getFoodData().getClass(), "exhaustionLevel").getFloat(p.getFoodData()); }
	static Identifier id(String s) { return Identifier.withDefaultNamespace(s); }

	static Field field(Class<?> c, String name) throws NoSuchFieldException {
		Field f = c.getDeclaredField(name);
		f.setAccessible(true);
		return f;
	}

	static String pick(Random r, String[] a) { return a[r.nextInt(a.length)]; }
	static double pickD(Random r, double... a) { return a[r.nextInt(a.length)]; }
	static String num(double d) { String s = String.format(Locale.ROOT, "%.5f", d); return s.equals("-0.00000") ? "0.00000" : s; }

	static String enchString(Map<String, Integer> ench) {
		StringJoiner j = new StringJoiner("+");
		ench.forEach((k, v) -> j.add(k + ":" + v));
		return j.toString();
	}

	static class Csv {
		final String name;
		final List<String> lines = new ArrayList<>();
		LinkedHashMap<String, String> row = new LinkedHashMap<>();

		Csv(String name) { this.name = name; }
		Csv in(String k, Object v) { row.put("in." + k, str(v)); return this; }
		Csv out(String k, Object v) { row.put("out." + k, str(v)); return this; }
		String str(Object v) { return v instanceof Double || v instanceof Float ? num(((Number) v).doubleValue()) : String.valueOf(v); }

		void end() {
			if (lines.isEmpty()) lines.add(String.join(",", row.keySet()));
			lines.add(String.join(",", row.values()));
			row = new LinkedHashMap<>();
		}

		void write() throws Exception {
			Files.write(outDir.resolve(name + ".csv"), lines);
			System.out.println("ORACLE " + name + ": " + (lines.size() - 1) + " scenarios");
		}
	}
}
