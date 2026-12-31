package io.github.togar2.pvp.feature.block;

import java.util.concurrent.ThreadLocalRandom;

import io.github.togar2.pvp.damage.DamageTypeInfo;
import io.github.togar2.pvp.enums.Tool;
import io.github.togar2.pvp.events.DamageBlockEvent;
import io.github.togar2.pvp.feature.FeatureType;
import io.github.togar2.pvp.feature.config.DefinedFeature;
import io.github.togar2.pvp.feature.config.FeatureConfiguration;
import io.github.togar2.pvp.feature.cooldown.ItemCooldownFeature;
import io.github.togar2.pvp.feature.item.ItemDamageFeature;
import io.github.togar2.pvp.utils.CombatVersion;
import net.kyori.adventure.sound.Sound;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.ServerFlag;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.entity.damage.Damage;
import net.minestom.server.entity.metadata.LivingEntityMeta;
import net.minestom.server.entity.metadata.projectile.AbstractArrowMeta;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.item.Material;
import net.minestom.server.sound.SoundEvent;

/**
 * Vanilla implementation of {@link BlockFeature}
 */
public class VanillaBlockFeature implements BlockFeature {
	public static final DefinedFeature<VanillaBlockFeature> DEFINED = new DefinedFeature<>(
			FeatureType.BLOCK, VanillaBlockFeature::new,
			FeatureType.ITEM_DAMAGE, FeatureType.ITEM_COOLDOWN, FeatureType.VERSION
	);
	
	private final FeatureConfiguration configuration;
	
	private ItemDamageFeature itemDamageFeature;
	private ItemCooldownFeature itemCooldownFeature;
	private CombatVersion version;
	
	public VanillaBlockFeature(FeatureConfiguration configuration) {
		this.configuration = configuration;
	}
	
	@Override
	public void initDependencies() {
		this.itemDamageFeature = configuration.get(FeatureType.ITEM_DAMAGE);
		this.itemCooldownFeature = configuration.get(FeatureType.ITEM_COOLDOWN);
		this.version = configuration.get(FeatureType.VERSION);
	}
	
	protected boolean isPiercing(Damage damage) {
		Entity source = damage.getSource();
		if (source != null && source.getEntityMeta() instanceof AbstractArrowMeta) {
			return ((AbstractArrowMeta) source.getEntityMeta()).getPiercingLevel() > 0;
		}
		
		return false;
	}
	
	@Override
	public boolean isDamageBlocked(LivingEntity entity, Damage damage) {
		if (damage.getAmount() <= 0) return false;
		DamageTypeInfo info = DamageTypeInfo.of(damage.getType());
		
		// If damage is blockable, doesn't bypass armor, no piercing, and a shield is active
		if (!info.unblockable() && (version.modern() || !info.bypassesArmor()) && !isPiercing(damage)
				&& entity.getEntityMeta() instanceof LivingEntityMeta meta
				&& meta.isHandActive() && entity.getItemInHand(meta.getActiveHand()).material() == Material.SHIELD) {
			if (version.legacy()) return true;
			
			// Vanilla 5-tick shield warm-up delay
			if (entity instanceof Player player && player.getCurrentItemUseTime() < 5) {
				return false;
			}
			
			net.minestom.server.coordinate.Point attackerPos = damage.getSourcePosition();
			if (attackerPos == null && damage.getSource() != null) {
				attackerPos = damage.getSource().getPosition();
			}
			
			if (attackerPos != null) {
				Pos entityPos = entity.getPosition();
				
				// Calculate horizontal viewing vector without pitch (vanilla blockedByShield parity)
				Vec entityRotation = entityPos.withPitch(0.0f).direction().withY(0).normalize();
				Vec attackerDirection = entityPos.asVec().sub(attackerPos.asVec()).withY(0);
				if (attackerDirection.isZero()) return true;
				attackerDirection = attackerDirection.normalize();
				
				// Dot product is lower than zero when the angle between the vectors is >90 degrees
				return attackerDirection.dot(entityRotation) < 0.0;
			}
		}
		
		return false;
	}
	
