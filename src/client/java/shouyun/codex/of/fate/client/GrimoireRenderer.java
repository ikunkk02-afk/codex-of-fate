package shouyun.codex.of.fate.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import shouyun.codex.of.fate.CodexOfFate;
import shouyun.codex.of.fate.Spell;
import shouyun.codex.of.fate.WatchingGrimoireItem;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedItemGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

class GrimoireRenderer extends GeoItemRenderer<WatchingGrimoireItem> {
	private record Opening(double time, float progress) {}
	private final java.util.Map<ItemStack, Opening> openings = new java.util.WeakHashMap<>();
	private float casting;
	private boolean restoring, crimson;
	private static final ResourceLocation LEAVES = CodexOfFate.id("textures/restore/leaves.png");
	private static final ResourceLocation RIFT_LEAVES = CodexOfFate.id("textures/restore/rift_leaves.png");
	private final Matrix4f[] leaves = {new Matrix4f(), new Matrix4f(), new Matrix4f()};
	private final Matrix4f binding = new Matrix4f();

	private static float ease(float t) {
		t = Mth.clamp(t, 0, 1);
		return t*t*(3-2*t);
	}

	private static final ResourceLocation ICON = CodexOfFate.id("textures/item/watching_grimoire_icon.png");

	GrimoireRenderer() {
		super(new DefaultedItemGeoModel<>(CodexOfFate.GRIMOIRE_ID));
	}

