package fromzero.console;

import java.util.ArrayList;

import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

import fromzero.State;
import fromzero.flotilla.Build;
import fromzero.flotilla.Module;

/**
 * Test commands for Console Commands (0.5.0, FZ-51), an optional mod: only its console loads these classes. Finishes
 * every module build at once.
 */
public class FZFinishBuilds implements BaseCommand {

    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("This command only works in the campaign.");
            return CommandResult.WRONG_CONTEXT;
        }
        if (Off.logistics()) return CommandResult.ERROR;
        int n = 0;
        for (Build b : new ArrayList<>(State.get().builds())) {
            if (b.type() == null) continue;
            State.get().builds().remove(b);
            Module m = new Module();
            m.id = State.get().newId("module");
            m.type = b.type;
            State.get().stock().add(m);
            n++;
        }
        Console.showMessage("Finished " + n + " module(s); they are in Your modules.");
        return CommandResult.SUCCESS;
    }
}
