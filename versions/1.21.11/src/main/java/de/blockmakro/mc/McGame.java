package de.blockmakro.mc;

import com.mojang.blaze3d.platform.InputConstants;
import de.blockmakro.core.Ids;
import de.blockmakro.core.Txt;
import de.blockmakro.core.game.GameApi;
import de.blockmakro.mc.mixin.FishingHookAccessor;
import de.blockmakro.mc.mixin.KeyboardInvoker;
import de.blockmakro.mc.mixin.MinecraftInvoker;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSelectTradePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.lwjgl.glfw.GLFW;

/**
 * Verbindet die Makros mit dieser Minecraft-Version. Alles läuft über dieselben Wege wie bei einem
 * Spieler mit Maus und Tastatur, also mit normaler Reichweite, Abbauzeit und Laufgeschwindigkeit.
 */
public final class McGame implements GameApi {
    /** Ergebnisfeld im Fenster eines Händlers, davor liegen die zwei Felder für die Ware. */
    private static final int RESULT_OF_TRADE = 2;

    private final Minecraft mc = Minecraft.getInstance();
    private final Set<Key> pressed = EnumSet.noneOf(Key.class);
    private final Map<BlockState, BlockInfo> infos = new IdentityHashMap<>();
    private boolean mining;
    private boolean holdingUse;
    private boolean pressingUse;
    private int useDelay;
    private boolean saying;
    private boolean turning;
    private float fromYaw;
    private float fromPitch;

    /** Vor jedem Makro-Tick aufrufen. */
    void beginTick() {
        turning = false;
    }

    /** Baut das Makro gerade ab? Dann darf das Spiel den Abbau nicht abbrechen. */
    public boolean isMining() {
        return mining;
    }

    /** Dreht sich die Figur in diesem Tick durch das Makro? */
    public boolean isTurning() {
        return turning;
    }

    /** Blickwinkel zwischen zwei Ticks, damit Drehungen weich aussehen. */
    public float smoothYaw(float partial) {
        return Mth.rotLerp(partial, fromYaw, mc.player.getYRot());
    }

    public float smoothPitch(float partial) {
        return Mth.lerp(partial, fromPitch, mc.player.getXRot());
    }

    // ---------------------------------------------------------------- Spieler

    @Override
    public boolean alive() {
        LocalPlayer p = mc.player;
        return p != null && mc.level != null && mc.gameMode != null && p.isAlive() && !p.isSpectator();
    }

    @Override
    public double x() {
        return mc.player.getX();
    }

    @Override
    public double y() {
        return mc.player.getY();
    }

    @Override
    public double z() {
        return mc.player.getZ();
    }

    @Override
    public double eyeY() {
        return mc.player.getEyeY();
    }

    @Override
    public float yaw() {
        return mc.player.getYRot();
    }

    @Override
    public float pitch() {
        return mc.player.getXRot();
    }

    @Override
    public void look(float yaw, float pitch) {
        LocalPlayer p = mc.player;
        if (!turning) {
            turning = true;
            fromYaw = p.getYRot();
            fromPitch = p.getXRot();
        }
        p.setYRot(yaw);
        p.setXRot(Mth.clamp(pitch, -90, 90));
    }

    @Override
    public boolean onGround() {
        return mc.player.onGround() || mc.player.getAbilities().flying;
    }

    @Override
    public boolean inWater() {
        return mc.player.isInWater();
    }

    @Override
    public boolean creative() {
        return mc.player.getAbilities().instabuild;
    }

    @Override
    public double reach() {
        return mc.player.blockInteractionRange();
    }

    @Override
    public double stat(String name) {
        LocalPlayer p = mc.player;
        return switch (name) {
            case "health" -> p.getHealth();
            case "food" -> p.getFoodData().getFoodLevel();
            case "level" -> p.experienceLevel;
            case "air" -> Math.max(0, Math.round(p.getAirSupply() * 20.0 / p.getMaxAirSupply()));
            case "armor" -> p.getArmorValue();
            default -> 0;
        };
    }

    @Override
    public boolean is(String state) {
        LocalPlayer p = mc.player;
        return switch (state) {
            case "water" -> p.isInWater();
            case "diving" -> p.isUnderWater();
            case "ground" -> p.onGround();
            case "sneak" -> p.isShiftKeyDown();
            case "sprint" -> p.isSprinting();
            case "fire" -> p.isOnFire();
            case "ride" -> p.isPassenger();
            case "sleep" -> p.isSleeping();
            case "glide" -> p.isFallFlying();
            default -> false;
        };
    }

