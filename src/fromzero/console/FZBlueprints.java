package fromzero.console;

import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

import fromzero.State;
import fromzero.flotilla.Modules;
import fromzero.frames.Catalog;
import fromzero.yard.Yards;

/** Test command (FZ-51): learns every module and frame blueprint. */
public class FZBlueprints implements BaseCommand {

    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("This command only works in the campaign.");
            return CommandResult.WRONG_CONTEXT;
        }
        if (Off.logistics()) return CommandResult.ERROR;
        int n = 0;
        for (Modules.Type t : Modules.get().allTypes()) {
            if (!State.get().blueprints().contains(t.id)) {
                State.get().blueprints().add(t.id);
                n++;
            }
        }
        for (Catalog.Model m : Catalog.get().allModels()) if (Yards.learn(m.id)) n++;
        Console.showMessage("Learned " + n + " blueprint(s).");
        return CommandResult.SUCCESS;
    }
}
