package fromzero.flotilla;

/** A module built into a frame. In the save: keep field names. */
public class Module {

    public String id;
    /** Module type id in modules.json. */
    public String type;
    /** Embarked crew units working in it. */
    public int assigned;

    public Modules.Type type() {
        return Modules.get().type(type);
    }
}