    private KeyMapping mapping(Key key) {
        return switch (key) {
            case FORWARD -> mc.options.keyUp;
            case BACK -> mc.options.keyDown;
            case LEFT -> mc.options.keyLeft;
            case RIGHT -> mc.options.keyRight;
            case JUMP -> mc.options.keyJump;
            case SNEAK -> mc.options.keyShift;
            case SPRINT -> mc.options.keySprint;
        };
    }

    @Override
    public void key(Key key, boolean down) {
        KeyMapping m = mapping(key);
        if (down) {
            press(m);
            pressed.add(key);
        } else if (pressed.remove(key)) {
            release(m);
        }
    }

    private static void press(KeyMapping m) {
        if (!m.isDown()) {
            m.setDown(true); // bei "Umschalten" in den Optionen würde ein zweiter Druck wieder loslassen
        }
    }

    private void release(KeyMapping m) {
        if (mc.screen == null && held(KeyBindingHelper.getBoundKeyOf(m))) {
            return; // der Spieler hält sie selbst
        }
        m.setDown(false);
        if (m.isDown()) {
            m.setDown(true); // bei "Schleichen: umschalten" löst erst ein zweiter Druck
        }
    }

    private boolean held(InputConstants.Key key) {
        if (key.getValue() < 0) {
            return false;
        }
        return switch (key.getType()) {
            case KEYSYM -> InputConstants.isKeyDown(mc.getWindow(), key.getValue());
            case MOUSE -> GLFW.glfwGetMouseButton(mc.getWindow().handle(), key.getValue()) == GLFW.GLFW_PRESS;
            default -> false;
        };
    }

    /** Ist eine Tastenbelegung wirklich gedrückt, auch bei offenem Fenster? */
    boolean held(KeyMapping mapping) {
        return held(KeyBindingHelper.getBoundKeyOf(mapping));
    }

    @Override
    public boolean keyDown(String key) {
        if (mc.screen != null) {
            return false;
        }
        try {
            return held(InputConstants.getKey(key));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    @Override
    public void press(String name, boolean down) {
        InputConstants.Key key;
        try {
            key = InputConstants.getKey(name);
        } catch (IllegalArgumentException e) {
            return; // gibt es in dieser Version nicht
        }
        int code = key.getValue();
        if (code < 0 || key.getType() == InputConstants.Type.MOUSE || !down && mc.screen == null && held(key)) {
            return;
        }
        KeyEvent event = key.getType() == InputConstants.Type.SCANCODE ? new KeyEvent(GLFW.GLFW_KEY_UNKNOWN, code, 0)
                : new KeyEvent(code, GLFW.glfwGetKeyScancode(code), 0);
        ((KeyboardInvoker) mc.keyboardHandler).blockmakro$keyPress(mc.getWindow().handle(),
                down ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE, event);
    }

    @Override
    public boolean typing() {
        return mc.screen instanceof ChatScreen || mc.screen instanceof EditorScreen;
    }

    // ---------------------------------------------------------------- Welt

    @Override
    public BlockInfo block(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        if (mc.level.isOutsideBuildHeight(pos)) {
            return BlockInfo.AIR;
        }
        if (!mc.level.hasChunkAt(pos)) {
            return BlockInfo.UNLOADED;
        }
        BlockState state = mc.level.getBlockState(pos);
        return infos.computeIfAbsent(state, s -> describe(s, pos));
    }

    private BlockInfo describe(BlockState state, BlockPos pos) {
        String id = Names.of(state.getBlock());
        VoxelShape shape = state.getCollisionShape(mc.level, pos);
        FluidState fluid = state.getFluidState();
        int age = 0;
        int maxAge = -1;
        for (Property<?> p : state.getProperties()) {
            if (p instanceof IntegerProperty i && p.getName().equals("age")) {
                age = state.getValue(i);
                maxAge = i.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(-1);
            }
        }
        // Auf hohen Schnee setzt ein Klick den Block obendrauf, statt ihn zu ersetzen.
        boolean high = state.hasProperty(SnowLayerBlock.LAYERS) && state.getValue(SnowLayerBlock.LAYERS) > 1;
        return new BlockInfo(id, shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y), state.canBeReplaced() && !high,
                fluid.is(FluidTags.WATER), fluid.is(FluidTags.LAVA), Ids.harmful(id),
                state.getDestroySpeed(mc.level, pos), age, maxAge, state.hasBlockEntity() || Ids.interactive(id), true);
    }

    @Override
    public int light(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        int sky = mc.level.getBrightness(LightLayer.SKY, pos) - mc.level.getSkyDarken();
        return Math.max(sky, mc.level.getBrightness(LightLayer.BLOCK, pos));
    }

    @Override
    public int dayTime() {
        return (int) Math.floorMod(mc.level.getDayTime(), 24000L);
    }

    @Override
    public boolean raining() {
        return mc.level.isRaining();
    }

    @Override
    public String dimension() {
        return Names.shorten(mc.level.dimension().identifier());
    }

    @Override
    public void leave() {
        // Erst nach diesem Tick, denn danach gibt es keine Welt mehr.
        mc.schedule(() -> {
            if (mc.level != null) {
                mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
            }
        });
    }

    @Override
    public List<Mob> mobs(double radius) {
        List<Mob> out = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            double distance = e.distanceTo(mc.player);
            if (e != mc.player && distance <= radius && !e.isRemoved()) {
                Mob m = mob(e, distance);
                if (m != null) {
                    out.add(m);
                }
            }
        }
        out.sort(Comparator.comparingDouble(Mob::distance));
        return out;
    }

