package cn.blockforge.generated.commandablegunners;

import cn.blockforge.generated.entity_walls.WallCrusherItem;
import com.atsuishio.superbwarfare.api.event.RegisterContainersEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

@Mod(GeneratedMod.MOD_ID)
public final class GeneratedMod {
    public static final String MOD_ID = "commandable_gunners";
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    private static final DeferredRegister<net.minecraft.world.level.block.Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    static final RegistryObject<net.minecraft.world.level.block.Block> WIRE_CORNER = BLOCKS.register("wire_corner",
            com.atsuishio.superbwarfare.block.BarbedWireBlock::new);
    private static final DeferredRegister<EntityType<?>> UNITS = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MOD_ID);
    public static final RegistryObject<SoundEvent> M113_ENGINE = SOUNDS.register("m113_engine",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(MOD_ID, "m113_engine")));

    static {
        for (String sound : List.of("jet_engine", "jet_engine_start", "fire_sound_30mm")) {
            SOUNDS.register(sound, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(MOD_ID, sound)));
        }
    }

    public static final RegistryObject<EntityType<Rifleman>> RIFLEMAN = UNITS.register("rifleman",
            () -> EntityType.Builder.<Rifleman>of(Rifleman::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":rifleman"));
    public static final RegistryObject<EntityType<MachineGunner>> MACHINE_GUNNER = UNITS.register("machine_gunner",
            () -> EntityType.Builder.<MachineGunner>of(MachineGunner::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":machine_gunner"));
    public static final RegistryObject<EntityType<Rifleman>> DESERT_RIFLEMAN = UNITS.register("desert_rifleman",
            () -> EntityType.Builder.<Rifleman>of(Rifleman::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":desert_rifleman"));
    public static final RegistryObject<EntityType<MachineGunner>> DESERT_MACHINE_GUNNER = UNITS.register("desert_machine_gunner",
            () -> EntityType.Builder.<MachineGunner>of(MachineGunner::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":desert_machine_gunner"));
    public static final RegistryObject<EntityType<Rifleman>> US_MEDIC = UNITS.register("us_medic",
            () -> EntityType.Builder.<Rifleman>of(Rifleman::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":us_medic"));
    public static final RegistryObject<EntityType<Rifleman>> US_DESERT_MEDIC = UNITS.register("us_desert_medic",
            () -> EntityType.Builder.<Rifleman>of(Rifleman::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":us_desert_medic"));
    public static final RegistryObject<EntityType<UsSniper>> US_SNIPER = sniper("us_sniper");
    public static final RegistryObject<EntityType<UsSniper>> US_DESERT_SNIPER = sniper("us_desert_sniper");

    private static RegistryObject<EntityType<UsSniper>> sniper(String id) {
        return UNITS.register(id, () -> EntityType.Builder.<UsSniper>of(UsSniper::new, MobCategory.CREATURE)
                .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":" + id));
    }

    public static final RegistryObject<EntityType<Rifleman>> SOVIET = UNITS.register("soviet",
            () -> EntityType.Builder.<Rifleman>of(Rifleman::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":soviet"));
    public static final RegistryObject<EntityType<Rifleman>> SOVIET_MACHINE_GUNNER = UNITS.register("soviet_machine_gunner",
            () -> EntityType.Builder.<Rifleman>of(Rifleman::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":soviet_machine_gunner"));
    public static final RegistryObject<EntityType<Rifleman>> SOVIET_SUMMER_RIFLEMAN = UNITS.register("soviet_summer_rifleman",
            () -> EntityType.Builder.<Rifleman>of(Rifleman::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":soviet_summer_rifleman"));
    public static final RegistryObject<EntityType<Rifleman>> SOVIET_SUMMER_MACHINE_GUNNER = UNITS.register("soviet_summer_machine_gunner",
            () -> EntityType.Builder.<Rifleman>of(Rifleman::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":soviet_summer_machine_gunner"));
    public static final RegistryObject<EntityType<Rifleman>> SOVIET_MEDIC = UNITS.register("soviet_medic",
            () -> EntityType.Builder.<Rifleman>of(Rifleman::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":soviet_medic"));
    public static final RegistryObject<EntityType<Rifleman>> SOVIET_SUMMER_MEDIC = UNITS.register("soviet_summer_medic",
            () -> EntityType.Builder.<Rifleman>of(Rifleman::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":soviet_summer_medic"));
    public enum WarsawInfantry {
        TTSKOO_RIFLEMAN("soviet_ttskoo_rifleman", "soviet_ttskoo", "tacz:ak47", 30, 2),
        TTSKOO_MACHINE_GUNNER("soviet_ttskoo_machine_gunner", "soviet_ttskoo", "tacz:rpk", 40, 4),
        SNIPER("soviet_sniper", "soviet", SovietSniper.GUN_ID, 10, 4),
        SUMMER_SNIPER("soviet_summer_sniper", "soviet_summer", SovietSniper.GUN_ID, 10, 4),
        TTSKOO_SNIPER("soviet_ttskoo_sniper", "soviet_ttskoo", SovietSniper.GUN_ID, 10, 4),
        AIR_DEFENSE("soviet_air_defense", "soviet", Rifleman.AKM, 30, 4),
        SUMMER_AIR_DEFENSE("soviet_summer_air_defense", "soviet_summer", Rifleman.AKM, 30, 4),
        TTSKOO_AIR_DEFENSE("soviet_ttskoo_air_defense", "soviet_ttskoo", Rifleman.AKM, 30, 4),
        ANTI_TANK("soviet_anti_tank", "soviet", Rifleman.AKM, 30, 4),
        SUMMER_ANTI_TANK("soviet_summer_anti_tank", "soviet_summer", Rifleman.AKM, 30, 4),
        TTSKOO_ANTI_TANK("soviet_ttskoo_anti_tank", "soviet_ttskoo", Rifleman.AKM, 30, 4);

        public final String id;
        public final String uniform;
        final String gun;
        final int ammo;
        final int cost;
        public final RegistryObject<EntityType<Rifleman>> unit;
        public final RegistryObject<Item> order;

        WarsawInfantry(String id, String uniform, String gun, int ammo, int cost) {
            this.id = id;
            this.uniform = uniform;
            this.gun = gun;
            this.ammo = ammo;
            this.cost = cost;
            unit = UNITS.register(id, () -> EntityType.Builder.<Rifleman>of(
                            (type, level) -> launcher() ? new LauncherGunner(type, level, airDefense() ? LauncherGunner.Role.AIR : LauncherGunner.Role.RPG)
                                    : sniper() ? new SovietSniper(type, level) : new Rifleman(type, level),
                            MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":" + id));
            order = ITEMS.register(id + "_order", () -> new RiflemanOrder<>(unit));
        }

        boolean sniper() { return SovietSniper.GUN_ID.equals(gun); }

        boolean isTtskoo() { return "soviet_ttskoo".equals(uniform); }

        public boolean launcher() {
            return airDefense() || this == ANTI_TANK || this == SUMMER_ANTI_TANK || this == TTSKOO_ANTI_TANK;
        }

        public boolean airDefense() {
            return this == AIR_DEFENSE || this == SUMMER_AIR_DEFENSE || this == TTSKOO_AIR_DEFENSE;
        }
    }

    public static final List<WarsawInfantry> WARSAW_INFANTRY = List.of(WarsawInfantry.values());

    static WarsawInfantry warsawInfantry(EntityType<?> type) {
        for (var spec : WARSAW_INFANTRY) if (spec.unit.get() == type) return spec;
        return null;
    }

    public static final RegistryObject<Item> SOVIET_SUMMER_RIFLEMAN_ORDER = ITEMS.register("soviet_summer_rifleman_order", 
            () -> new RiflemanOrder<>(SOVIET_SUMMER_RIFLEMAN));
    public static final RegistryObject<Item> SOVIET_SUMMER_MACHINE_GUNNER_ORDER = ITEMS.register("soviet_summer_machine_gunner_order",
            () -> new RiflemanOrder<>(SOVIET_SUMMER_MACHINE_GUNNER));
    public static final RegistryObject<Item> SOVIET_MEDIC_ORDER = ITEMS.register("soviet_medic_order",
            () -> new RiflemanOrder<>(SOVIET_MEDIC));
    public static final RegistryObject<Item> SOVIET_SUMMER_MEDIC_ORDER = ITEMS.register("soviet_summer_medic_order",
            () -> new RiflemanOrder<>(SOVIET_SUMMER_MEDIC));
    public static final RegistryObject<Item> SOVIET_ORDER = ITEMS.register("soviet_order", () -> new RiflemanOrder<>(SOVIET));
    public static final RegistryObject<Item> SOVIET_MACHINE_GUNNER_ORDER = ITEMS.register("soviet_machine_gunner_order", () -> new RiflemanOrder<>(SOVIET_MACHINE_GUNNER));
    public static final RegistryObject<Item> DESERT_RIFLEMAN_ORDER = ITEMS.register("desert_rifleman_order",
            () -> new RiflemanOrder<>(DESERT_RIFLEMAN));
    public static final RegistryObject<Item> DESERT_MACHINE_GUNNER_ORDER = ITEMS.register("desert_machine_gunner_order",
            () -> new RiflemanOrder<>(DESERT_MACHINE_GUNNER));
    public static final RegistryObject<Item> US_MEDIC_ORDER = ITEMS.register("us_medic_order",
            () -> new RiflemanOrder<>(US_MEDIC));
    public static final RegistryObject<Item> US_DESERT_MEDIC_ORDER = ITEMS.register("us_desert_medic_order",
            () -> new RiflemanOrder<>(US_DESERT_MEDIC));
    public static final RegistryObject<Item> US_SNIPER_ORDER = ITEMS.register("us_sniper_order",
            () -> new RiflemanOrder<>(US_SNIPER));
    public static final RegistryObject<Item> US_DESERT_SNIPER_ORDER = ITEMS.register("us_desert_sniper_order",
            () -> new RiflemanOrder<>(US_DESERT_SNIPER));
    public static final RegistryObject<EntityType<EngineerUnit>> US_ENGINEER = engineer("us_engineer");
    public static final RegistryObject<EntityType<EngineerUnit>> SOVIET_ENGINEER = engineer("soviet_engineer");
    public static final RegistryObject<Item> US_ENGINEER_ORDER = ITEMS.register("us_engineer_order",
            () -> new RiflemanOrder<>(US_ENGINEER));
    public static final RegistryObject<Item> SOVIET_ENGINEER_ORDER = ITEMS.register("soviet_engineer_order",
            () -> new RiflemanOrder<>(SOVIET_ENGINEER));
    public static final RegistryObject<WallCrusherItem> IRON_SLEDGEHAMMER = ITEMS.register("iron_sledgehammer",
            () -> new WallCrusherItem(new Item.Properties()));

    private static RegistryObject<EntityType<EngineerUnit>> engineer(String id) {
        return UNITS.register(id, () -> EntityType.Builder.<EngineerUnit>of(EngineerUnit::new, MobCategory.CREATURE)
                .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":" + id));
    }

    public static final RegistryObject<Item> ORDER = ITEMS.register("rifleman_order", () -> new RiflemanOrder<>(RIFLEMAN));
    public static final RegistryObject<Item> MACHINE_GUNNER_ORDER = ITEMS.register("machine_gunner_order",
            () -> new RiflemanOrder<>(MACHINE_GUNNER));
    public static final RegistryObject<EntityType<VehicleDriver>> VEHICLE_DRIVER = UNITS.register("vehicle_driver",
            () -> EntityType.Builder.<VehicleDriver>of(VehicleDriver::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":vehicle_driver"));
    public static final RegistryObject<Item> DRIVER_ORDER = ITEMS.register("driver_order",
            () -> new DriverOrder(VEHICLE_DRIVER));
    public static final RegistryObject<EntityType<VehicleDriver>> SOVIET_DRIVER = UNITS.register("soviet_driver",
            () -> EntityType.Builder.<VehicleDriver>of(VehicleDriver::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":soviet_driver"));
    public static final RegistryObject<Item> SOVIET_DRIVER_ORDER = ITEMS.register("soviet_driver_order",
            () -> new DriverOrder(SOVIET_DRIVER));
    public static final RegistryObject<Item> NATO_DRIVER_HELMET = armor("nato_driver_helmet", ArmorItem.Type.HELMET);
    public static final RegistryObject<Item> SOVIET_DRIVER_HELMET = armor("soviet_driver_helmet", ArmorItem.Type.HELMET);

    public static final List<Pilot> PILOTS = List.of(Pilot.values());

    public enum Pilot {
        US_FIXED_WING("us_fixed_wing_pilot", false, PilotAircraftControl.Kind.FIXED_WING),
        US_HELICOPTER("us_helicopter_pilot", false, PilotAircraftControl.Kind.HELICOPTER),
        SOVIET_FIXED_WING("soviet_fixed_wing_pilot", true, PilotAircraftControl.Kind.FIXED_WING),
        SOVIET_HELICOPTER("soviet_helicopter_pilot", true, PilotAircraftControl.Kind.HELICOPTER);

        private static final Pilot[] ALL = values();
        public final String id;
        public final boolean soviet;
        public final RegistryObject<EntityType<VehicleDriver>> unit;
        public final RegistryObject<Item> order;
        public final RegistryObject<Item> helmet;

        final PilotAircraftControl.Kind aircraft;

        Pilot(String id, boolean soviet, PilotAircraftControl.Kind aircraft) {
            this.id = id;
            this.soviet = soviet;
            this.aircraft = aircraft;
            // 跟踪上限按区块计，实际发送仍受玩家视距限制；仅调整四种飞行员。
            unit = UNITS.register(id, () -> EntityType.Builder.<VehicleDriver>of(VehicleDriver::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F).clientTrackingRange(32).build(MOD_ID + ":" + id));
            order = ITEMS.register(id + "_order", () -> new DriverOrder(unit));
            helmet = armor(id + "_helmet", ArmorItem.Type.HELMET);
        }

        static Pilot of(EntityType<?> type) {
            for (Pilot pilot : ALL) if (pilot.unit.isPresent() && pilot.unit.get() == type) return pilot;
            return null;
        }
    }

    public static final RegistryObject<Item> DESERT_PASGT_HELMET = ITEMS.register("desert_pasgt_helmet",
            () -> new PasgtArmor(ArmorItem.Type.HELMET, "desert_pasgt_helmet"));
    public static final RegistryObject<Item> SUPPLY_POINT = ITEMS.register("supply_point", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> NATO_TAB_ICON = ITEMS.register("nato_tab_icon", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> ANTI_TANK_LAUNCHER = ITEMS.register("anti_tank_launcher", AntiTankLauncher::new);
    public static final RegistryObject<Item> STINGER_LAUNCHER = ITEMS.register("fim92_stinger", StingerLauncher::new);
    public static final RegistryObject<EntityType<Rifleman>> US_AIR_DEFENSE = usLauncher("us_air_defense", LauncherGunner.Role.STINGER);
    public static final RegistryObject<EntityType<Rifleman>> US_DESERT_AIR_DEFENSE = usLauncher("us_desert_air_defense", LauncherGunner.Role.STINGER);
    public static final RegistryObject<Item> US_AIR_DEFENSE_ORDER = ITEMS.register("us_air_defense_order",
            () -> new RiflemanOrder<>(US_AIR_DEFENSE));
    public static final RegistryObject<Item> US_DESERT_AIR_DEFENSE_ORDER = ITEMS.register("us_desert_air_defense_order",
            () -> new RiflemanOrder<>(US_DESERT_AIR_DEFENSE));
    public static final RegistryObject<EntityType<Rifleman>> US_ANTI_TANK = usLauncher("us_anti_tank", LauncherGunner.Role.NATO);
    public static final RegistryObject<EntityType<Rifleman>> US_DESERT_ANTI_TANK = usLauncher("us_desert_anti_tank", LauncherGunner.Role.NATO);
    public static final RegistryObject<Item> US_ANTI_TANK_ORDER = ITEMS.register("us_anti_tank_order",
            () -> new RiflemanOrder<>(US_ANTI_TANK));
    public static final RegistryObject<Item> US_DESERT_ANTI_TANK_ORDER = ITEMS.register("us_desert_anti_tank_order",
            () -> new RiflemanOrder<>(US_DESERT_ANTI_TANK));

    private static RegistryObject<EntityType<Rifleman>> usLauncher(String id, LauncherGunner.Role role) {
        return UNITS.register(id, () -> EntityType.Builder.<Rifleman>of(
                        (type, level) -> new LauncherGunner(type, level, role), MobCategory.CREATURE)
                .sized(0.6F, 1.8F).clientTrackingRange(10).build(MOD_ID + ":" + id));
    }

    public static final RegistryObject<CreativeModeTab> COMMANDABLE_GUNNERS_TAB = TABS.register("commandable_gunners",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.commandable_gunners"))
                    .icon(() -> new ItemStack(NATO_TAB_ICON.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(ORDER.get());
                        output.accept(MACHINE_GUNNER_ORDER.get());
                        output.accept(DESERT_RIFLEMAN_ORDER.get());
                        output.accept(DESERT_MACHINE_GUNNER_ORDER.get());
                        output.accept(US_MEDIC_ORDER.get());
                        output.accept(US_ENGINEER_ORDER.get());
                        output.accept(US_DESERT_MEDIC_ORDER.get());
                        output.accept(US_SNIPER_ORDER.get());
                        output.accept(US_DESERT_SNIPER_ORDER.get());
                        output.accept(US_ANTI_TANK_ORDER.get());
                        output.accept(US_DESERT_ANTI_TANK_ORDER.get());
                        output.accept(US_AIR_DEFENSE_ORDER.get());
                        output.accept(US_DESERT_AIR_DEFENSE_ORDER.get());
                        output.accept(DRIVER_ORDER.get());
                        for (Pilot pilot : PILOTS) if (!pilot.soviet) output.accept(pilot.order.get());
                    })
                    .build());

    public static final RegistryObject<CreativeModeTab> NATO_BUILDINGS_TAB = TABS.register("nato_buildings",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.commandable_gunners.nato_buildings"))
                    .icon(() -> new ItemStack(NATO_TAB_ICON.get()))
                    .displayItems((parameters, output) -> displayNatoBuildings(output))
                    .build());

    public static final RegistryObject<EntityType<M60A3Entity>> M60A3 = UNITS.register("m60a3",
            () -> EntityType.Builder.<M60A3Entity>of(M60A3Entity::new, MobCategory.MISC)
                    .sized(2.31F * M60A3Entity.MODEL_SCALE, M60A3Entity.MODEL_SCALE)
                    .setTrackingRange(512).setUpdateInterval(1).fireImmune()
                    .build(MOD_ID + ":m60a3"));
    public static final RegistryObject<EntityType<NatoM1A2Entity>> NATO_M1A2 = UNITS.register("nato_m1a2",
            () -> EntityType.Builder.<NatoM1A2Entity>of(NatoM1A2Entity::new, MobCategory.MISC)
                    .sized(4.62F, 2F).setTrackingRange(512).setUpdateInterval(1).fireImmune()
                    .build(MOD_ID + ":nato_m1a2"));
    public static final RegistryObject<EntityType<M113Entity>> M113 = UNITS.register("m113",
            () -> EntityType.Builder.<M113Entity>of(M113Entity::new, MobCategory.MISC)
                    .sized(3.64F, 2.55F).setTrackingRange(512).setUpdateInterval(1).fireImmune()
                    .build(MOD_ID + ":m113"));
    public static final RegistryObject<EntityType<WarsawT80bvmEntity>> WARSAW_T80BVM =
            UNITS.register(WarsawT80bvmIds.PATH,
                    () -> EntityType.Builder.<WarsawT80bvmEntity>of(WarsawT80bvmEntity::new, MobCategory.MISC)
                            .sized(4F, 2.7F).setTrackingRange(512).setUpdateInterval(2).fireImmune()
                            .build(WarsawT80bvmIds.ID));
    public static final List<RegistryObject<EntityType<WarsawGroundVehicleEntity>>> WARSAW_GROUND_VEHICLES =
            WarsawGroundVehicles.register(UNITS);
    public static final List<RegistryObject<EntityType<ReplacementVehicles.ModelVehicle>>> REPLACEMENT_VEHICLES =
            ReplacementVehicles.register(UNITS);
    public static final RegistryObject<EntityType<NatoFighterEntity>> NATO_F14 = registerFighter(NatoJet.F14, 5F, 3.5F);
    public static final RegistryObject<EntityType<NatoFighterEntity>> NATO_F16C = registerFighter(NatoJet.F16C, 2F, 1.7F);

    private static RegistryObject<EntityType<NatoFighterEntity>> registerFighter(NatoJet jet, float width, float height) {
        return UNITS.register(jet.type.getPath(), () -> EntityType.Builder.<NatoFighterEntity>of(
                (type, level) -> new NatoFighterEntity(type, level, jet), MobCategory.MISC)
                .sized(width, height).setTrackingRange(512).setUpdateInterval(2).fireImmune().build(jet.type.toString()));
    }

    private static final List<RegistryObject<VehicleDeployItem>> NATO_VEHICLES = VehicleDeployItems.register(ITEMS, false);
    public static final RegistryObject<CreativeModeTab> NATO_VEHICLES_TAB = TABS.register("nato_vehicles",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.commandable_gunners.nato_vehicles"))
                    .icon(() -> new ItemStack(NATO_VEHICLES.get(0).get()))
                    .displayItems((parameters, output) -> VehicleDeployItems.display(NATO_VEHICLES, output))
                    .build());
    private static final List<RegistryObject<VehicleDeployItem>> WARSAW_VEHICLES = VehicleDeployItems.register(ITEMS, true);
    public static final RegistryObject<CreativeModeTab> WARSAW_VEHICLES_TAB = TABS.register("warsaw_vehicles",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.commandable_gunners.warsaw_vehicles"))
                    .icon(() -> new ItemStack(WARSAW_VEHICLES.get(6).get()))
                    .displayItems((parameters, output) -> VehicleDeployItems.display(WARSAW_VEHICLES, output))
                    .build());

    public static final RegistryObject<HelipadItem> NATO_HELIPAD = ITEMS.register("nato_helipad", () -> new HelipadItem(1));
    public static final RegistryObject<HelipadItem> WARSAW_HELIPAD = ITEMS.register("warsaw_helipad", () -> new HelipadItem(2));
    public static final RegistryObject<NatoFuelDepot> NATO_FUEL_DEPOT = ITEMS.register(NatoFuelDepot.ID, NatoFuelDepot::new);
    public static final RegistryObject<ResourceGenerator> NATO_RESOURCE_GENERATOR = ITEMS.register(ResourceGenerator.NATO_ID,
            () -> new ResourceGenerator(RtsFaction.NATO));
    public static final RegistryObject<ResourceGenerator> WARSAW_RESOURCE_GENERATOR = ITEMS.register(ResourceGenerator.WARSAW_ID,
            () -> new ResourceGenerator(RtsFaction.WARSAW));

    private static void displayNatoBuildings(CreativeModeTab.Output output) {
        output.accept(NATO_FUEL_DEPOT.get());
        output.accept(NATO_RESOURCE_GENERATOR.get());
        output.accept(NATO_HELIPAD.get());
    }

    // 只移除创造分类和搜索里的展示项，保留旧存档与工程师图纸所用的物品编号。
    private static void removeLegacyDefenseTabItems(BuildCreativeModeTabContentsEvent event) {
        var entries = event.getEntries().iterator();
        while (entries.hasNext()) {
            var id = ForgeRegistries.ITEMS.getKey(entries.next().getKey().getItem());
            if (id != null && "entity_walls".equals(id.getNamespace())) entries.remove();
        }
    }

    public static final RegistryObject<Item> PASGT_HELMET = ITEMS.register("pasgt_helmet",
            () -> new PasgtArmor(ArmorItem.Type.HELMET, "pasgt_helmet"));
    public static final RegistryObject<Item> PASGT_CHESTPLATE = ITEMS.register("pasgt_chestplate",
            () -> new PasgtArmor(ArmorItem.Type.CHESTPLATE, "pasgt_chestplate"));
    private static final String ALICE_ID = "alice_load_bearing_equipment";
    public static final RegistryObject<Item> ALICE_LOAD_BEARING_EQUIPMENT = ITEMS.register(ALICE_ID,
            () -> new PasgtArmor(ArmorMaterials.LEATHER, ArmorItem.Type.CHESTPLATE, ALICE_ID));
    public static final RegistryObject<Item> SOVIET_HELMET = armor("soviet_helmet", ArmorItem.Type.HELMET);
    public static final RegistryObject<Item> SOVIET_CAMO_HELMET = armor("soviet_camo_helmet", ArmorItem.Type.HELMET);
    public static final RegistryObject<Item> SOVIET_COVER_HELMET = armor("soviet_cover_helmet", ArmorItem.Type.HELMET);
    public static final RegistryObject<Item> SOVIET_SUMMER_HELMET = armor("soviet_summer_helmet", ArmorItem.Type.HELMET);
    public static final RegistryObject<Item> SOVIET_CHESTPLATE = armor("soviet_chestplate", ArmorItem.Type.CHESTPLATE);
    public static final RegistryObject<Item> B5_ARMOR = armor("b5_armor", ArmorItem.Type.CHESTPLATE);
    public static final RegistryObject<Item> SOVIET_HARNESS = armor("soviet_harness", ArmorItem.Type.CHESTPLATE);
    public static final RegistryObject<Item> SOVIET_FRAG_VEST = armor("soviet_frag_vest", ArmorItem.Type.CHESTPLATE);
    private static RegistryObject<Item> armor(String id, ArmorItem.Type type) {
        return ITEMS.register(id, () -> new PasgtArmor(type, id));
    }
    public static final RegistryObject<Item> WARSAW_TAB_ICON = ITEMS.register("warsaw_tab_icon", () -> new Item(new Item.Properties()));
    public static final RegistryObject<CreativeModeTab> WARSAW_TAB = TABS.register("warsaw",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.commandable_gunners.warsaw"))
                    .icon(() -> new ItemStack(WARSAW_TAB_ICON.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(SOVIET_ORDER.get());
                        output.accept(SOVIET_MACHINE_GUNNER_ORDER.get());
                        output.accept(SOVIET_SUMMER_RIFLEMAN_ORDER.get());
                        output.accept(SOVIET_SUMMER_MACHINE_GUNNER_ORDER.get());
                        for (var spec : WARSAW_INFANTRY) output.accept(spec.order.get());
                        output.accept(SOVIET_MEDIC_ORDER.get());
                        output.accept(SOVIET_ENGINEER_ORDER.get());
                        output.accept(SOVIET_SUMMER_MEDIC_ORDER.get());
                        output.accept(SOVIET_DRIVER_ORDER.get());
                        for (Pilot pilot : PILOTS) if (pilot.soviet) output.accept(pilot.order.get());
                    }).build());
    static final List<RegistryObject<WarsawBuildingItem>> WARSAW_BUILDINGS = WarsawBuildingItem.register(ITEMS);
    public static final RegistryObject<CreativeModeTab> WARSAW_BUILDINGS_TAB = TABS.register("warsaw_buildings",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.commandable_gunners.warsaw_buildings"))
                    .icon(() -> new ItemStack(WARSAW_TAB_ICON.get()))
                    .displayItems((parameters, output) -> {
                        WARSAW_BUILDINGS.forEach(item -> output.accept(item.get()));
                        output.accept(WARSAW_HELIPAD.get());
                        output.accept(WARSAW_RESOURCE_GENERATOR.get());
                    })
                    .build());

    public static final RegistryObject<Item> US_MEDICAL_PACK = ITEMS.register(MedicalPack.US_ID, MedicalPack::new);
    public static final RegistryObject<Item> SOVIET_MEDICAL_PACK = ITEMS.register(MedicalPack.SOVIET_ID, MedicalPack::soviet);
    public static final RegistryObject<CreativeModeTab> EQUIPMENT_TAB = TABS.register("equipment",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.commandable_gunners.equipment"))
                    .icon(() -> new ItemStack(PASGT_HELMET.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(PASGT_HELMET.get());
                        output.accept(DESERT_PASGT_HELMET.get());
                        output.accept(PASGT_CHESTPLATE.get());
                        output.accept(ALICE_LOAD_BEARING_EQUIPMENT.get());
                        output.accept(SOVIET_HELMET.get());
                        output.accept(SOVIET_COVER_HELMET.get());
                        output.accept(SOVIET_CHESTPLATE.get());
                        output.accept(B5_ARMOR.get());
                        output.accept(SOVIET_HARNESS.get());
                        output.accept(SOVIET_CAMO_HELMET.get());
                        output.accept(SOVIET_SUMMER_HELMET.get());
                        output.accept(SOVIET_FRAG_VEST.get());
                        output.accept(NATO_DRIVER_HELMET.get());
                        output.accept(SOVIET_DRIVER_HELMET.get());
                        for (Pilot pilot : PILOTS) output.accept(pilot.helmet.get());
                        output.accept(US_MEDICAL_PACK.get());
                        output.accept(SOVIET_MEDICAL_PACK.get());
                        output.accept(SUPPLY_POINT.get());
                        output.accept(ANTI_TANK_LAUNCHER.get());
                        output.accept(STINGER_LAUNCHER.get());
                        output.accept(IRON_SLEDGEHAMMER.get());
                    })
                    .build());

    public static boolean isDesertGunner(EntityType<?> type) {
        return type == DESERT_RIFLEMAN.get() || type == DESERT_MACHINE_GUNNER.get()
                || type == US_DESERT_MEDIC.get() || type == US_DESERT_SNIPER.get() || type == US_DESERT_ANTI_TANK.get()
                || type == US_DESERT_AIR_DEFENSE.get();
    }

    static boolean isUsMedic(EntityType<?> type) {
        return type == US_MEDIC.get() || type == US_DESERT_MEDIC.get();
    }

    static boolean isSovietMedic(EntityType<?> type) {
        return type == SOVIET_MEDIC.get() || type == SOVIET_SUMMER_MEDIC.get();
    }

    static boolean isSummerGunner(EntityType<?> type) {
        return type == SOVIET_SUMMER_RIFLEMAN.get() || type == SOVIET_SUMMER_MACHINE_GUNNER.get()
                || type == SOVIET_SUMMER_MEDIC.get();
    }

    public GeneratedMod() {
        // 防御运行时已经移除独立模组标记，在这里统一注册到本模组的事件总线。
        new cn.blockforge.generated.entity_walls.GeneratedMod();
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        UNITS.register(bus);
        ITEMS.register(bus);
        BLOCKS.register(bus);
        TABS.register(bus);
        bus.addListener(EventPriority.LOWEST, GeneratedMod::removeLegacyDefenseTabItems);
        SOUNDS.register(bus);
        bus.addListener(GeneratedMod::registerVehicleContainers);
        NatoCommandSite.register(bus);
        NatoBuildingCollision.register(bus);
        Helipad.register(bus);
        NatoFuelDepot.register(bus);
        ResourceGenerator.register(bus);
        BuildingRoster.register(bus);
        bus.addListener(this::attributes);
        MinecraftForge.EVENT_BUS.addListener(MedicalPack::onLivingTick);
        MinecraftForge.EVENT_BUS.addListener(VehicleCrew::onDeployment);
        MinecraftForge.EVENT_BUS.addListener(HelipadBindings::join);
        MinecraftForge.EVENT_BUS.addListener(HelipadBindings::leave);
        MinecraftForge.EVENT_BUS.addListener(PilotChunkLoading::join);
        MinecraftForge.EVENT_BUS.addListener(PilotChunkLoading::leave);
        MinecraftForge.EVENT_BUS.addListener(PilotChunkLoading::unload);
        MinecraftForge.EVENT_BUS.addListener(PilotChunkLoading::tick);
        TrenchConfig.register();
        CoverConfig.register();
        CoverOrders.register();
        EnemyUnitPacket.register();
        AirportClearPacket.register();
    }

    private static void registerVehicleContainers(RegisterContainersEvent event) {
        event.add(M60A3.get());
        event.add(NATO_M1A2.get());
        event.add(M113.get());
    }

    private void attributes(EntityAttributeCreationEvent event) {
        event.put(RIFLEMAN.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(US_ENGINEER.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(SOVIET_ENGINEER.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(MACHINE_GUNNER.get(), MachineGunner.createTaczMercenaryAttributes().build());
        event.put(DESERT_RIFLEMAN.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(DESERT_MACHINE_GUNNER.get(), MachineGunner.createTaczMercenaryAttributes().build());
        event.put(US_MEDIC.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(US_DESERT_MEDIC.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(US_ANTI_TANK.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(US_DESERT_ANTI_TANK.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(US_AIR_DEFENSE.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(US_DESERT_AIR_DEFENSE.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(US_SNIPER.get(), Rifleman.createTaczMercenaryAttributes().add(Attributes.FOLLOW_RANGE, 110.0D).build());
        event.put(US_DESERT_SNIPER.get(), Rifleman.createTaczMercenaryAttributes().add(Attributes.FOLLOW_RANGE, 110.0D).build());
        event.put(SOVIET.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(SOVIET_MACHINE_GUNNER.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(SOVIET_SUMMER_RIFLEMAN.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(SOVIET_SUMMER_MACHINE_GUNNER.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(SOVIET_MEDIC.get(), Rifleman.createTaczMercenaryAttributes().build());
        event.put(SOVIET_SUMMER_MEDIC.get(), Rifleman.createTaczMercenaryAttributes().build());
        for (var spec : WARSAW_INFANTRY) {
            var attributes = Rifleman.createTaczMercenaryAttributes();
            if (spec.sniper()) attributes.add(Attributes.FOLLOW_RANGE, 110.0D);
            event.put(spec.unit.get(), attributes.build());
        }
        event.put(VEHICLE_DRIVER.get(), VehicleDriver.createDriverAttributes().build());
        event.put(SOVIET_DRIVER.get(), VehicleDriver.createDriverAttributes().build());
        for (Pilot pilot : PILOTS) event.put(pilot.unit.get(), VehicleDriver.createDriverAttributes().build());
    }
}
