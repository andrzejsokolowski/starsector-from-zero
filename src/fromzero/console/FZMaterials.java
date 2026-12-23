package fromzero.console;

import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;

/** Test command (FZ-51): the goods modules and frames are built from, in your cargo. */
public class FZMaterials implements BaseCommand {

    private static final String[] GOODS = {"metals", "rare_metals", "heavy_machinery", "supplies", "domestic_goods"};

    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("This command only works in the campaign.");
            return CommandResult.WRONG_CONTEXT;
        }
        if (Off.logistics()) return CommandResult.ERROR;
        int amount = 1000;
        if (!args.trim().isEmpty()) {
            try {
                amount = Math.max(1, Integer.parseInt(args.trim()));
            } catch (NumberFormatException e) {
                return CommandResult.BAD_SYNTAX;
            }
        }
        CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
        for (String id : GOODS) cargo.addCommodity(id, amount);
        Console.showMessage("Added " + amount + " each of " + String.join(", ", GOODS) + ".");
        return CommandResult.SUCCESS;
    }
}
