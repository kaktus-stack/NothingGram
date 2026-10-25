package app.exteraless.plugins;

public class HookResult {
    public static final HookResult DEFAULT = new HookResult(false, null);

    public boolean blocked;
    public Object modifiedResult;

    public HookResult() {
        this(false, null);
    }

    public HookResult(boolean blocked, Object modifiedResult) {
        this.blocked = blocked;
        this.modifiedResult = modifiedResult;
    }

    public boolean isCancel() {
        return blocked;
    }

    @SuppressWarnings("unchecked")
    public <T> T replacement(Class<T> clazz) {
        if (clazz != null && clazz.isInstance(modifiedResult)) {
            return (T) modifiedResult;
        }
        return null;
    }
}
