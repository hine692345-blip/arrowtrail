package fr.ak.arrowtrail;

import java.util.List;
import java.util.Optional;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Mod 100% client : quand tu bandes un arc, un anneau de particules
 * marque l'endroit où la flèche va tomber (bloc ou mob/joueur).
 * Rien n'est envoyé au serveur.
 */
public class ArrowTrailClient implements ClientModInitializer {
	// Nombre max de ticks simulés (120 ticks = 6 secondes de vol)
	private static final int MAX_STEPS = 120;
	// Taille et finesse de l'anneau
	private static final double RING_RADIUS = 0.35;
	private static final int RING_POINTS = 12;
	// Marge autour des mobs (la flèche a une petite épaisseur)
	private static final double ENTITY_MARGIN = 0.3;

	@Override
	public void onInitializeClient() {
		ClientTickEvents.END_CLIENT_TICK.register(ArrowTrailClient::onTick);
	}

	private static void onTick(Minecraft client) {
		LocalPlayer player = client.player;
		ClientLevel level = client.level;

		if (player == null || level == null) {
			return;
		}

		// Seulement quand on bande un arc
		if (!player.isUsingItem() || !player.getUseItem().is(Items.BOW)) {
			return;
		}

		// Puissance de l'arc selon le temps de charge (formule vanilla)
		float power = player.getTicksUsingItem() / 20.0F;
		power = (power * power + power * 2.0F) / 3.0F;
		if (power > 1.0F) {
			power = 1.0F;
		}
		if (power < 0.1F) {
			return;
		}

		Vec3 velocity = player.getViewVector(1.0F).scale(power * 3.0);
		Vec3 pos = player.getEyePosition().add(0.0, -0.1, 0.0);

		for (int step = 0; step < MAX_STEPS; step++) {
			Vec3 next = pos.add(velocity);

			BlockHitResult blockHit = level.clip(new ClipContext(
					pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
			boolean hitBlock = blockHit.getType() != HitResult.Type.MISS;
			Vec3 end = hitBlock ? blockHit.getLocation() : next;

			// Un mob ou un joueur est-il sur le chemin (avant le bloc) ?
			Vec3 entityPoint = findEntityHit(level, player, pos, end);
			if (entityPoint != null) {
				drawRing(level, entityPoint, Direction.Axis.Y, ParticleTypes.FLAME);
				return;
			}

			if (hitBlock) {
				Direction face = blockHit.getDirection();
				Vec3 p = blockHit.getLocation().add(
						face.getStepX() * 0.05, face.getStepY() * 0.05, face.getStepZ() * 0.05);
				drawRing(level, p, face.getAxis(), ParticleTypes.CRIT);
				level.addParticle(ParticleTypes.FLAME, p.x, p.y, p.z, 0.0, 0.0, 0.0);
				return;
			}

			// Physique de la flèche vanilla : frottement 0.99 puis gravité 0.05
			pos = next;
			velocity = velocity.scale(0.99).add(0.0, -0.05, 0.0);

			if (pos.y < -128.0) {
				return;
			}
		}
	}

	/** Renvoie le point d'impact sur l'entité la plus proche entre from et to, ou null. */
	private static Vec3 findEntityHit(ClientLevel level, LocalPlayer player, Vec3 from, Vec3 to) {
		AABB search = new AABB(from, to).inflate(1.0);
		List<Entity> entities = level.getEntities(player, search, e -> !e.isSpectator() && e.isPickable());

		Vec3 best = null;
		double bestDist = Double.MAX_VALUE;

		for (Entity entity : entities) {
			Optional<Vec3> hit = entity.getBoundingBox().inflate(ENTITY_MARGIN).clip(from, to);
			if (hit.isPresent()) {
				double dist = from.distanceToSqr(hit.get());
				if (dist < bestDist) {
					bestDist = dist;
					best = hit.get();
				}
			}
		}
		return best;
	}

	/** Dessine un anneau de particules autour de center, dans le plan perpendiculaire à normalAxis. */
	private static void drawRing(ClientLevel level, Vec3 center, Direction.Axis normalAxis, ParticleOptions particle) {
		double ax = 0, ay = 0, az = 0;
		double bx = 0, by = 0, bz = 0;
		if (normalAxis == Direction.Axis.X) {
			ay = 1;
			bz = 1;
		} else if (normalAxis == Direction.Axis.Y) {
			ax = 1;
			bz = 1;
		} else {
			ax = 1;
			by = 1;
		}

		for (int i = 0; i < RING_POINTS; i++) {
			double angle = 2.0 * Math.PI * i / RING_POINTS;
			double c = Math.cos(angle) * RING_RADIUS;
			double s = Math.sin(angle) * RING_RADIUS;
			level.addParticle(particle,
					center.x + ax * c + bx * s,
					center.y + ay * c + by * s,
					center.z + az * c + bz * s,
					0.0, 0.0, 0.0);
		}
	}
}
