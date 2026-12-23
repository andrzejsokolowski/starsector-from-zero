package fromzero.console;

import java.util.ArrayList;

import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

import fromzero.State;
import fromzero.frames.Frame;
import fromzero.yard.Job;
import fromzero.yard.Yards;

/** Test command (FZ-51): finishes every frame order, with its colony's bonus. */
public class FZFinishOrders implements BaseCommand {

    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("This command only works in the campaign.");
            return CommandResult.WRONG_CONTEXT;
        }
        if (Off.logistics()) return CommandResult.ERROR;
        int n = 0;
        for (Job j : new ArrayList<>(State.get().jobs())) {
            if (!j.isOrder()) continue;
            State.get().jobs().remove(j);
            Frame f = Yards.finish(j);
            if (f != null) n++;
        }
        Console.showMessage("Finished " + n + " frame order(s).");
        return CommandResult.SUCCESS;
    }
}
