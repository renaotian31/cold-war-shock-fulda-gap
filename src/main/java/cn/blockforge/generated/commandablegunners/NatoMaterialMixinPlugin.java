package cn.blockforge.generated.commandablegunners;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** 原资源表按枚举顺序同步：只在原有六种材料末尾追加物资点。 */
public final class NatoMaterialMixinPlugin implements IMixinConfigPlugin, Opcodes {
    private static final String ENTRY = "NATO_SUPPLY";
    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target, String mixin) { return true; }
    @Override public void acceptTargets(Set<String> own, Set<String> other) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}

    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
        if (target.equals("cn.blockforge.generated.entity_walls.BuildCost$Material")) {
            appendEnum(node, new String[]{ENTRY}, false);
        } else if (target.equals("cn.blockforge.generated.entity_walls.RtsBuildEntry")) {
            appendEnum(node, new String[]{"WARSAW_COMMAND_POST", "WARSAW_OIL_FIELD", "WARSAW_BARRACKS",
                    "WARSAW_VEHICLE_FACTORY", "WARSAW_RESEARCH_CENTER", "WARSAW_AIRPORT", "NATO_HELIPAD", "WARSAW_HELIPAD", "NATO_FUEL_DEPOT", "WARSAW_POWER_STATION",
                    "NATO_RESOURCE_GENERATOR", "WARSAW_RESOURCE_GENERATOR"}, true);
        }
    }

    // 只在尾部追加，现有菜单条目的网络编号和材料编号保持不变。
    private static void appendEnum(ClassNode node, String[] names, boolean buildings) {
        String owner = node.name, member = "L" + owner + ";", array = "[" + member;
        int ordinal = (int) node.fields.stream().filter(f -> (f.access & ACC_ENUM) != 0).count();
        MethodNode init = node.methods.stream().filter(m -> m.name.equals("<clinit>")).findFirst().orElseThrow();
        MethodNode values = node.methods.stream().filter(m -> m.name.equals("$values") && m.desc.equals("()" + array))
                .findFirst().orElseThrow();
        AbstractInsnNode arrayCall = null, arrayReturn = null;
        for (var i : init.instructions.toArray()) {
            if (i instanceof MethodInsnNode call && call.owner.equals(owner) && call.name.equals(values.name)) arrayCall = i;
        }
        for (var i : values.instructions.toArray()) if (i.getOpcode() == ARETURN) arrayReturn = i;
        if (arrayCall == null || arrayReturn == null) throw new IllegalStateException("Unexpected enum layout: " + owner);

        InsnList create = new InsnList();
        InsnList append = new InsnList();
        append.add(new LdcInsnNode(ordinal + names.length));
        append.add(new MethodInsnNode(INVOKESTATIC, "java/util/Arrays", "copyOf", "([Ljava/lang/Object;I)[Ljava/lang/Object;", false));
        append.add(new TypeInsnNode(CHECKCAST, array));
        for (int i = 0; i < names.length; i++) {
            String entry = names[i];
            node.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC | ACC_FINAL | ACC_ENUM, entry, member, null, null));
            create.add(new TypeInsnNode(NEW, owner));
            create.add(new InsnNode(DUP));
            create.add(new LdcInsnNode(entry));
            create.add(new LdcInsnNode(ordinal + i));
            if (buildings) {
                String category = owner + "$Category";
                create.add(new FieldInsnNode(GETSTATIC, category, "PRODUCTION", "L" + category + ";"));
                create.add(new LdcInsnNode(entry));
                create.add(new MethodInsnNode(INVOKESTATIC, "cn/blockforge/generated/commandablegunners/WarsawBuildingItem",
                        "menuItem", "(Ljava/lang/String;)Ljava/util/function/Supplier;", false));
                create.add(new MethodInsnNode(INVOKESPECIAL, owner, "<init>",
                        "(Ljava/lang/String;IL" + category + ";Ljava/util/function/Supplier;)V", false));
            } else {
                create.add(new LdcInsnNode("nato_supply"));
                // 物品注册晚于枚举初始化；displayStack 在实际使用时再取物品。
                create.add(new InsnNode(ACONST_NULL));
                create.add(new MethodInsnNode(INVOKESPECIAL, owner, "<init>", "(Ljava/lang/String;ILjava/lang/String;Lnet/minecraft/world/item/Item;)V", false));
            }
            create.add(new FieldInsnNode(PUTSTATIC, owner, entry, member));
            append.add(new InsnNode(DUP));
            append.add(new LdcInsnNode(ordinal + i));
            append.add(new FieldInsnNode(GETSTATIC, owner, entry, member));
            append.add(new InsnNode(AASTORE));
        }
        init.instructions.insertBefore(arrayCall, create);
        init.maxStack = Math.max(init.maxStack, 6);
        values.instructions.insertBefore(arrayReturn, append);
        values.maxStack = Math.max(values.maxStack, 4);
    }
}
