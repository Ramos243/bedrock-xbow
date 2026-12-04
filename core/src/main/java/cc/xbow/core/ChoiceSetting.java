package cc.xbow.core;

public final class ChoiceSetting extends Setting {
    public final String[] options;
    private int index;
    public ChoiceSetting(String name, String def, String... options) {
        super(name); this.options = options;
        for (int i = 0; i < options.length; i++) if (options[i].equals(def)) index = i;
    }
    public String get() { return options[index]; }
    public boolean is(String s) { return options[index].equals(s); }
    public void next() { index = (index + 1) % options.length; }
}
