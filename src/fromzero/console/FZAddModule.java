package fromzero.console;

import java.util.ArrayList;
import java.util.List;

import org.lazywizard.console.BaseCommand;
import org.lazywizard.console.Console;

import fromzero.State;
import fromzero.flotilla.Module;
import fromzero.flotilla.Modules;

/** Test command (FZ-51): adds built modules to Your modules. */
public class FZAddModule implements BaseCommand {

    @Override
    public CommandResult runCommand(String args, CommandContext context) {
        if (!context.isInCampaign()) {
            Console.showMessage("Campaign only.");
            return CommandResult.WRONG_CONTEXT;
        }
        if (Off.logistics()) return CommandResult.ERROR;
        String[] a = args.trim().toLowerCase(java.util.Locale.ROOT).split("\\s+");
        if (a.length == 0 || a[0].isEmpty()) {
            Console.showMessage("Modules: all, " + String.join(", ", Modules.get().types.keySet()));
            return CommandResult.BAD_SYNTAX;
        }
        List<Modules.Type> types = new ArrayList<>();
        if ("all".equals(a[0])) {
            types.addAll(Modules.get().allTypes());
        } else {
            Modules.Type t = Modules.get().type(a[0]);
            if (t == null) {
                Console.showMessage("Modules: all, " + String.join(", ", Modules.get().types.keySet()));
                return CommandResult.BAD_SYNTAX;
            }
            types.add(t);
        }
        int count = 1;
        if (a.length > 1) {
            try {
                count = Math.max(1, Math.min(50, Integer.parseInt(a[1])));
            } catch (NumberFormatException e) {
                return CommandResult.BAD_SYNTAX;
            }
        }
        int n = 0;
        for (Modules.Type t : types) {
            for (int i = 0; i < count; i++) {
                Module m = new Module();
                m.id = State.get().newId("module");
                m.type = t.id;
                State.get().stock().add(m);
                n++;
            }
        }
        Console.showMessage("Added " + n + " module(s) to Your modules.");
        return CommandResult.SUCCESS;
    }
}
