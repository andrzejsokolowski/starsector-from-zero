package fromzero.console;

import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

import fromzero.flotilla.Workshop;
import fromzero.frames.Catalog;
import fromzero.frames.Frames;

/** Test command (FZ-51): adds empty frames of a model. */
public class FZAddFrame implements BaseCommand {

    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("This command only works in the campaign.");
            return CommandResult.WRONG_CONTEXT;
        }
        if (Off.logistics()) return CommandResult.ERROR;
        String[] a = args.trim().toLowerCase(java.util.Locale.ROOT).split("\\s+");
        Catalog.Model m = a.length == 0 ? null : Catalog.get().model(a[0]);
        if (m == null) {
            Console.showMessage("Models: " + String.join(", ", Catalog.get().models.keySet()));
            return CommandResult.BAD_SYNTAX;
        }
        int count = 1;
        if (a.length > 1) {
            try {
                count = Math.max(1, Math.min(20, Integer.parseInt(a[1])));
            } catch (NumberFormatException e) {
                return CommandResult.BAD_SYNTAX;
            }
        }
        // 0.28.0 (FZ-106): there is only one of a unique frame, so it leaves its place in space.
        if (m.unique != null) {
            for (fromzero.frames.Frame f : Frames.owned()) {
                if (!m.id.equals(f.model)) continue;
                Console.showMessage("You already have the " + m.name + ".");
                return CommandResult.ERROR;
            }
            count = 1;
            fromzero.frames.Uniques.taken(m.id);
        }
        for (int i = 0; i < count; i++) Frames.add(m, null, 0f, null);
        // 0.18.7 (FZ-92): the new frames' weight and engines count in the burn and the Fleet page at once.
        Workshop.refreshFleet();
        Console.showMessage("Added " + count + " " + m.name + ".");
        return CommandResult.SUCCESS;
    }
}
