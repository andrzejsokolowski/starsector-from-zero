package com.fs.starfarer.api.impl.campaign.rulecmd;

import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.Misc.Token;

import fromzero.yard.Foremen;

/** 0.6.0 (FZ-54): hires the foreman the player is talking to. */
public class FZ_HireForeman extends BaseCommandPlugin {

    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
            Map<String, MemoryAPI> memoryMap) {
        String id = FZ_ForemanOptions.foremanOf(dialog);
        Foremen.Def d = Foremen.def(id);
        if (d == null) return false;
        String no = Foremen.hire(id);
        if (no != null) {
            dialog.getTextPanel().addPara(no);
            return false;
        }
        Global.getSoundPlayer().playUISound("ui_upgrade_industry", 1f, 1f);
        String fee = Misc.getDGSCredits(d.hire);
        dialog.getTextPanel().addPara("You paid " + fee + ", and " + d.name() + " now works for you.", Misc.getTextColor(),
                Misc.getHighlightColor(), fee);
        return true;
    }
}
