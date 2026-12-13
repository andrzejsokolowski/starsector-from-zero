package fromzero.console;

import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

import fromzero.State;
import fromzero.flotilla.Workshop;

/** Test command (FZ-51): embarks crew units for free, beyond the room aboard if needed. */
public class FZEmbark implements BaseCommand {

    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("Campaign only.");
            return CommandResult.WRONG_CONTEXT;
        }
        int n;
        try {
            n = Integer.parseInt(args.trim());
        } catch (NumberFormatException e) {
            return CommandResult.BAD_SYNTAX;
        }
        State.get().setEmbarked(State.get().getEmbarked() + n);
        Workshop.refreshFleet();
        Console.showMessage("Embarked crew: " + State.get().getEmbarked() + ".");
        return CommandResult.SUCCESS;
    }
}
