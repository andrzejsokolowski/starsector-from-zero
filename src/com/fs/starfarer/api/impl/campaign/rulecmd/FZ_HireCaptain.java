package com.fs.starfarer.api.impl.campaign.rulecmd;

import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.Misc.Token;

import fromzero.captains.CaptainDefs;
import fromzero.captains.Captains;

/** 1.14.0 (FZ-150): hires the frame captain the player is talking to. */
public class FZ_HireCaptain extends BaseCommandPlugin {

    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
            Map<String, MemoryAPI> memoryMap) {
        String id = FZ_CaptainOptions.captainOf(dialog);
        CaptainDefs.Def d = CaptainDefs.get().def(id);
        if (d == null) return false;
        String no = Captains.hire(id);
        if (no != null) {
            dialog.getTextPanel().addPara(no);
            return false;
        }
        Global.getSoundPlayer().playUISound("ui_upgrade_industry", 1f, 1f);
        String fee = Misc.getDGSCredits(d.hire);
        dialog.getTextPanel().addPara("You paid " + fee + ", and " + d.name() + " now works for you.", Misc.getTextColor(),
                Misc.getHighlightColor(), fee);
        dialog.getTextPanel().addPara("You can give " + d.name() + " a frame on the Frames page.");
        return true;
    }
}