    private static Mob mob(Entity e, double distance) {
        Mob.Type type;
        String id;
        if (e instanceof ItemEntity item) {
            type = Mob.Type.ITEM;
            id = Names.of(item.getItem().getItem());
        } else if (e instanceof Player) {
            type = Mob.Type.PLAYER;
            id = "player";
        } else if (e instanceof net.minecraft.world.entity.Mob living && living.isAlive()) {
            type = e instanceof Enemy ? Mob.Type.HOSTILE : e instanceof Animal ? Mob.Type.ANIMAL : Mob.Type.OTHER;
            id = Names.of(e.getType());
        } else {
            return null;
        }
        return new Mob(id, type, e.getX(), e.getY(), e.getZ(), e.getBbHeight(), distance, e);
    }

    // ---------------------------------------------------------------- Fadenkreuz

    private BlockHitResult clip(Vec3 direction, double length) {
        Vec3 eye = mc.player.getEyePosition();
        return mc.level.clip(new ClipContext(eye, eye.add(direction.scale(length)), ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, mc.player));
    }

    /** Was im Fadenkreuz ist, berechnet mit dem Blick von jetzt und nicht von vor einem Tick. */
    private HitResult aim() {
        LocalPlayer p = mc.player;
        Vec3 eye = p.getEyePosition();
        Vec3 direction = Vec3.directionFromRotation(p.getXRot(), p.getYRot());
        BlockHitResult block = clip(direction, p.blockInteractionRange());
        double reach = p.entityInteractionRange();
        if (block.getType() != HitResult.Type.MISS) {
            reach = Math.min(reach, block.getLocation().distanceTo(eye));
        }
        Vec3 ray = direction.scale(reach);
        AABB area = p.getBoundingBox().expandTowards(ray).inflate(1);
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(p, eye, eye.add(ray), area,
                e -> !e.isSpectator() && e.isPickable(), reach * reach);
        return entity != null ? entity : block;
    }

    private static Hit hit(HitResult h) {
        if (h instanceof EntityHitResult e) {
            Mob m = mob(e.getEntity(), 0);
            Entity x = e.getEntity();
            return new Hit(0, 0, 0, 0, m != null ? m
                    : new Mob(Names.of(x.getType()), Mob.Type.OTHER, x.getX(), x.getY(), x.getZ(), x.getBbHeight(), 0, x));
        }
        if (h instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK) {
            BlockPos p = b.getBlockPos();
            return new Hit(p.getX(), p.getY(), p.getZ(), b.getDirection().get3DDataValue(), null);
        }
        return null;
    }

    @Override
    public Hit target() {
        return hit(aim());
    }

    @Override
    public Hit ray(double x, double y, double z) {
        Vec3 direction = new Vec3(x, y, z).subtract(mc.player.getEyePosition());
        return direction.lengthSqr() < 1e-8 ? null : hit(clip(direction.normalize(), reach()));
    }

    @Override
    public void mine() {
        if (aim() instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK && !mc.player.isUsingItem()) {
            mining = true;
            if (mc.gameMode.continueDestroyBlock(b.getBlockPos(), b.getDirection())) {
                mc.player.swing(InteractionHand.MAIN_HAND);
            }
        }
    }

