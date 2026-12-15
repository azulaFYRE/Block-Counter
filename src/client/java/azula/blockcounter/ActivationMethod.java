package azula.blockcounter;

public enum ActivationMethod {
    MOUSE("text.autoconfig.blockcounter.mouse"),
    STANDING("text.autoconfig.blockcounter.standing");

    private final String name;

    ActivationMethod(String name) {
        this.name = name;
    }

    @Override
    public String toString() {
        return name;
    }
}
