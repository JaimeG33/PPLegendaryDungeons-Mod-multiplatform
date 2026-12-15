package porker.pp_legendarydungeons.items;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import porker.pp_legendarydungeons.LegendaryDungeons;

import java.util.ArrayList;
import java.util.List;

/** Archaeology awards a single portable item. The opener supplies the luck and origin. */
public final class GeodeItem extends Item {
    private static final ResourceKey<LootTable> SALVAGE = table("broken_rubble_pile1");
    private final ResourceKey<LootTable> treasure;
    private final float pitch;

    public GeodeItem(Properties properties, String tableName, float pitch) {
        super(properties);
        this.treasure = table(tableName);
        this.pitch = pitch;
    }

    private static ResourceKey<LootTable> table(String name) {
        return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(
                LegendaryDungeons.MOD_ID, "dungeons/crystal_caves/" + name));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.pp_legendarydungeons.geode.hint").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel server)) {
            return InteractionResultHolder.success(stack);
        }

        var tables = server.getServer().reloadableRegistries();
        LootTable main = tables.getLootTable(treasure);
        LootTable bonus = tables.getLootTable(SALVAGE);
        if (main == LootTable.EMPTY || bonus == LootTable.EMPTY) {
            player.displayClientMessage(Component.translatable("item.pp_legendarydungeons.geode.unavailable"), true);
            return InteractionResultHolder.fail(stack);
        }

        LootParams params = new LootParams.Builder(server)
                .withParameter(LootContextParams.ORIGIN, player.position())
                .withParameter(LootContextParams.THIS_ENTITY, player)
                .withLuck(player.getLuck())
                .create(LootContextParamSets.CHEST);
        List<ItemStack> rewards = new ArrayList<>(main.getRandomItems(params));
        rewards.addAll(bonus.getRandomItems(params));

        stack.consume(1, player);
        player.getCooldowns().addCooldown(this, 10);
        for (ItemStack reward : rewards) {
            player.getInventory().placeItemBackInInventory(reward);
        }

        server.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK,
                SoundSource.PLAYERS, 1.0F, pitch);
        var center = player.getEyePosition().add(player.getLookAngle().scale(0.7));
        server.sendParticles(ParticleTypes.END_ROD, center.x, center.y - 0.25, center.z,
                10, 0.15, 0.15, 0.15, 0.035);
        // Inventory insertion may have occupied the slot of the final geode.
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }
}