    @Override
    public void stopMining() {
        if (mining) {
            mining = false;
            if (mc.gameMode != null && mc.level != null) {
                mc.gameMode.stopDestroyBlock();
            }
        }
    }

    @Override
    public void use() {
        mc.hitResult = aim();
        ((MinecraftInvoker) mc).blockmakro$startUseItem();
    }

    @Override
    public void holdUse(boolean down) {
        if (down) {
            // Benutzt nur das Item. Ein normaler Rechtsklick würde zum Beispiel die Truhe vor der Figur öffnen,
            // deshalb darf das Spiel in dieser Zeit nicht von selbst klicken.
            ((MinecraftInvoker) mc).blockmakro$setRightClickDelay(4);
            if (!mc.player.isUsingItem() && useDelay-- <= 0) {
                useDelay = 3;
                if (mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND) instanceof InteractionResult.Success s
                        && s.swingSource() == InteractionResult.SwingSource.CLIENT) {
                    mc.player.swing(InteractionHand.MAIN_HAND);
                }
            }
            press(mc.options.keyUse);
            holdingUse = true;
        } else if (holdingUse) {
            holdingUse = false;
            useDelay = 0;
            letGo();
        }
    }

    @Override
    public void pressUse(boolean down) {
        if (down) {
            pressingUse = true;
            press(mc.options.keyUse);
            // Ohne offenes Fenster klickt das Spiel selbst alle vier Ticks, solange die Taste unten ist.
            if (mc.screen != null && !mc.player.isUsingItem() && useDelay-- <= 0) {
                useDelay = 3;
                use();
            }
        } else if (pressingUse) {
            pressingUse = false;
            useDelay = 0;
            letGo();
        }
    }

    /** Lässt die rechte Maustaste los. Ein gespannter Bogen schießt dann. */
    private void letGo() {
        release(mc.options.keyUse);
        if (mc.player != null && mc.gameMode != null && mc.player.isUsingItem() && !mc.options.keyUse.isDown()) {
            mc.gameMode.releaseUsingItem(mc.player);
        }
    }

    @Override
    public int bobber() {
        FishingHook hook = mc.player.fishing;
        if (hook == null || hook.isRemoved()) {
            return -1;
        }
        // Hängt ein Mob am Haken, beißt nie ein Fisch an. Dann wird auch eingeholt.
        return ((FishingHookAccessor) hook).blockmakro$biting() || hook.getHookedIn() != null ? 1 : 0;
    }

    @Override
    public boolean using() {
        return mc.player.isUsingItem();
    }

    @Override
    public void hit() {
        HitResult h = aim();
        if (h instanceof EntityHitResult e) {
            if (e.getEntity() instanceof Player) {
                return;
            }
            mc.gameMode.attack(mc.player, e.getEntity());
        } else if (h instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK) {
            mc.gameMode.startDestroyBlock(b.getBlockPos(), b.getDirection());
        }
        mc.player.swing(InteractionHand.MAIN_HAND);
    }

    @Override
    public double hitReady() {
        return mc.player.getAttackStrengthScale(0.5F);
    }

    // ---------------------------------------------------------------- Inventar

    private static Item item(ItemStack s) {
        return s.isEmpty() ? Item.EMPTY
                : new Item(Names.of(s.getItem()), s.getCount(), s.getDamageValue(), s.getMaxDamage(), s.has(DataComponents.FOOD));
    }

    @Override
    public Item item(int slot) {
        return item(mc.player.getInventory().getItem(slot));
    }

    @Override
    public int slot() {
        return mc.player.getInventory().getSelectedSlot();
    }

    @Override
    public void slot(int hotbar) {
        mc.player.getInventory().setSelectedSlot(hotbar);
    }

    /** Platznummer im gerade offenen Fenster oder -1. */
    private int menuSlot(AbstractContainerMenu menu, int slot) {
        for (Slot s : menu.slots) {
            if (s.container == mc.player.getInventory() && s.getContainerSlot() == slot) {
                return s.index;
            }
        }
        return -1;
    }

    private void click(int slot, int button, ClickType type) {
        if (slot >= 0) {
            mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, slot, button, type, mc.player);
        }
    }

    @Override
    public void swap(int slot, int hotbar) {
        click(menuSlot(mc.player.containerMenu, slot), hotbar, ClickType.SWAP);
    }

    @Override
    public Armor armor(int slot) {
        ItemStack stack = mc.player.getInventory().getItem(slot);
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable == null) {
            return null;
        }
        EquipmentSlot body = equippable.slot();
        int at = switch (body) {
            case FEET -> 36;
            case LEGS -> 37;
            case CHEST -> 38;
            case HEAD -> 39;
            default -> -1;
        };
        ItemAttributeModifiers mods = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        double points = mods.compute(Attributes.ARMOR, 0, body) + 0.5 * mods.compute(Attributes.ARMOR_TOUGHNESS, 0, body);
        // Jede Stufe „Schutz“ hält etwa so viel ab wie ein Rüstungspunkt.
        return at < 0 ? null : new Armor(at, points + (points > 0 ? level(stack, Enchantments.PROTECTION) : 0));
    }

    @Override
    public void drop(int slot, boolean all) {
        click(menuSlot(mc.player.containerMenu, slot), all ? 1 : 0, ClickType.THROW);
    }

    @Override
    public double toolSpeed(int slot, int x, int y, int z) {
        BlockState state = mc.level.getBlockState(new BlockPos(x, y, z));
        ItemStack stack = mc.player.getInventory().getItem(slot);
        double speed = stack.getDestroySpeed(state);
        if (speed > 1) {
            int level = level(stack, Enchantments.EFFICIENCY);
            speed += level > 0 ? level * level + 1 : 0;
        }
        boolean drops = !state.requiresCorrectToolForDrops() || stack.isCorrectToolForDrops(state);
        return drops ? speed : speed * 0.3;
    }

    @Override
    public double weaponDamage(int slot) {
        ItemStack stack = mc.player.getInventory().getItem(slot);
        ItemAttributeModifiers mods = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        double damage = mods.compute(Attributes.ATTACK_DAMAGE, 1, EquipmentSlot.MAINHAND);
        int sharp = level(stack, Enchantments.SHARPNESS);
        damage += sharp > 0 ? 0.5 * sharp + 0.5 : 0;
        // Nach einem Treffer ist ein Mob eine halbe Sekunde geschützt, schneller schlagen bringt also nichts.
        return damage * Math.min(2, mods.compute(Attributes.ATTACK_SPEED, 4, EquipmentSlot.MAINHAND));
    }

    private int level(ItemStack stack, ResourceKey<Enchantment> enchantment) {
        return mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(enchantment)
                .map(e -> EnchantmentHelper.getItemEnchantmentLevel(e, stack)).orElse(0);
    }

    private List<Slot> containerSlots() {
        AbstractContainerMenu menu = mc.player.containerMenu;
        List<Slot> out = new ArrayList<>();
        if (!(menu instanceof InventoryMenu)) {
            for (Slot s : menu.slots) {
                if (s.container != mc.player.getInventory()) {
                    out.add(s);
                }
            }
        }
        return out;
    }

    @Override
    public int containerSize() {
        return mc.player.containerMenu instanceof InventoryMenu ? -1 : containerSlots().size();
    }

    @Override
    public Item containerItem(int slot) {
        return item(containerSlots().get(slot).getItem());
    }

    @Override
    public String containerTitle() {
        return mc.screen == null || containerSize() < 0 ? "" : mc.screen.getTitle().getString();
    }

    @Override
    public String containerName(int slot) {
        return containerSlots().get(slot).getItem().getHoverName().getString();
    }

    @Override
    public void clickContainer(int slot, Click click) {
        click(containerSlots().get(slot).index, click == Click.RIGHT ? 1 : 0,
                click == Click.SHIFT ? ClickType.QUICK_MOVE : ClickType.PICKUP);
    }

    @Override
    public boolean choose(int option) {
        AbstractContainerMenu menu = mc.player.containerMenu;
        // Wie viele Angebote es gibt und welches schon gewählt ist, verraten nur diese beiden Fenster.
        int options = menu instanceof StonecutterMenu s ? s.getNumberOfVisibleRecipes()
                : menu instanceof LoomMenu l ? l.getSelectablePatterns().size() : 3;
        int chosen = menu instanceof StonecutterMenu s ? s.getSelectedRecipeIndex()
                : menu instanceof LoomMenu l ? l.getSelectedBannerPatternIndex() : -1;
        if (option < options && option == chosen) {
            return true;
        }
        if (option >= options || menu instanceof InventoryMenu || !menu.clickMenuButton(mc.player, option)) {
            return false;
        }
        mc.gameMode.handleInventoryButtonClick(menu.containerId, option);
        return true;
    }

    @Override
    public void quickMove(boolean fromContainer, int slot) {
        int index = fromContainer ? containerSlots().get(slot).index : menuSlot(mc.player.containerMenu, slot);
        click(index, 0, ClickType.QUICK_MOVE);
    }

    @Override
    public void closeContainer() {
        mc.player.closeContainer();
    }

    @Override
    public Craft craft(String wanted) {
        AbstractContainerMenu menu = mc.player.containerMenu;
        int grid = menu instanceof CraftingMenu ? 3 : menu instanceof InventoryMenu ? 2 : 0;
        ContextMap context = SlotDisplayContext.fromLevel(mc.level);
        net.minecraft.world.entity.player.StackedItemContents have = new net.minecraft.world.entity.player.StackedItemContents();
        mc.player.getInventory().fillStackedContents(have);
        Craft problem = Craft.NO_RECIPE;
        for (RecipeCollection c : mc.player.getRecipeBook().getCollections()) {
            for (RecipeDisplayEntry r : c.getRecipes()) {
                int size = size(r.display());
                if (size == 0 || r.resultItems(context).stream().noneMatch(s -> Names.of(s.getItem()).equals(wanted))) {
                    continue;
                }
                if (size > grid) {
                    problem = problem == Craft.MISSING ? problem : Craft.NEED_TABLE;
                } else if (r.canCraft(have)) {
                    mc.gameMode.handlePlaceRecipe(menu.containerId, r.id(), false);
                    return Craft.OK;
                } else {
                    problem = Craft.MISSING;
                }
            }
        }
        return problem;
    }

    /** Kantenlänge des nötigen Rasters, 0 wenn es kein Werkbankrezept ist. */
    private static int size(RecipeDisplay display) {
        if (display instanceof ShapedCraftingRecipeDisplay s) {
            return Math.max(s.width(), s.height());
        }
        if (display instanceof ShapelessCraftingRecipeDisplay s) {
            return s.ingredients().size() > 4 ? 3 : 2;
        }
        return 0;
    }

    @Override
    public Trade trade(int offer) {
        if (!(mc.player.containerMenu instanceof MerchantMenu menu) || menu.getOffers().isEmpty()) {
            return Trade.NOT_OPEN; // die Angebote kommen kurz nach dem Fenster an
        }
        MerchantOffers offers = menu.getOffers();
        if (offer < 0 || offer >= offers.size()) {
            return Trade.NO_OFFER;
        }
        MerchantOffer o = offers.get(offer);
        if (o.isOutOfStock()) {
            return Trade.SOLD_OUT;
        }
        if (!owns(menu, o.getCostA()) || !owns(menu, o.getCostB())) {
            return Trade.MISSING;
        }
        menu.setSelectionHint(offer);
        menu.tryMoveItems(offer);
        mc.player.connection.send(new ServerboundSelectTradePacket(offer));
        return Trade.OK;
    }

    /** Reicht die Ware im Inventar und in den beiden Feldern des Händlers für diesen Preis? */
    private static boolean owns(MerchantMenu menu, ItemStack price) {
        int count = 0;
        for (Slot s : menu.slots) {
            count += s.index != RESULT_OF_TRADE && ItemStack.isSameItem(s.getItem(), price) ? s.getItem().getCount() : 0;
        }
        return price.isEmpty() || count >= price.getCount();
    }

    private int resultSlot() {
        AbstractContainerMenu menu = mc.player.containerMenu;
        return menu instanceof CraftingMenu || menu instanceof InventoryMenu ? 0 : menu instanceof MerchantMenu ? RESULT_OF_TRADE : -1;
    }

    @Override
    public Item craftResult() {
        int slot = resultSlot();
        return slot < 0 ? Item.EMPTY : item(mc.player.containerMenu.getSlot(slot).getItem());
    }

    @Override
    public void takeCraft() {
        click(resultSlot(), 0, ClickType.QUICK_MOVE);
    }

    // ---------------------------------------------------------------- Ausgabe

    @Override
    public void say(String text) {
        saying = true;
        try {
            mc.player.displayClientMessage(Component.literal(text), false);
        } finally {
            saying = false;
        }
    }

    /** Zeigt das Makro gerade selbst etwas im Chat an? Darauf soll es nicht reagieren. */
    boolean isSaying() {
        return saying;
    }

    @Override
    public void chat(String text) {
        if (text.startsWith("/")) {
            mc.player.connection.sendCommand(text.substring(1));
        } else {
            mc.player.connection.sendChat(text);
        }
    }

    @Override
    public void sound() {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0F, 1.0F));
    }

    @Override
    public Txt name(String id) {
        return Txt.same(Names.display(id));
    }
}
