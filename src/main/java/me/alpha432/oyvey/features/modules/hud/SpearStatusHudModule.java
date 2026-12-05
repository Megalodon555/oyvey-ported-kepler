// SPDX-License-Identifier: GPL-3.0-only
// Ported from Spear Tech (babou.speartech).
package me.alpha432.oyvey.features.modules.hud;

import me.alpha432.oyvey.event.impl.render.Render2DEvent;
import me.alpha432.oyvey.features.modules.client.HudModule;
import me.alpha432.oyvey.features.modules.combat.SpearAuraModule;
import me.alpha432.oyvey.features.settings.Setting;
import net.minecraft.tags.ItemTags;

import java.awt.Color;
import java.util.Locale;

public final class SpearStatusHudModule extends HudModule {
    private static final String LABEL = "Spear  ";

    private final Setting<Boolean> shadow = bool("Shadow", true);
    private final Setting<Color> labelColor = color("LabelColor", 180, 180, 180, 255);
    private final Setting<Color> valueColor = color("ValueColor", 255, 255, 255, 255);
    private final Setting<Color> readyColor = color("ReadyColor", 80, 230, 120, 255);

    public SpearStatusHudModule() {
        super("SpearStatus", "Displays spear charge, reach and Lunge level.", 150, 10);
    }

    @Override
    protected void render(Render2DEvent event) {
        if (nullCheck()) return;

        var weapon = mc.player.getMainHandItem();
        boolean holdingSpear = weapon.is(ItemTags.SPEARS);
        float charge = mc.player.getAttackStrengthScale(0.0f);
        boolean ready = holdingSpear && charge >= 0.99f;
        String state = !holdingSpear ? "No spear" : ready ? "Ready" : Math.round(charge * 100.0f) + "%";
        int level = holdingSpear ? SpearAuraModule.lungeLevel(weapon) : 0;
        String lunge = switch (level) {
            case 0 -> "-";
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> Integer.toString(level);
        };
        String details = String.format(Locale.ROOT, "%s | %.1fm | Lunge %s",
                state, SpearAuraModule.currentRange(mc.player), lunge);

        int labelWidth = mc.font.width(LABEL);
        setWidth(labelWidth + mc.font.width(details));
        setHeight(mc.font.lineHeight);
        super.render(event);

        int x = (int) getX();
        int y = (int) getY();
        event.getContext().drawString(mc.font, LABEL, x, y, labelColor.getValue().getRGB(), shadow.getValue());
        event.getContext().drawString(mc.font, details, x + labelWidth, y,
                (ready ? readyColor : valueColor).getValue().getRGB(), shadow.getValue());
    }
}
