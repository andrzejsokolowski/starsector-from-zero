package com.fs.starfarer.api.impl.campaign.rulecmd;

import java.awt.Color;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.Misc.Token;

import fromzero.captains.CaptainDefs;
import fromzero.captains.Captains;

/**
 * 1.14.0 (FZ-150): adds "Hire" to a frame captain's conversation, greyed out when the player cannot pay. Its tooltip has both
 * of the captain's effects.
 */
public class FZ_CaptainOptions extends BaseCommandPlugin {

    public static final String OPTION = "fz_hire_captain";

    @Override
    public boolean doesCommandAddOptions() {
        return true;
    }

    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
            Map<String, MemoryAPI> memoryMap) {
        String id = captainOf(dialog);
        CaptainDefs.Def d = CaptainDefs.get().def(id);
        if (d == null || Captains.isHired(id)) return false;
        Color h = Misc.getHighlightColor();
        dialog.getTextPanel().addPara("%s " + d.pilot().replace("%", "%%"), h, CaptainDefs.PILOT);
        dialog.getTextPanel().addPara("%s " + d.fleet().replace("%", "%%"), h, CaptainDefs.FLEET);
        if (!d.note.isEmpty()) dialog.getTextPanel().addPara(d.note.replace("%", "%%"));
        dialog.getOptionPanel().addOption("Hire " + d.name() + " for " + Misc.getDGSCredits(d.hire), OPTION);
        boolean poor = Global.getSector().getPlayerFleet().getCargo().getCredits().get() < d.hire;
        // 1.16.0 (FZ-156): the Sephira Conclave only lends its captains to friends.
        String needs = Captains.needs(d);
        String no = needs != null ? needs : "You don't have enough credits.";
        if (needs != null) {
            dialog.getTextPanel().addPara(needs, Misc.getNegativeHighlightColor());
            poor = true;
        }
        dialog.getOptionPanel().setTooltip(OPTION, d.text() + (poor ? "\n\n" + no : ""));
        dialog.getOptionPanel().setTooltipHighlights(OPTION, CaptainDefs.PILOT, CaptainDefs.FLEET, no);
        dialog.getOptionPanel().setTooltipHighlightColors(OPTION, h, h, Misc.getNegativeHighlightColor());
        if (poor) dialog.getOptionPanel().setEnabled(OPTION, false);
        return true;
    }

    /** The captain the player is talking to, or null. */
    public static String captainOf(InteractionDialogAPI dialog) {
        if (dialog == null || dialog.getInteractionTarget() == null) return null;
        PersonAPI p = dialog.getInteractionTarget().getActivePerson();
        if (p == null) return null;
        Object id = p.getMemoryWithoutUpdate().get(Captains.FLAG);
        return id == null ? null : String.valueOf(id);
    }
}
