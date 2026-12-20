package fr.ak.arrowtrail;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Mod 100% client : quand tu bandes un arc, une ligne de particules
 * montre où la flèche va tomber. Rien n'est envoyé au serveur.
 */
public class ArrowTrailClient implements ClientModInitializer {
	// Nombre max de ticks simulés (80 ticks = 4 secondes de vol)
	private static final int MAX_STEPS = 80;
	// Densité de la ligne : particules par tick de vol
	private static final int POINTS_PER_STEP = 4;
	// On ne dessine pas la ligne trop près des yeux (sinon elle gêne la vue)
	private static final double MIN_DISTANCE_SQ = 2.0 * 2.0;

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

		Vec3 eye = player.getEyePosition();
		Vec3 velocity = player.getViewVector(1.0F).scale(power * 3.0);
		Vec3 pos = eye.add(0.0, -0.1, 0.0);

		for (int step = 0; step < MAX_STEPS; step++) {
			Vec3 next = pos.add(velocity);

			BlockHitResult hit = level.clip(new ClipContext(
					pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
			boolean hitBlock = hit.getType() != HitResult.Type.MISS;
			Vec3 end = hitBlock ? hit.getLocation() : next;

			// Ligne de particules entre pos et end
			for (int i = 0; i < POINTS_PER_STEP; i++) {
				Vec3 p = pos.lerp(end, i / (double) POINTS_PER_STEP);
				if (p.distanceToSqr(eye) < MIN_DISTANCE_SQ) {
					continue;
				}
				level.addParticle(ParticleTypes.CRIT, p.x, p.y, p.z, 0.0, 0.0, 0.0);
			}

			if (hitBlock) {
				// Point d'impact : petite gerbe de flammes
				for (int i = 0; i < 6; i++) {
					level.addParticle(ParticleTypes.FLAME, end.x, end.y, end.z, 0.0, 0.0, 0.0);
				}
				break;
			}

			// Physique de la flèche vanilla : frottement 0.99 puis gravité 0.05
			pos = next;
			velocity = velocity.scale(0.99).add(0.0, -0.05, 0.0);

			if (pos.y < -128.0) {
				break;
			}
		}
	}
}
