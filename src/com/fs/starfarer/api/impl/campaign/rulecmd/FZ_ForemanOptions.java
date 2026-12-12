package com.fs.starfarer.api.impl.campaign.rulecmd;

import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.Misc.Token;

import fromzero.State;
import fromzero.req.GamePlayer;
import fromzero.shop.Merchants;

/** Adds "Hire a frame-wright crew" to a foreman's conversation, greyed out when the player cannot pay. */
public class FZ_ForemanOptions extends BaseCommandPlugin {

    public static final String OPTION = "fz_hire_crew";

    @Override
    public boolean doesCommandAddOptions() {
        return true;
    }

    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
            Map<String, MemoryAPI> memoryMap) {
        float price = Merchants.nextCrewPrice();
        int have = State.get().getCrews();
        if (price < 0) return false;
        dialog.getOptionPanel().addOption("Hire a frame-wright crew for " + Misc.getDGSCredits(price), OPTION);
        String tip = "Frame-wright crews: " + have + " of " + Merchants.maxCrews() + ". Each crew works on one frame"
                + " order or improvement at a time.";
        dialog.getOptionPanel().setTooltip(OPTION, tip);
        if (GamePlayer.INSTANCE.credits() < price) {
            dialog.getOptionPanel().setEnabled(OPTION, false);
            dialog.getOptionPanel().setTooltip(OPTION, tip + " Not enough credits.");
        }
        return true;
    }
}
