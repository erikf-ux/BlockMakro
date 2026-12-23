package de.blockmakro.mc;

import de.blockmakro.core.ui.Host;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/** Kennungen, Anzeigenamen und Bilder von Blöcken, Items und Mobs. */
final class Names {
    private static final Map<String, ItemStack> ICONS = new HashMap<>();
    /** Blöcke ohne eigenes Item bekommen ein passendes Bild. */
    private static final Map<String, Item> STAND_IN = Map.of(
            "water", Items.WATER_BUCKET, "lava", Items.LAVA_BUCKET, "fire", Items.FLINT_AND_STEEL,
            "wheat", Items.WHEAT, "carrots", Items.CARROT, "potatoes", Items.POTATO, "beetroots", Items.BEETROOT,
            "farmland", Items.WOODEN_HOE);

    private Names() {
    }

    /** Kurze Kennung ohne "minecraft:", Inhalte anderer Mods behalten ihren Namensraum. */
    static String shorten(Identifier id) {
        return id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
    }

    static String of(Item item) {
        return shorten(BuiltInRegistries.ITEM.getKey(item));
    }

    static String of(Block block) {
        return shorten(BuiltInRegistries.BLOCK.getKey(block));
    }

    static String of(EntityType<?> type) {
        return shorten(BuiltInRegistries.ENTITY_TYPE.getKey(type));
    }

    private static <T> T find(Registry<T> registry, String id) {
        Identifier key = Identifier.tryParse(id.indexOf(':') >= 0 ? id : "minecraft:" + id);
        return key == null ? null : registry.getOptional(key).orElse(null);
    }

    static ItemStack icon(String id) {
        return ICONS.computeIfAbsent(id, k -> {
            Item item = STAND_IN.get(k);
            if (item == null) {
                item = find(BuiltInRegistries.ITEM, k);
            }
            if (item == null) {
                Block block = find(BuiltInRegistries.BLOCK, k);
                item = block == null ? null : block.asItem();
            }
            return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
        });
    }

    /** Tränke hießen sonst alle „Nicht braubarer Trank“, denn ihre Wirkung steht nicht in der Kennung. */
    private static String display(Item item) {
        ItemStack stack = new ItemStack(item);
        return stack.has(DataComponents.POTION_CONTENTS) ? Component.translatable(item.getDescriptionId()).getString()
                : stack.getHoverName().getString();
    }

    /** Name in der Sprache des Spiels, sonst die Kennung selbst. */
    static String display(String id) {
        Item item = find(BuiltInRegistries.ITEM, id);
        if (item != null && item != Items.AIR) {
            return display(item);
        }
        Block block = find(BuiltInRegistries.BLOCK, id);
        if (block != null) {
            return block.getName().getString();
        }
        EntityType<?> type = find(BuiltInRegistries.ENTITY_TYPE, id);
        return type != null ? type.getDescription().getString() : id;
    }

    static List<Host.Entry> catalog(Host.Catalog which, String language) {
        List<Host.Entry> out = new ArrayList<>();
        switch (which) {
            case ITEMS -> {
                for (Item i : BuiltInRegistries.ITEM) {
                    if (i != Items.AIR) {
                        out.add(new Host.Entry(of(i), display(i)));
                    }
                }
            }
            case BLOCKS -> {
                for (Block b : BuiltInRegistries.BLOCK) {
                    String id = of(b);
                    if (!id.endsWith("air")) {
                        out.add(new Host.Entry(id, b.getName().getString()));
                    }
                }
            }
            case MOBS -> {
                for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
                    if (t.getCategory() != MobCategory.MISC || t == EntityType.VILLAGER || t == EntityType.IRON_GOLEM
                            || t == EntityType.SNOW_GOLEM) {
                        out.add(new Host.Entry(of(t), t.getDescription().getString()));
                    }
                }
            }
        }
        Collator order = Collator.getInstance(Locale.forLanguageTag(language.replace('_', '-')));
        out.sort(Comparator.comparing(Host.Entry::name, order));
        return out;
    }
}
