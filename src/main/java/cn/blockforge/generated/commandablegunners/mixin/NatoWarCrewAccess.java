package cn.blockforge.generated.commandablegunners.mixin;

import cn.blockforge.generated.entity_walls.WarBaseOperations;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = WarBaseOperations.class, remap = false)
public interface NatoWarCrewAccess {
    @Invoker("managed")
    static boolean cg$isManaged(Entity building) {
        throw new AssertionError();
    }

    @Invoker("inherit")
    static void cg$inherit(Entity building, Entity crew) {
        throw new AssertionError();
    }
}
