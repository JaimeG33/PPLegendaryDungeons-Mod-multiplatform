package porker.pp_legendarydungeons.items.maps.charting;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * Incremental equivalent of the 1.21.1 explorer map water and shoreline preview.
 * No saved map or map ID is allocated until every pixel is ready for delivery.
 */
final class ChartPreview {
    private static final int WIDTH = 128;
    private final boolean[] water = new boolean[WIDTH * WIDTH];
    private final byte[] colors = new byte[WIDTH * WIDTH];
    private final BlockPos.MutableBlockPos sample = new BlockPos.MutableBlockPos();
    private final int stride;
    private final int left;
    private final int top;
    private int cursor;

    ChartPreview(ServerLevel level, BlockPos target, byte zoom) {
        var bounds = MapItemSavedData.createFresh(target.getX(), target.getZ(), zoom, true, true, level.dimension());
        stride = 1 << zoom;
        left = bounds.centerX / stride - WIDTH / 2;
        top = bounds.centerZ / stride - WIDTH / 2;
    }

    /** One row of work. The queue checks its deadline between rows. */
    byte[] advance(ServerLevel level) {
        int z = cursor % WIDTH;
        if (cursor < WIDTH) {
            for (int x = 0; x < WIDTH; x++) {
                sample.set((left + x) * stride, 0, (top + z) * stride);
                water[z * WIDTH + x] = level.getBiome(sample).is(BiomeTags.WATER_ON_MAP_OUTLINES);
            }
        } else if (z > 0 && z < WIDTH - 1) {
            for (int x = 1; x < WIDTH - 1; x++) {
                int pixel = z * WIDTH + x;
                int neighbors = 0;
                for (int row = -WIDTH; row <= WIDTH; row += WIDTH) {
                    for (int col = -1; col <= 1; col++) {
                        if ((row != 0 || col != 0) && water[pixel + row + col]) neighbors++;
                    }
                }
                colors[pixel] = outline(x, z, water[pixel], neighbors);
            }
        }
        return ++cursor == WIDTH * 2 ? colors : null;
    }

    private static byte outline(int x, int z, boolean wet, int neighbors) {
        if (!wet) {
            if (neighbors == 0) return 0;
            return MapColor.COLOR_BROWN.getPackedId(neighbors > 3
                    ? MapColor.Brightness.NORMAL : MapColor.Brightness.LOWEST);
        }
        MapColor.Brightness brightness;
        if (neighbors == 8) {
            if ((z & 1) != 0) return 0;
            int wave = ((x + (int) (Mth.sin(z) * 7)) / 8) % 5;
            brightness = switch (wave) {
                case 2 -> MapColor.Brightness.HIGH;
                case 1, 3 -> MapColor.Brightness.NORMAL;
                default -> MapColor.Brightness.LOW;
            };
        } else {
            brightness = neighbors > 5 ? MapColor.Brightness.NORMAL
                    : neighbors > 1 ? MapColor.Brightness.LOW : MapColor.Brightness.LOWEST;
        }
        return MapColor.COLOR_ORANGE.getPackedId(brightness);
    }
}
