package com.mechanical.worldgen;

import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

import com.mechanical.Mechanical;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Dev tool for the deep world (operators only): {@code /deepslice <x> <z> <width> <file>} writes a vertical slice along x
 * (x .. x+width at z, y from the bottom to -40) as a PNG, one pixel per block in its map colour (air dark, lava orange),
 * generating the chunks it needs. Used to tune the Underworld's caverns (gen_deep.py) by looking at real terrain.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class DeepSlice {
    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("deepslice").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("z", IntegerArgumentType.integer())
                        .then(Commands.argument("width", IntegerArgumentType.integer(16, 2048)).then(Commands.argument("file", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    ServerLevel level = ctx.getSource().getLevel();
                                    int x0 = IntegerArgumentType.getInteger(ctx, "x"), z = IntegerArgumentType.getInteger(ctx, "z");
                                    int width = IntegerArgumentType.getInteger(ctx, "width"), top = -40, bottom = level.getMinY();
                                    BufferedImage img = new BufferedImage(width, top - bottom, BufferedImage.TYPE_INT_RGB);
                                    BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
                                    for (int x = 0; x < width; x++)
                                        for (int y = bottom; y < top; y++) {
                                            BlockState state = level.getBlockState(pos.set(x0 + x, y, z));
                                            FluidState fluid = state.getFluidState();
                                            int rgb = state.isAir() ? 0x141418 : fluid.is(Fluids.LAVA) || fluid.is(Fluids.FLOWING_LAVA) ? 0xff7a10
                                                    : state.getMapColor(level, pos).col;
                                            img.setRGB(x, top - 1 - y, rgb);
                                        }
                                    try {
                                        ImageIO.write(img, "png", new File(StringArgumentType.getString(ctx, "file")));
                                    } catch (Exception e) {
                                        ctx.getSource().sendFailure(Component.literal(e.toString()));
                                        return 0;
                                    }
                                    ctx.getSource().sendSuccess(() -> Component.literal("slice written"), false);
                                    return 1;
                                }))))));
    }

    private DeepSlice() {}
}
