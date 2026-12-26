package com.fs.starfarer.api.impl.campaign.rulecmd;

import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CoreInteractionListener;
import com.fs.starfarer.api.campaign.CustomCampaignEntityAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.Misc.Token;

import fromzero.frames.Catalog;
import fromzero.frames.DerelictEntity;
import fromzero.frames.Frame;
import fromzero.frames.Guards;
import fromzero.frames.Uniques;
import fromzero.ui.DerelictScreen;

/**
 * 0.26.0 (FZ-105): a derelict frame in space: "describe" writes what it is, "look" opens its screen. 0.28.0 (FZ-106): a unique
 * frame too, with "fight" for its guards.
 */
public class FZ_DerelictFrame extends BaseCommandPlugin {

    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
            Map<String, MemoryAPI> memoryMap) {
        SectorEntityToken target = dialog.getInteractionTarget();
        if (!(target instanceof CustomCampaignEntityAPI)
                || !(((CustomCampaignEntityAPI) target).getCustomPlugin() instanceof DerelictEntity)) return false;
        Frame f = ((DerelictEntity) ((CustomCampaignEntityAPI) target).getCustomPlugin()).frame();
        Catalog.Model m = f == null ? null : f.model();
        if (m == null) return false;
        String what = params.isEmpty() ? "" : params.get(0).getString(memoryMap);
        if ("fight".equals(what)) {
            Guards.fight(dialog, target, m.unique.guard, () -> {
                new ShowDefaultVisual().execute(null, dialog, Misc.tokenize(""), memoryMap);
                dialog.setPromptText("You decide to...");
                String locked = fromzero.frames.Derelicts.locked(m);
                if (locked == null) {
                    dialog.getTextPanel().addPara("With its guards gone, the " + m.name + " is yours to take.");
                } else {
                    dialog.getTextPanel().addPara("Its guards are gone.");
                    dialog.getTextPanel().addPara(locked, Misc.getNegativeHighlightColor());
                }
                Uniques.beaten(m, target, dialog.getTextPanel());
                options(dialog, false);
            });
            return true;
        }
        if (!"look".equals(what)) {
            String tier = "tier " + Catalog.tierName(m) + " frame";
            if (m.unique != null) {
                boolean guards = !Guards.beaten(target);
                dialog.getTextPanel().addPara("Your fleet approaches the " + m.name + ", a %s drifting without power.",
                        Misc.getHighlightColor(), tier);
                // The author's own line (0.28.0).
                dialog.getTextPanel().addPara(
                        "Your fleet manager tells you that this frame is most likely unique, one of a kind.");
                if (guards) {
                    dialog.getTextPanel().addPara(Misc.ucFirst(Guards.name(m.unique.guard)) + " are guarding it.");
                }
                options(dialog, guards);
                if (!fromzero.Settings.logisticsHalf()) off(dialog);
                return true;
            }
            dialog.getTextPanel().addPara("Your fleet approaches a damaged " + m.name + ", a %s. Its crew is long gone.",
                    Misc.getHighlightColor(), tier);
            if (!fromzero.Settings.logisticsHalf()) off(dialog);
            return true;
        }
        String guarded = m.unique == null || Guards.beaten(target) ? null : "You have to defeat its guards first.";
        DerelictScreen screen = new DerelictScreen(f, guarded, result -> {
            if (result == DerelictScreen.Result.NONE) return;
            Misc.fadeAndExpire(target, 1f);
            if (m.unique != null) {
                dialog.getTextPanel().addPara("The %s joins your fleet.", Misc.getHighlightColor(), m.name);
                leave(dialog);
                return;
            }
            if (result == DerelictScreen.Result.RUNNING) {
                dialog.getTextPanel().addPara("The " + m.name + " %s joins your fleet. It still needs repairs.",
                        Misc.getHighlightColor(), f.name);
                Uniques.reveal(dialog.getTextPanel());
                leave(dialog);
                return;
            }
            CargoAPI loot = fromzero.frames.Derelicts.stripped(f);
            fromzero.flotilla.RareFinds.offer(loot);
            dialog.getOptionPanel().clearOptions();
            dialog.setPromptText("");
            dialog.getVisualPanel().showLoot("Salvaged", loot, false, true, true, new CoreInteractionListener() {
                @Override
                public void coreUIDismissed() {
                    dialog.dismiss();
                    dialog.hideTextPanel();
                    dialog.hideVisualPanel();
                    // The dialog closes with the loot screen, so the find shows as a message on the map.
                    Uniques.reveal(null);
                }
            });
        });
        dialog.showCustomVisualDialog(screen.width(), screen.height(), screen);
        return true;
    }

    /** A unique frame's options, its guards first while there are any. */
    private static void options(InteractionDialogAPI dialog, boolean guards) {
        dialog.getOptionPanel().clearOptions();
        if (guards) dialog.getOptionPanel().addOption("Approach the guards", "fz_unique_fight");
        dialog.getOptionPanel().addOption("Take a closer look", "fz_derelict_look");
        dialog.getOptionPanel().addOption("Leave", "defaultLeave");
        dialog.getOptionPanel().setShortcut("defaultLeave", org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
    }

    private static void leave(InteractionDialogAPI dialog) {
        dialog.getOptionPanel().clearOptions();
        dialog.getOptionPanel().addOption("Leave", "defaultLeave");
        dialog.getOptionPanel().setShortcut("defaultLeave", org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
    }

    private static void off(InteractionDialogAPI dialog) {
        dialog.getTextPanel().addPara("Frames and logistics are turned off in the LunaLib settings.");
        dialog.getOptionPanel().setEnabled("fz_derelict_look", false);
        if (dialog.getOptionPanel().hasOption("fz_unique_fight")) dialog.getOptionPanel().setEnabled("fz_unique_fight", false);
    }
}