	@Override
	public void renderByItem(ItemStack stack, ItemDisplayContext view, PoseStack pose, MultiBufferSource buffers,
			int light, int overlay) {
		if (view != ItemDisplayContext.GUI) {
			casting = 0;
			float held = 0;
			var mc = Minecraft.getInstance();
			Opening last = null;
			float elapsed = 0;
			boolean spellbook = Spell.METEOR.selected(stack);
			boolean severing = Spell.SEVERANCE.selected(stack);
			if (mc.level != null && (view.firstPerson() || (spellbook || severing) &&
					(view == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || view == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND))) {
				float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
				double now = mc.level.getGameTime() + (double)partial;
				last = openings.get(stack);
				if (last != null) {
					elapsed = (float)(now - last.time);
					held = last.progress;
					casting = Mth.clamp(Math.min(16,held) - elapsed*2, 0, 16);
				}
				for (var player : mc.level.players()) {
					if (player.getUseItem() == stack) {
						held = player.getTicksUsingItem() + partial;
						casting = Math.min(16, held);
						last = new Opening(now, held);
						openings.put(stack, last);
						elapsed = 0;
						break;
					}
				}
			}
			restoring = last != null && casting > 0 && Spell.RESTORE.selected(stack);
			if (spellbook) casting = Math.min(casting, Math.max(0, (120-held-elapsed)*2));
			boolean meteor = casting > 0 && spellbook;
			crimson = meteor || casting > 0 && (severing || Spell.RIFT.selected(stack));
			pose.pushPose();
			float open = ease(casting / (restoring || crimson ? 6 : 10));
			// The cover swings to the same side in either hand. Bring the left spread inwards.
			boolean left = view == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
					|| severing && view == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
			float shift = left ? -.31f : .28f;
			pose.translate(shift * open, .09f * open, .06f * open);
			super.renderByItem(stack, view, pose, buffers, light, overlay);
			if (restoring || crimson)
				drawLeaves(buffers, overlay, crimson ? (held - CastingHands.FIRST_TURN)
						* (meteor ? CastingHands.TURN_INTERVAL / 15f : 1) : -1, elapsed);
			if (restoring) RestorationSeal.anchor(leaves[1]);
			pose.popPose();
			return;
		}

		// A small pixel icon keeps the eye readable without animating a second model in the hotbar.
		var vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(ICON));
		iconCorner(vertices, pose.last(), 0, 0, overlay);
		iconCorner(vertices, pose.last(), 1, 0, overlay);
		iconCorner(vertices, pose.last(), 1, 1, overlay);
		iconCorner(vertices, pose.last(), 0, 1, overlay);
	}

	// The scene's own renderer reuses the geometry without advancing any item's
	// animation controller. The caller supplies a model-centred pose and clock.
	final void renderPresentation(PoseStack pose, MultiBufferSource buffers, float opening, float turn) {
		casting = opening;
		crimson = true;
		var book = CodexOfFate.GRIMOIRE;
		var mesh = model.getBakedModel(model.getModelResource(book, this));
		var type = RenderType.entityCutoutNoCull(getTextureLocation(book));
		reRender(mesh, pose, buffers, book, type, buffers.getBuffer(type), 0,
				LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1);
		if (opening > 0) drawLeaves(buffers, OverlayTexture.NO_OVERLAY, turn, 0);
	}

	// Use the actual leaf transforms so the luminous script follows each page
	// through its turn. Finish GeckoLib's batch before switching textures.
	private void drawLeaves(MultiBufferSource buffers, int overlay, float clock, float elapsed) {
		var out = buffers.getBuffer(RenderType.entityCutoutNoCull(crimson ? RIFT_LEAVES : LEAVES));
		// The right page reveals new ink as it lifts. The left changes only
		// when the loose sheet has landed, so neither face pops mid-turn.
		int turn = Math.max(0, (int)(clock / CastingHands.TURN_INTERVAL));
		float progress = ease((clock - turn*CastingHands.TURN_INTERVAL)/10);
		if (elapsed > 0) progress = Mth.lerp(ease(elapsed/2), progress, progress < .5f ? 0f : 1f);
		boolean alternate = (turn & 1) != 0;
		int left = alternate ? 1 : 3;
		int right = alternate ? 2 : 4;
		for (int i = 0; i < leaves.length; i++) {
			for (int face = 0; face < 2; face++) {
				float z = ((i-1)*.08f + (face == 0 ? -.031f : .031f))/16;
				int panel = 2*i + face;
				if (panel == 3) panel = progress == 1 ? 4-left : left;
				if (panel == 4) panel = progress > 0 ? 6-right : right;
				strip(out, leaves[i], panel, 0, 1, 4.875f/16, z, -5.625f/16, z, overlay);
			}
		}
		if (progress <= 0 || progress >= 1) return;

		// Bend the free edge behind the spine. Equal-length strips keep the
		// artwork attached to the paper on both sides, even seen edge-on.
		out = buffers.getBuffer(RenderType.entityCutout(RIFT_LEAVES));
		float curl = 24*Mth.sin(progress*Mth.PI);
		float x = 5.1f/16, z = 0;
		for (int i = 0; i < 7; i++) {
			float a = (13 + 143*progress + curl*(.5f-i/6f))*Mth.DEG_TO_RAD;
			float length = (i == 0 ? 1.725f : 1.5f)/16;
			float nextX = x - length*Mth.cos(a), nextZ = z - length*Mth.sin(a);
			// Opposite windings let the camera see the correct face of each
			// strip on a curved sheet, even from the other side in third person.
			strip(out, binding, right, i/7f, (i+1)/7f, x,z, nextX,nextZ, overlay);
			strip(out, binding, 4-left, (i+1)/7f, i/7f, nextX,nextZ, x,z, overlay);
			x = nextX;
			z = nextZ;
		}
	}

	private static void strip(VertexConsumer out, Matrix4f pose, int panel, float u0, float u1,
			float x0, float z0, float x1, float z1, int overlay) {
		for (int j = 0; j < 4; j++) {
			boolean end = j == 1 || j == 2;
			int v = j < 2 ? 1 : 0;
			out.addVertex(pose, end ? x1 : x0, (6.75f-13.5f*v)/16, end ? z1 : z0)
					.setColor(-1).setUv(((panel & 1)+(end ? u1 : u0))*.5f, (panel/2+v)/3f)
					.setOverlay(overlay).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
		}
	}

	private static void iconCorner(VertexConsumer vertices, PoseStack.Pose pose, int x, int y, int overlay) {
		vertices.addVertex(pose, x, y, 0.5f).setColor(-1).setUv(x, 1 - y)
				.setOverlay(overlay).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
	}

	@Override
	public void renderRecursively(PoseStack pose, WatchingGrimoireItem item, GeoBone bone,
			RenderType type, MultiBufferSource buffers, VertexConsumer vertices, boolean reRender,
			float partialTick, int light, int overlay, int color) {
		// Model X is mirrored by GeckoLib. Rotate around the shared spine in model units.
		boolean illustrated = restoring || crimson;
		if (illustrated && bone.getName().startsWith("luminous_seal")) return;
		if (crimson && bone.getName().equals("leaf2")) binding.set(pose.last().pose());
		float turn = illustrated ? switch (bone.getName()) {
			case "cover" -> 171 * ease(casting / 6);
			case "leaf0" -> 165 * ease((casting - 2) / 6);
			case "leaf1" -> 158 * ease((casting - 5) / 7);
			case "leaf2" -> 11 * ease((casting - 7) / 6) + 32 * (ease((casting-8)/3) - ease((casting-11)/4));
			default -> 0;
		} : switch (bone.getName()) {
			case "cover" -> 168 * ease(casting / 9);
			case "leaf0" -> 164 * ease((casting - 2) / 10);
			case "leaf1" -> 158 * ease((casting - 5) / 11);
			case "leaf2" -> 9 * ease((casting - 7) / 9);
			default -> 0;
		};
		if (turn > 0) {
			pose.pushPose();
			pose.rotateAround(Axis.YN.rotationDegrees(turn), bone.getPivotX()/16, 0, 0);
		}
		if (illustrated) {
			switch (bone.getName()) {
				case "leaf0" -> leaves[0].set(pose.last().pose());
				case "leaf1" -> leaves[1].set(pose.last().pose());
				case "leaf2" -> leaves[2].set(pose.last().pose());
			}
		}
		// Give luminous inlays an upward lighting normal without moving the book.
		boolean emissive = bone.getName().startsWith("luminous_");
		if (emissive) {
			pose.pushPose();
			pose.last().normal().rotationX((float) (Math.PI / 2));
			light = LightTexture.FULL_BRIGHT;
		}
		super.renderRecursively(pose, item, bone, type, buffers, vertices, reRender,
				partialTick, light, overlay, color);
		if (emissive) pose.popPose();
		if (turn > 0) pose.popPose();
	}
}