	@Override
	public boolean applyBlock(LivingEntity entity, Damage damage) {
		float amount = damage.getAmount();
		float resultingDamage = version.legacy() ? Math.max(0, (amount + 1) * 0.5f) : 0;
		
		DamageBlockEvent damageBlockEvent = new DamageBlockEvent(entity, amount, resultingDamage, false);
		EventDispatcher.call(damageBlockEvent);
		if (damageBlockEvent.isCancelled()) return false;
		damage.setAmount(damageBlockEvent.getResultingDamage());
		
		if (amount >= 3 && entity instanceof Player) {
			int shieldDamage = 1 + (int) Math.floor(amount);
			PlayerHand hand = ((LivingEntityMeta) entity.getEntityMeta()).getActiveHand();
			itemDamageFeature.damageEquipment(
					entity,
					hand == PlayerHand.MAIN ?
							EquipmentSlot.MAIN_HAND : EquipmentSlot.OFF_HAND,
					shieldDamage
			);
			
			if (entity.getItemInHand(hand).isAir()) {
				((LivingEntityMeta) entity.getEntityMeta()).setHandActive(false);
				entity.getViewersAsAudience().playSound(Sound.sound(
						SoundEvent.ITEM_SHIELD_BREAK, Sound.Source.PLAYER,
						0.8f, 0.8f + ThreadLocalRandom.current().nextFloat(0.4f)
				));
			}
		}
		
		// Take shield hit (knockback and disabling)
		DamageTypeInfo info = DamageTypeInfo.of(damage.getType());
		if (!info.projectile() && (damage.getSource() == null ? damage.getAttacker() : damage.getSource()) instanceof LivingEntity attacker)
			takeShieldHit(entity, attacker, damageBlockEvent.knockbackAttacker());
		
		return resultingDamage == 0;
	}
	
	protected void takeShieldHit(LivingEntity entity, LivingEntity attacker, boolean applyKnockback) {
		if (version.modern()) {
			// Vanilla LivingEntity#blockedByItem: the defender is pushed towards the attacker first,
			// the regular damage knockback which follows is stronger and pushes them away from the attacker
			double dx = entity.getPosition().x() - attacker.getPosition().x();
			double dz = entity.getPosition().z() - attacker.getPosition().z();
			double strength = 0.5 * Math.max(0.0, 1.0 - entity.getAttributeValue(Attribute.KNOCKBACK_RESISTANCE)) * ServerFlag.SERVER_TICKS_PER_SECOND;
			if (strength > 0 && dx * dx + dz * dz >= 1.0E-5) {
				Vec velocity = entity.getVelocity();
				Vec direction = new Vec(dx, 0, dz).normalize().mul(strength);
				entity.setVelocity(new Vec(
						velocity.x() / 2 - direction.x(),
						entity.isOnGround() ? Math.min(0.4 * ServerFlag.SERVER_TICKS_PER_SECOND, velocity.y() / 2 + strength) : velocity.y(),
						velocity.z() / 2 - direction.z()
				));
			}
		}
		
		if (applyKnockback) {
			Pos entityPos = entity.getPosition();
			Pos attackerPos = attacker.getPosition();
			attacker.takeKnockback(0.5F,
					attackerPos.x() - entityPos.x(),
					attackerPos.z() - entityPos.z()
			);
		}
		
		if (!(entity instanceof Player)) return;
		Tool tool = Tool.fromMaterial(attacker.getItemInMainHand().material());
		if (tool != null && tool.isAxe()) {
			disableShield((Player) entity);
		}
	}
	
	protected void disableShield(Player player) {
		itemCooldownFeature.setCooldown(player, Material.SHIELD.name(), 100);
		
		// Shield disable status
		player.triggerStatus((byte) 30);
		player.triggerStatus((byte) 9);
		
		PlayerHand hand = player.getPlayerMeta().getActiveHand();
		player.refreshActiveHand(false, hand == PlayerHand.OFF, false);
	}
}
