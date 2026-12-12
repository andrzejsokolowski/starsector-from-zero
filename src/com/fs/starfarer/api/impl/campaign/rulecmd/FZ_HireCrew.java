package com.fs.starfarer.api.impl.campaign.rulecmd;

import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.Misc.Token;

import fromzero.State;
import fromzero.shop.Merchants;

/** Hires a frame-wright crew from the foreman the player is talking to. */
public class FZ_HireCrew extends BaseCommandPlugin {

    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
            Map<String, MemoryAPI> memoryMap) {
        float price = Merchants.nextCrewPrice();
        if (!Merchants.hire()) {
            dialog.getTextPanel().addPara("\"Come back when you can pay them.\"");
            return false;
        }
        dialog.getTextPanel().addPara("\"Done. They answer to you now, wherever your frames are.\"");
        dialog.getTextPanel().setFontSmallInsignia();
        dialog.getTextPanel().addPara("Paid %s. Frame-wright crews: %s of %s.", Misc.getHighlightColor(),
                Misc.getDGSCredits(price), "" + State.get().getCrews(), "" + Merchants.maxCrews());
        dialog.getTextPanel().setFontInsignia();
        return true;
    }
}
