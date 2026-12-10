package com.mechanical.capital;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;

/**
 * The people of the King's castle (docs/capital-plan.md, "Slottets folk"): each is set by the room or yard it belongs to as
 * that is built (CapitalCastleRooms' themes, the throne hall, CapitalCastle's yards and wall walks), so it stands where the
 * furniture is. Everyone has a post; nobody walks a route yet.
 */
final class CapitalCastleFolk {
    /** Makes someone at a post; seed picks the look (gender, skin, work). */
    interface Who {
        @Nullable Entity make(ServerLevelAccessor level, BlockPos at, int yaw, int seed);
    }

    static Who court(CourtKind k) {
        return (l, p, yaw, s) -> CapitalCourt.spawn(l, k, List.of(p), yaw);
    }

    static Who guard(GuardKind k) {
        return (l, p, yaw, s) -> CapitalGuard.postUp(l, k, p, p.getY(), yaw);
    }

    /** One of the outer gate's two keepers: stops anyone without a pass from going on into the castle. */
    static Who gateKeeper() {
        return (l, p, yaw, s) -> {
            CapitalGuard g = CapitalGuard.postUp(l, GuardKind.HALBERDIER, p, p.getY(), yaw);
            if (g != null) g.gate = true;
            return g;
        };
    }

    static Who worker(WorkerJob j) {
        return (l, p, yaw, s) -> CapitalWorker.spawn(l, j, (s & 1) != 0, s >> 1, List.of(p), List.of(yaw));
    }

    static Who town(TownRole r) {
        return (l, p, yaw, s) -> CapitalTownsperson.spawn(l, r, (s & 1) != 0, s >> 1, List.of(p), List.of(yaw));
    }

    static Who cleric(ClericKind k) {
        return (l, p, yaw, s) -> CapitalCleric.spawn(l, k, (s & 1) != 0, s >> 1, s >> 5, List.of(p), List.of(yaw));
    }

    static Who mage(MageKind k) {
        return (l, p, yaw, s) -> CapitalMage.spawn(l, k, (s & 1) != 0, s >> 1, List.of(p), List.of(yaw));
    }

    /** The Guild Master, at his post. */
    static Who guildMaster() {
        return (l, p, yaw, s) -> CapitalMageSpawns.master(l, p, yaw, ChunkPos.containing(p));
    }

    /** Sets who with their feet at (x, y, z) in w's coordinates, facing f, once the blocks there stand. */
    static void set(CapitalWall w, int x, int y, int z, Direction f, Who who) {
        BlockPos p = w.at(x, y, z);
        int yaw = (int) f.toYRot(), seed = (int) (p.asLong() * 0x9E3779B97F4A7C15L >>> 40);
        w.sink.op(p.getX(), p.getZ(), p.getX(), p.getZ(), (level, clip) -> {
            // only on a floor: a wall walk's sentry is not set where a hall or a tower stands in the wall's place
            if (level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty() && level.getBlockState(p.below(2)).getCollisionShape(level, p.below(2)).isEmpty()) return;
            who.make(level, p, yaw, seed);
        });
    }

