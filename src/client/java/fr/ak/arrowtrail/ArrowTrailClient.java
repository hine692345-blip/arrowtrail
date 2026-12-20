package fr.ak.arrowtrail;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Mod 100% client : quand tu bandes un arc, un anneau de particules
 * marque l'endroit où la flèche va tomber. Rien n'est envoyé au serveur.
 */
public class ArrowTrailClient implements ClientModInitializer {
	// Nombre max de ticks simulés (120 ticks = 6 secondes de vol)
	private static final int MAX_STEPS = 120;
	// Taille et finesse de l'anneau
	private static final double RING_RADIUS = 0.35;
	private static final int RING_POINTS = 12;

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

			BlockHitResult hit = level.clip(new ClipContext(
					pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));

			if (hit.getType() != HitResult.Type.MISS) {
				drawMarker(level, hit);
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

	private static void drawMarker(ClientLevel level, BlockHitResult hit) {
		Vec3 p = hit.getLocation();
		Direction face = hit.getDirection();

		// Léger décalage pour que l'anneau ne soit pas dans le bloc
		double ox = p.x + face.getStepX() * 0.05;
		double oy = p.y + face.getStepY() * 0.05;
		double oz = p.z + face.getStepZ() * 0.05;

		// Deux axes qui forment le plan de la face touchée
		double ax = 0, ay = 0, az = 0;
		double bx = 0, by = 0, bz = 0;
		Direction.Axis axis = face.getAxis();
		if (axis == Direction.Axis.X) {
			ay = 1;
			bz = 1;
		} else if (axis == Direction.Axis.Y) {
			ax = 1;
			bz = 1;
		} else {
			ax = 1;
			by = 1;
		}

		// Anneau
		for (int i = 0; i < RING_POINTS; i++) {
			double angle = 2.0 * Math.PI * i / RING_POINTS;
			double c = Math.cos(angle) * RING_RADIUS;
			double s = Math.sin(angle) * RING_RADIUS;
			level.addParticle(ParticleTypes.CRIT,
					ox + ax * c + bx * s,
					oy + ay * c + by * s,
					oz + az * c + bz * s,
					0.0, 0.0, 0.0);
		}

		// Point central
		level.addParticle(ParticleTypes.FLAME, ox, oy, oz, 0.0, 0.0, 0.0);
	}
}
