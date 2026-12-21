package com.swampwanderer.mixin;

import com.swampwanderer.client.ArmorCreativeTabHelper;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applies the 2-column Fisk's Superheroes armor layout and active Class/Tier filters
 * when viewing the "SW: Броня" Creative Tab.
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeArmorTabMixin {
    @Shadow
    private static CreativeModeTab selectedTab;

    @Shadow
    private float scrollOffs;

    @Inject(method = "selectTab", at = @At("TAIL"))
    private void swampwanderer$onSelectTab(CreativeModeTab tab, CallbackInfo ci) {
        boolean isArmor = ArmorCreativeTabHelper.isArmorTab(selectedTab);
        ArmorCreativeTabHelper.setArmorTabActive(isArmor);
        if (isArmor) {
            CreativeModeInventoryScreen self = (CreativeModeInventoryScreen) (Object) this;
            ArmorCreativeTabHelper.applyLayout(self.getMenu());
            this.scrollOffs = 0.0f;
            self.getMenu().scrollTo(0.0f);
        }
    }
}