    /** Whether chunk c lies in the castle (plan x -430..-40, z -560..-230) or on the guild's hill. */
    private static boolean castle(BlockPos centre, ChunkPos c) {
        int x = c.getMiddleBlockX() - centre.getX(), z = c.getMiddleBlockZ() - centre.getZ();
        return x >= -438 && x <= -32 && z >= -568 && z <= -222 || Math.abs(x - CapitalMageGuild.CX) <= 100 && Math.abs(z - CapitalMageGuild.CZ) <= 100 // or on the Magic Guild's hill
                || x >= CapitalArcheryGuild.X0 - 28 && x <= CapitalArcheryGuild.X1 + 28 && z >= -56 && z <= CapitalArcheryGuild.Z1 + 18 // or at the Archery Guild
                || x >= CapitalMeleeGuild.X0 - 16 && x <= CapitalMeleeGuild.X1 + 16 && z >= CapitalMeleeGuild.Z0 - 16 && z <= CapitalMeleeGuild.Z1 + 16 // or at the Melee Guild
                || x >= -30 && x <= 190 && z >= -560 && z <= -280 // or at the Cathedral
                || x >= CapitalLibraryGrounds.X0 - 16 && x <= CapitalLibraryGrounds.X1 + 16 && z >= CapitalLibraryGrounds.Z0 - 16 && z <= CapitalLibraryGrounds.Z1 + 16 // or at the Library
                || x >= CapitalSquareShape.X0 - 8 && x <= CapitalSquareShape.X1 + 8 && z >= CapitalSquareShape.Z0 - 8 && z <= CapitalSquareShape.Z1 + 8 // or on the Great Square
                || x >= CapitalMarketGrounds.X0 - 8 && x <= CapitalMarketGrounds.X1 + 8 && z >= CapitalMarketGrounds.Z0 - 8 && z <= CapitalMarketGrounds.Z1 + 8 // or at the Market Hall
                || x >= CapitalCraftsGrounds.X0 - 8 && x <= CapitalCraftsGrounds.X1 + 8 && z >= CapitalCraftsGrounds.NZ0 - 8 && z <= CapitalCraftsGrounds.SZ1 + 8 // or in the Craft Streets
                || x >= CapitalEastMarketGrounds.X0 - 8 && x <= CapitalEastMarketGrounds.X1 + 8 && z >= CapitalEastMarketGrounds.Z0 - 8 && z <= CapitalEastMarketGrounds.Z1 + 8 // or at the East Craft Market
                || x >= CapitalBankGrounds.GX0 - 8 && x <= -91 && z >= CapitalBankGrounds.GZ0 - 8 && z <= CapitalBankGrounds.GZ1 + 8 // or at the Bank
                || x >= CapitalOrdersGrounds.GX0 - 8 && x <= CapitalOrdersGrounds.GX1 + 8 && z >= CapitalOrdersGrounds.GZ0 - 8 && z <= CapitalOrdersGrounds.GZ1 + 8 // or at the Order Hall
                || CapitalInns.plot(x, z) || CapitalInns.skirt(x, z) // or at one of the inns
                || CapitalBarracks.plot(x, z) || CapitalBarracks.skirt(x, z) // or at the barracks
                || CapitalPrison.plot(x, z) || CapitalPrison.skirt(x, z) // or at the gaol
                || CapitalStables.plot(x, z) || CapitalStables.skirt(x, z) // or at the stables
                || CapitalNobles.plot(x, z) || CapitalNobles.skirt(x, z) // or in the noble quarter
                || CapitalSlum.plot(x, z) || CapitalSlum.skirt(x, z) // or in the slum
                || CapitalForecourt.plot(x, z) || CapitalForecourt.skirt(x, z) // or in the forecourt outside the south gate
                || CapitalCatacombs.plot(x, z) // or in the catacombs under the Cathedral's parvis
                || CapitalSewers.plot(x, z); // or in the sewers or the Thieves' Market
    }

    /** Takes away the household that began in chunk c before /capital rebuild sets it again (posted guards go with the city's). */
    static void clear(ServerLevel level, BlockPos centre, ChunkPos c) {
        if (!castle(centre, c)) return;
        long key = c.pack();
        AABB box = new AABB(c.getMinBlockX() - 48, level.getMinY(), c.getMinBlockZ() - 48, c.getMaxBlockX() + 49, level.getMaxY() + 1, c.getMaxBlockZ() + 49);
        level.getEntities((Entity) null, box, e -> e instanceof CapitalCourt k && k.origin == key || e instanceof CapitalWorker wk && wk.origin == key
                || e instanceof CapitalCleric cl && cl.origin == key || e instanceof CapitalArcher ar && ar.origin == key || e instanceof CapitalFighter f && f.origin == key || e instanceof CapitalMage m && m.origin == key
                || e instanceof com.mechanical.people.GuildMaster gm && gm.setBy(key)).forEach(Entity::discard);
    }

    private CapitalCastleFolk() {}
}
