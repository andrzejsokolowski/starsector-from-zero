package fromzero.flotilla;

/**
 * A built module: on a frame (in its {@code modules}) or in Your modules ({@code State.stock}). In the save: keep field
 * names.
 */
public class Module {

    public String id;
    /** Module type id in modules.json. */
    public String type;
    /** Embarked crew units working in it. Always 0 in the stock. */
    public int assigned;
    /** 0.4.0: where it sits on its frame: the bay, the top left cell of its turned shape, and turns of 90 degrees. */
    public int bay;
    public int x;
    public int y;
    public int rot;
    /** 0.12.0 (FZ-67): the AI core in it (commodity id), or null. Labs and production modules only. */
    public String core;
    /** 0.24.0 (FZ-100, Grown modules): whole months on its current frame (0 in the stock; moving it starts over). */
    public int months;

    public Modules.Type type() {
        return Modules.get().type(type);
    }

    /** The cells it covers in its bay. */
    public int[][] cells() {
        Modules.Type t = type();
        if (t == null) return new int[0][];
        int[][] c = t.cells(rot);
        for (int[] p : c) {
            p[0] += x;
            p[1] += y;
        }
        return c;
    }
}
