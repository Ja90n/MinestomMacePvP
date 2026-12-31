package io.github.togar2.pvp.feature.cooldown;

import io.github.togar2.pvp.feature.FeatureType;
import io.github.togar2.pvp.feature.RegistrableFeature;
import io.github.togar2.pvp.feature.config.DefinedFeature;
import io.github.togar2.pvp.feature.config.FeatureConfiguration;
import io.github.togar2.pvp.utils.CombatVersion;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerTickEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.event.trait.EntityInstanceEvent;
import net.minestom.server.tag.Tag;
import net.minestom.server.utils.MathUtils;

/**
 * Vanilla implementation of {@link AttackCooldownFeature}
 */
public class VanillaAttackCooldownFeature implements AttackCooldownFeature, RegistrableFeature {
	public static final DefinedFeature<VanillaAttackCooldownFeature> DEFINED = new DefinedFeature<>(
			FeatureType.ATTACK_COOLDOWN, VanillaAttackCooldownFeature::new,
			VanillaAttackCooldownFeature::initPlayer,
			FeatureType.VERSION
	);
	
	public static final Tag<Long> LAST_ATTACKED_TICKS = Tag.Long("lastAttackedTicks");
	
	private final FeatureConfiguration configuration;
	private CombatVersion version;
	
	public VanillaAttackCooldownFeature(FeatureConfiguration configuration) {
		this.configuration = configuration;
	}
	
	/**
	 * The attack strength of a new player object starts at zero, so players are also on cooldown after joining or respawning.
	 */
	public static void initPlayer(Player player, boolean firstInit) {
		player.setTag(LAST_ATTACKED_TICKS, player.getAliveTicks());
	}
	
	@Override
	public void initDependencies() {
		this.version = configuration.get(FeatureType.VERSION);
	}
	
	public static final Tag<ItemStack> LAST_MAIN_HAND_ITEM = Tag.Transient("minestompvp:last_main_hand_item");
	
	@Override
	public void init(EventNode<EntityInstanceEvent> node) {
		// Vanilla (Player#tick) resets the attack strength when the held item type changed since the previous tick.
		// This happens during the tick and not while processing the slot change packet, so an attack in the same
		// tick as a hotbar swap still uses the cooldown of the previously held item.
		// Swinging does not reset the cooldown server side in vanilla, only actual attacks do.
		node.addListener(EventListener.builder(PlayerTickEvent.class).handler(event -> {
			Player player = event.getPlayer();
			ItemStack current = player.getItemInMainHand();
			ItemStack last = player.hasTag(LAST_MAIN_HAND_ITEM) ? player.getTag(LAST_MAIN_HAND_ITEM) : ItemStack.AIR;
			if (!last.equals(current)) {
				// The tick counter increases at the end of this tick, the attack strength is zero after that
				if (last.material() != current.material()) player.setTag(LAST_ATTACKED_TICKS, player.getAliveTicks() + 1);
				player.setTag(LAST_MAIN_HAND_ITEM, current);
			}
		}).build());
	}
	
	@Override
	public void resetCooldownProgress(Player player) {
		player.setTag(LAST_ATTACKED_TICKS, player.getAliveTicks());
	}
	
	@Override
	public double getAttackCooldownProgress(Player player) {
		if (version.legacy()) return 1.0;
		
		Long lastAttacked = player.getTag(LAST_ATTACKED_TICKS);
		if (lastAttacked == null) return 1.0;
		
		long timeSinceLastAttacked = player.getAliveTicks() - lastAttacked;
		
		return MathUtils.clamp(
				(timeSinceLastAttacked + 0.5) / getAttackCooldownProgressPerTick(player),
				0, 1
		);
	}
	
	protected double getAttackCooldownProgressPerTick(Player player) {
		return (1 / player.getAttributeValue(Attribute.ATTACK_SPEED)) * 20;
	}
}
