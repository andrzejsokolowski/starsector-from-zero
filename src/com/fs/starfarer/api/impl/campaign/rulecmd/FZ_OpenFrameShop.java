package com.fs.starfarer.api.impl.campaign.rulecmd;

import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.util.Misc.Token;

import fromzero.shop.Merchants;
import fromzero.shop.Shop;
import fromzero.ui.FrameShop;

/** Opens the frame shop over the conversation with a frame merchant. */
public class FZ_OpenFrameShop extends BaseCommandPlugin {

    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
            Map<String, MemoryAPI> memoryMap) {
        MarketAPI market = null;
        PersonAPI p = dialog.getInteractionTarget() == null ? null : dialog.getInteractionTarget().getActivePerson();
        if (p != null) market = p.getMarket();
        if (market == null && dialog.getInteractionTarget() != null) market = dialog.getInteractionTarget().getMarket();
        Shop shop = Merchants.shopAt(market);
        if (shop == null) return false;
        FrameShop screen = new FrameShop(market, shop);
        dialog.showCustomVisualDialog(screen.width(), screen.height(), screen);
        return true;
    }
}
