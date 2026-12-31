package io.github.togar2.pvp.test;

import io.github.togar2.pvp.feature.CombatFeatures;
import io.github.togar2.pvp.feature.FeatureType;
import io.github.togar2.pvp.feature.attack.AttackValues;
import io.github.togar2.pvp.feature.attack.CriticalFeature;
import io.github.togar2.pvp.feature.attack.VanillaCriticalFeature;
import io.github.togar2.pvp.feature.fall.VanillaFallFeature;
import io.github.togar2.pvp.utils.FluidUtil;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.instance.block.Block;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class CriticalHitTest {
	
	@BeforeAll
	static void setup() {
		TestEnvironment.init();
	}
	
	@Test
	@DisplayName("Critical hits need a fall distance, the current velocity does not matter")
	void testFallDistanceRequired() {
		CriticalFeature criticalFeature = CombatFeatures.modernVanilla().get(FeatureType.CRITICAL);
		assertTrue(criticalFeature instanceof VanillaCriticalFeature);
		InstanceContainer instance = net.minestom.server.MinecraftServer.getInstanceManager().createInstanceContainer();
		Player player = TestEnvironment.createPlayer(instance, new Pos(0, 50, 0));
		AttackValues.PreCritical strongAttack = new AttackValues.PreCritical(5.0f, 0.0f, 1.0, true, false, 0, 0);
		player.refreshOnGround(false);
		
		player.setTag(VanillaFallFeature.FALL_DISTANCE, 0.0);
		assertFalse(criticalFeature.shouldCrit(player, strongAttack), "No critical hit without fall distance");
		player.setTag(VanillaFallFeature.FALL_DISTANCE, 0.1);
		assertTrue(criticalFeature.shouldCrit(player, strongAttack));
		
		// Vanilla does not check slow falling, it resets the fall distance every tick instead
		player.addEffect(new Potion(PotionEffect.SLOW_FALLING, (byte) 0, 100));
		assertTrue(criticalFeature.shouldCrit(player, strongAttack));
		player.addEffect(new Potion(PotionEffect.BLINDNESS, (byte) 0, 100));
		assertFalse(criticalFeature.shouldCrit(player, strongAttack), "Blindness prevents critical hits");
	}
	
	@Test
	@DisplayName("shouldCrit checks water properly (touching water prevents crit)")
	void testWaterPreventsCrit() {
		CriticalFeature criticalFeature = CombatFeatures.modernVanilla().get(FeatureType.CRITICAL);
		
		InstanceContainer instance = net.minestom.server.MinecraftServer.getInstanceManager().createInstanceContainer();
		Player player = TestEnvironment.createPlayer(instance, new Pos(10.5, 50.0, 10.5));
		
		AttackValues.PreCritical strongAttack = new AttackValues.PreCritical(5.0f, 0.0f, 1.0, true, false, 0, 0);
		player.refreshOnGround(false);
		player.setTag(VanillaFallFeature.FALL_DISTANCE, 1.0); // falling
		player.setSprinting(false);
		
		// In air without water -> shouldCrit = true
		assertFalse(FluidUtil.isTouchingWater(player), "Player should not initially be touching water");
		assertTrue(criticalFeature.shouldCrit(player, strongAttack),
				"Player falling in air should crit");
		
		// Place water at player position
		instance.setBlock(10, 50, 10, Block.WATER);
		assertTrue(FluidUtil.isTouchingWater(player), "Player should now be touching water");
		assertFalse(criticalFeature.shouldCrit(player, strongAttack),
				"Player touching water must NOT land a critical hit");
		
		// Remove water (set back to air)
		instance.setBlock(10, 50, 10, Block.AIR);
		assertFalse(FluidUtil.isTouchingWater(player), "Player should no longer be touching water");
		assertTrue(criticalFeature.shouldCrit(player, strongAttack),
				"Player should crit again once out of water");
	}
	
	@Test
	@DisplayName("Gliding with an elytra does not prevent critical hits")
	void testElytraAllowsCrit() {
		CriticalFeature criticalFeature = CombatFeatures.modernVanilla().get(FeatureType.CRITICAL);
		InstanceContainer instance = net.minestom.server.MinecraftServer.getInstanceManager().createInstanceContainer();
		Player player = TestEnvironment.createPlayer(instance, new Pos(0, 50, 0));

		AttackValues.PreCritical strongAttack = new AttackValues.PreCritical(5.0f, 0.0f, 1.0, true, false, 0, 0);
		player.refreshOnGround(false);
		player.setTag(VanillaFallFeature.FALL_DISTANCE, 1.0); // falling
		player.setSprinting(false);

		// Without elytra flight -> crit should be true
		assertTrue(criticalFeature.shouldCrit(player, strongAttack), "Falling player without elytra should crit");

		// With elytra flight -> still a crit, Player#canCriticalAttack does not check it
		player.setFlyingWithElytra(true);
		assertTrue(player.isFlyingWithElytra());
		assertTrue(criticalFeature.shouldCrit(player, strongAttack), "Player flying with elytra can crit");

		// Stop elytra flight -> crit should be true again
		player.setFlyingWithElytra(false);
		assertTrue(criticalFeature.shouldCrit(player, strongAttack), "Player no longer flying with elytra should crit again");
	}
}
