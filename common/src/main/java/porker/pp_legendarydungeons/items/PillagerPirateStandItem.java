package porker.pp_legendarydungeons.items;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.setup.PillagerPirates;
import porker.pp_sas.item.StandPreset;
import porker.pp_sas.stand.CorpseAppearance;
import porker.pp_sas.stand.CorpseState;

/** A vanilla stand with SAS's headed illager pose, equipment and ownership handling. */
public final class PillagerPirateStandItem extends ArmorStandItem {
    private static final ResourceLocation PIRATE_SCALE =
            ResourceLocation.fromNamespaceAndPath(LegendaryDungeons.MOD_ID, "pillager_pirate");

    public PillagerPirateStandItem() {
        super(standProperties());
    }

    private static Properties standProperties() {
        ItemStack preset = StandPreset.HEADED.stack(CorpseState.Body.PILLAGER);
        var entity = preset.get(DataComponents.ENTITY_DATA).copyTag();
        // Vanilla saves and syncs the modifier ID, so an ordinary SAS pillager scaled
        // to the same size never acquires the pirate skin.
        var scale = new AttributeInstance(Attributes.SCALE, ignored -> {});
        applyScale(scale);
        var attributes = new ListTag();
        attributes.add(scale.save());
        entity.put(LivingEntity.ATTRIBUTES_FIELD, attributes);
        return new Properties().stacksTo(16)
                .component(DataComponents.CUSTOM_DATA, preset.get(DataComponents.CUSTOM_DATA))
                .component(DataComponents.ENTITY_DATA, CustomData.of(entity));
    }

    public static void applyScale(AttributeInstance scale) {
        if (!scale.hasModifier(PIRATE_SCALE)) {
            scale.addPermanentModifier(new AttributeModifier(PIRATE_SCALE, PillagerPirates.SCALE - 1,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    public static boolean matches(ArmorStand stand) {
        var state = CorpseAppearance.of(stand);
        if (!state.isCorpse() || state.body() != CorpseState.Body.PILLAGER) return false;
        var scale = stand.getAttribute(Attributes.SCALE);
        return scale != null && scale.hasModifier(PIRATE_SCALE);
    }

    /** Preserve SAS's recovered pose and flags without losing the pirate's scale. */
    public static ItemStack recover(ItemStack drop) {
        ItemStack pirate = PillagerPirates.STAND.get().getDefaultInstance();
        CustomData saved = drop.get(DataComponents.ENTITY_DATA);
        if (saved != null) {
            CustomData.update(DataComponents.ENTITY_DATA, pirate, tag -> tag.merge(saved.copyTag()));
        }
        return pirate;
    }
}
