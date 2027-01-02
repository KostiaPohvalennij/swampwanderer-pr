package com.swampwanderer.compat;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.client.MatyushaGlowLayer;
import com.swampwanderer.client.MatyushaRenderer;
import com.swampwanderer.entity.MatyushaEntity;
import net.minecraft.client.model.HumanoidModel;
import yesman.epicfight.api.client.event.types.registry.RegisterPatchedRenderersEvent;
import yesman.epicfight.api.client.model.MeshPart;
import yesman.epicfight.api.client.model.Meshes;
import yesman.epicfight.client.mesh.HumanoidMesh;
import yesman.epicfight.client.renderer.patched.entity.PHumanoidRenderer;
import yesman.epicfight.client.renderer.patched.layer.PatchedEyesLayer;

/**
 * Client-only Epic Fight skinned mesh & patched renderer registration for Matyusha.
 * Isolated from common code so dedicated servers never load client classes.
 */
public final class MatyushaEpicFightClient {
    public static final Meshes.MeshAccessor<HumanoidMesh> MATYUSHA_MESH = Meshes.MeshAccessor.create(
        "swampwanderer",
        "entity/matyusha",
        loader -> loader.loadSkinnedMesh(HumanoidMesh::new)
    );

    private MatyushaEpicFightClient() {}

    public static void registerPatchedRenderer(RegisterPatchedRenderersEvent.AddEntity event) {
        event.addPatchedEntityRenderer(SwampWandererMod.MATYUSHA.get(), entityType -> {
            var renderer = new PHumanoidRenderer<
                MatyushaEntity,
                MatyushaEpicFightPatch,
                HumanoidModel<MatyushaEntity>,
                MatyushaRenderer,
                HumanoidMesh
            >(MATYUSHA_MESH, event.getContext(), entityType) {
                @Override
                protected void prepareModel(
                    HumanoidMesh mesh,
                    MatyushaEntity boss,
                    MatyushaEpicFightPatch patch,
                    MatyushaRenderer r
                ) {
                    super.prepareModel(mesh, boss, patch, r);
                    MeshPart book = mesh.getPart("grimoire");
                    if (book != null) {
                        book.setHidden(boss.isHoldingGrimoire());
                    }
                }
            };
            renderer.addPatchedLayer(
                MatyushaGlowLayer.class,
                new PatchedEyesLayer<>(MatyushaGlowLayer.GLOW, MATYUSHA_MESH)
            );
            return renderer;
        });
    }
}
