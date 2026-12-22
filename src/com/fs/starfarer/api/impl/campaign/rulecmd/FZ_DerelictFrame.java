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
import fromzero.ui.DerelictScreen;

/** 0.26.0 (FZ-105): a derelict frame in space: "describe" writes what it is, "look" opens its screen. */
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
        if (!"look".equals(params.isEmpty() ? "" : params.get(0).getString(memoryMap))) {
            String tier = "tier " + Catalog.tierName(m) + " frame";
            dialog.getTextPanel().addPara("Your fleet approaches a damaged %s, the " + m.name + ". There is nobody aboard.",
                    Misc.getHighlightColor(), tier);
            if (!fromzero.Settings.logisticsHalf()) {
                dialog.getTextPanel().addPara("Frames and logistics are off in LunaLib.");
                dialog.getOptionPanel().setEnabled("fz_derelict_look", false);
            }
            return true;
        }
        DerelictScreen screen = new DerelictScreen(f, result -> {
            if (result == DerelictScreen.Result.NONE) return;
            Misc.fadeAndExpire(target, 1f);
            if (result == DerelictScreen.Result.RUNNING) {
                dialog.getTextPanel().addPara("The " + m.name + " %s joins your fleet, still damaged.",
                        Misc.getHighlightColor(), f.name);
                dialog.getOptionPanel().clearOptions();
                dialog.getOptionPanel().addOption("Leave", "defaultLeave");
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
                }
            });
        });
        dialog.showCustomVisualDialog(screen.width(), screen.height(), screen);
        return true;
    }
}
