package com.fs.starfarer.api.impl.campaign.rulecmd;

import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.Misc.Token;

import fromzero.yard.Foremen;

/** 0.6.0 (FZ-54): adds "Hire" to a foreman's conversation, greyed out when the player cannot pay. */
public class FZ_ForemanOptions extends BaseCommandPlugin {

    public static final String OPTION = "fz_hire_foreman";

    @Override
    public boolean doesCommandAddOptions() {
        return true;
    }

    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
            Map<String, MemoryAPI> memoryMap) {
        String id = foremanOf(dialog);
        Foremen.Def d = Foremen.def(id);
        if (d == null || Foremen.isHired(id)) return false;
        dialog.getOptionPanel().addOption("Hire " + d.name() + " for " + Misc.getDGSCredits(d.hire), OPTION);
        dialog.getOptionPanel().setTooltip(OPTION, d.perk + "\n" + d.fab.perk);
        if (Global.getSector().getPlayerFleet().getCargo().getCredits().get() < d.hire) {
            dialog.getOptionPanel().setEnabled(OPTION, false);
            dialog.getOptionPanel().setTooltip(OPTION, d.perk + "\n" + d.fab.perk + "\nYou don't have enough credits.");
        }
        return true;
    }

    /** The foreman the player is talking to, or null. */
    public static String foremanOf(InteractionDialogAPI dialog) {
        if (dialog == null || dialog.getInteractionTarget() == null) return null;
        PersonAPI p = dialog.getInteractionTarget().getActivePerson();
        if (p == null) return null;
        Object id = p.getMemoryWithoutUpdate().get(Foremen.FLAG);
        return id == null ? null : String.valueOf(id);
    }
}
