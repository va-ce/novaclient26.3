package dev.novaclient.modules;

import dev.novaclient.api.ClientModule;
import dev.novaclient.api.ModuleContext;
import dev.novaclient.api.settings.BooleanSetting;
import dev.novaclient.api.settings.ChoiceSetting;
import dev.novaclient.api.settings.ModuleSetting;
import dev.novaclient.api.settings.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Local visual debugging for entities already tracked by the client.
 * It never requests entities or chunk data from a server.
 */
public final class EntityEspModule implements ClientModule {
    private static final List<String> COLORS = List.of("Cyan", "Rot", "Grün", "Blau", "Gelb", "Violett", "Weiß");
    private static final List<String> STYLES = List.of("Wireframe", "Gefüllt");

    private final BooleanSetting players = new BooleanSetting("players", "Spieler", true);
    private final BooleanSetting hostileMobs = new BooleanSetting("hostile_mobs", "Feindliche Mobs", true);
    private final BooleanSetting passiveMobs = new BooleanSetting("passive_mobs", "Passive Mobs", true);
    private final ChoiceSetting boxStyle = new ChoiceSetting("box_render_style", "Darstellung", "Gefüllt", STYLES);
    private final BooleanSetting throughWalls = new BooleanSetting("through_walls", "Durch Wände (nur mit Erlaubnis)", false);
    private final ChoiceSetting playerColor = new ChoiceSetting("player_color", "Spieler-Farbe", "Cyan", COLORS);
    private final ChoiceSetting hostileColor = new ChoiceSetting("hostile_color", "Feind-Farbe", "Rot", COLORS);
    private final ChoiceSetting passiveColor = new ChoiceSetting("passive_color", "Passive-Farbe", "Grün", COLORS);
    private final NumberSetting range = new NumberSetting("range", "Reichweite", 64.0, 8.0, 128.0, 8.0);
    private final NumberSetting lineWidth = new NumberSetting("line_width", "Linienbreite", 2.5, 1.0, 5.0, 0.5);
    private final BooleanSetting showNames = new BooleanSetting("show_names", "Namen über Entity", true);
    private final BooleanSetting showHealth = new BooleanSetting("show_health", "Lebenspunkte anzeigen", true);
    private final BooleanSetting showHealthBar = new BooleanSetting("show_health_bar", "Lebensbalken anzeigen", true);
    private final BooleanSetting showArmor = new BooleanSetting("show_armor", "Rüstung anzeigen", true);
    private final BooleanSetting showHeldItems = new BooleanSetting("show_held_items", "Hand-Items anzeigen", true);
    private final BooleanSetting showItemCounts = new BooleanSetting("show_item_counts", "Item-Anzahl anzeigen", true);
    private final BooleanSetting showDurability = new BooleanSetting("show_durability", "Haltbarkeit anzeigen", true);
    private final BooleanSetting showDistance = new BooleanSetting("show_distance", "Entfernung anzeigen", true);
    private final NumberSetting labelScale = new NumberSetting("label_scale", "Textgröße", 0.85, 0.5, 1.5, 0.05);

    private volatile boolean active;

    public EntityEspModule() {
        LevelExtractionEvents.END_EXTRACTION.register(context -> {
            if (active) renderTrackedEntities(Minecraft.getInstance());
        });
    }

    @Override public String id() { return "entity_esp"; }
    @Override public String name() { return "Entity ESP"; }
    @Override public String description() { return "Lokale Entity-Debugansicht mit Namens-, Lebens- und Ausrüstungsinfos"; }

    @Override
    public List<ModuleSetting<?>> settings() {
        return List.of(players, hostileMobs, passiveMobs, boxStyle, throughWalls,
                playerColor, hostileColor, passiveColor, range, lineWidth,
                showNames, showHealth, showHealthBar, showArmor, showHeldItems,
                showItemCounts, showDurability, showDistance, labelScale);
    }

    @Override public void onEnable(ModuleContext context) { active = true; }
    @Override public void onDisable(ModuleContext context) { active = false; }

    private void renderTrackedEntities(Minecraft client) {
        if (client.level == null || client.player == null || client.gui.screen() != null) return;
        if (!players.value() && !hostileMobs.value() && !passiveMobs.value()) return;

        double maxDistanceSquared = range.value() * range.value();
        float width = lineWidth.value().floatValue();
        float scale = labelScale.value().floatValue();
        boolean filled = "Gefüllt".equals(boxStyle.value());

        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity == client.player || entity.isRemoved()
                    || entity.distanceToSqr(client.player) > maxDistanceSquared) continue;

            int color = colorFor(entity);
            if (color == 0) continue;

            GizmoStyle style = filled
                    ? GizmoStyle.strokeAndFill(color, width, withAlpha(color, 0x70))
                    : GizmoStyle.stroke(color, width);
            GizmoProperties box = Gizmos.cuboid(entity.getBoundingBox(), style);
            if (throughWalls.value()) box.setAlwaysOnTop();

