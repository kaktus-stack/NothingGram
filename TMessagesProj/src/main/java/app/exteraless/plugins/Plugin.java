package app.exteraless.plugins;

public class Plugin {
    public String id;
    public String name;
    public boolean enabled;

    public Plugin() {}

    public Plugin(String id, String name) {
        this.id = id;
        this.name = name;
        this.enabled = true;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getId() {
        return id;
    }
}
