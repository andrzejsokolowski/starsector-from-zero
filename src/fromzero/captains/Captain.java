package fromzero.captains;

import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.characters.PersonAPI;

/** 0.11.0 (FZ-28): a frame captain, for hire or hired. In the save: keep field names. */
public class Captain {

    public String id;
    public PersonAPI person;
    /** Grade indexes into captains.json grades (0 is F). */
    public int piloting;
    public int operations;
    public int charisma;
    public List<String> traits;
    /** The frame they command, or null. */
    public String frameId;

    public List<String> traits() {
        if (traits == null) traits = new ArrayList<>();
        return traits;
    }

    public int skill(String id) {
        if (CaptainDefs.PILOTING.equals(id)) return piloting;
        if (CaptainDefs.OPERATIONS.equals(id)) return operations;
        if (CaptainDefs.CHARISMA.equals(id)) return charisma;
        return 0;
    }

    public String name() {
        return person == null || person.getName() == null ? "Captain" : person.getNameString();
    }
}
