package shop.fulfillment.processing;

final class ProveBinary {

    private static final String PROPERTY = "fulfillment.prove.binary";
    private static final String ENVIRONMENT = "PROVE_BIN";
    private static final String ON_PATH = "prove";

    private ProveBinary() {
    }

    record Resolved(String command, String origin) {
    }

    static Resolved resolve() {
        String configured = System.getProperty(PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return new Resolved(configured, "-D" + PROPERTY);
        }
        String fromEnvironment = System.getenv(ENVIRONMENT);
        if (fromEnvironment != null && !fromEnvironment.isBlank()) {
            return new Resolved(fromEnvironment, "$" + ENVIRONMENT);
        }
        return new Resolved(ON_PATH, "PATH");
    }
}