            renderLabels(entity, color, scale);
        }
    }

    private void renderLabels(Entity entity, int color, float scale) {
        int row = 0;
        if (showNames.value()) {
            String name = trim(entity.getName().getString(), 28);
            GizmoProperties label = Gizmos.billboardTextOverMob(entity, row++, name, color, scale);
            if (throughWalls.value()) label.setAlwaysOnTop();
        }
        if (showDistance.value()) {
            Minecraft client = Minecraft.getInstance();
            if (client.player != null) {
                String distance = String.format(Locale.ROOT, "%.1f m", Math.sqrt(entity.distanceToSqr(client.player)));
                GizmoProperties label = Gizmos.billboardTextOverMob(entity, row++, distance, 0xFFD8E5F5, scale * 0.9F);
                if (throughWalls.value()) label.setAlwaysOnTop();
            }
        }

        if (!(entity instanceof LivingEntity living)) return;

        if (showHealth.value()) {
            float max = Math.max(1.0F, living.getMaxHealth());
            float health = Math.max(0.0F, Math.min(max, living.getHealth()));
            String text = "HP " + String.format(Locale.ROOT, "%.1f/%.1f", health, max);
            if (showHealthBar.value()) text += " " + healthBar(health / max);
            int healthColor = health / max >= 0.60F ? 0xFF66F28A : health / max >= 0.30F ? 0xFFFFD05A : 0xFFFF6969;
            GizmoProperties label = Gizmos.billboardTextOverMob(entity, row++, text, healthColor, scale);
            if (throughWalls.value()) label.setAlwaysOnTop();
        }

        if (showArmor.value()) {
            List<String> armor = new ArrayList<>(4);
            addArmorSlot(armor, "H", living.getItemBySlot(EquipmentSlot.HEAD));
            addArmorSlot(armor, "C", living.getItemBySlot(EquipmentSlot.CHEST));
            addArmorSlot(armor, "L", living.getItemBySlot(EquipmentSlot.LEGS));
            addArmorSlot(armor, "B", living.getItemBySlot(EquipmentSlot.FEET));
            if (!armor.isEmpty()) {
                GizmoProperties label = Gizmos.billboardTextOverMob(entity, row++, "Armor " + String.join("  ", armor), 0xFFE0E8F4, scale);
                if (throughWalls.value()) label.setAlwaysOnTop();
            }
        }

        if (showHeldItems.value()) {
            ItemStack main = living.getMainHandItem();
            ItemStack off = living.getOffhandItem();
            if (!main.isEmpty() || !off.isEmpty()) {
                String mainText = describeStack(main);
                String offText = describeStack(off);
                GizmoProperties label = Gizmos.billboardTextOverMob(entity, row,
                        "Hand " + mainText + "  Off " + offText, 0xFFFFD98A, scale);
                if (throughWalls.value()) label.setAlwaysOnTop();
            }
        }
    }

    private void addArmorSlot(List<String> labels, String slot, ItemStack stack) {
        if (!stack.isEmpty()) {
            String text = slot + ":" + trim(stack.getHoverName().getString(), 10);
            if (showDurability.value() && stack.isDamageableItem()) {
                int remaining = Math.max(0, 100 - Math.round(100.0F * stack.getDamageValue() / stack.getMaxDamage()));
                text += " " + remaining + "%";
            }
            labels.add(text);
        }
    }

    private String describeStack(ItemStack stack) {
        if (stack.isEmpty()) return "—";
        String text = trim(stack.getHoverName().getString(), 12);
        if (showItemCounts.value() && stack.getCount() > 1) text += " x" + stack.getCount();
        if (showDurability.value() && stack.isDamageableItem()) {
            int remaining = Math.max(0, 100 - Math.round(100.0F * stack.getDamageValue() / stack.getMaxDamage()));
            text += " " + remaining + "%";
        }
        return text;
    }

    private static String healthBar(float ratio) {
        int filled = Math.max(0, Math.min(10, Math.round(ratio * 10.0F)));
        return "[" + "█".repeat(filled) + "░".repeat(10 - filled) + "]";
    }

    private static String trim(String value, int maxLength) {
        if (value == null) return "?";
        return value.length() <= maxLength ? value : value.substring(0, Math.max(1, maxLength - 1)) + "…";
    }

    private int colorFor(Entity entity) {
        if (entity instanceof AbstractClientPlayer) return players.value() ? colorValue(playerColor.value()) : 0;
        MobCategory category = entity.getType().getCategory();
        if (category == MobCategory.MONSTER) return hostileMobs.value() ? colorValue(hostileColor.value()) : 0;
        if (category != MobCategory.MISC && category.isFriendly()) return passiveMobs.value() ? colorValue(passiveColor.value()) : 0;
        return 0;
    }

    private static int colorValue(String name) {
        return switch (name) {
            case "Rot" -> 0xFFFF5555;
            case "Grün" -> 0xFF55FF75;
            case "Blau" -> 0xFF5599FF;
            case "Gelb" -> 0xFFFFCC44;
            case "Violett" -> 0xFFCC77FF;
            case "Weiß" -> 0xFFFFFFFF;
            default -> 0xFF39D5FF;
        };
    }

    private static int withAlpha(int argb, int alpha) {
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }
}
