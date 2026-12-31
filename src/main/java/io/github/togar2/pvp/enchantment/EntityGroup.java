package io.github.togar2.pvp.enchantment;

import net.kyori.adventure.key.Key;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;

public enum EntityGroup {
	DEFAULT,
	UNDEAD,
	/** Both undead and aquatic, like the zombie nautilus */
	UNDEAD_AQUATIC,
	ARTHROPOD,
	ILLAGER,
	AQUATIC;
	
	public static EntityGroup ofEntity(LivingEntity entity) {
		EntityType entityType = entity.getEntityType();
		// The same entity type tags that vanilla uses, so new mobs are always included
		if (isTagged("minecraft:arthropod", entityType)) return EntityGroup.ARTHROPOD;
		boolean aquatic = isTagged("minecraft:aquatic", entityType);
		if (isTagged("minecraft:undead", entityType)) return aquatic ? EntityGroup.UNDEAD_AQUATIC : EntityGroup.UNDEAD;
		if (aquatic) return EntityGroup.AQUATIC;
		if (isTagged("minecraft:illager", entityType)) return EntityGroup.ILLAGER;
		
		return EntityGroup.DEFAULT;
	}
	
	private static boolean isTagged(String tag, EntityType type) {
		var values = MinecraftServer.process().entityType().getTag(Key.key(tag));
		return values != null && values.contains(type);
	}
	
	public boolean isUndead() {
		return this == UNDEAD || this == UNDEAD_AQUATIC;
	}
	
	public boolean isAquatic() {
		return this == AQUATIC || this == UNDEAD_AQUATIC;
	}
}
