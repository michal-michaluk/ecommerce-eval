package shop.fulfillment.processing;

/**
 * The {@code prove} binary the readiness specification is read with, and the text every failure names.
 *
 * <p>{@code prove} on {@code PATH} is the expectation: it is this service's dependency the way {@code hurl}, {@code mvn} and
 * {@code npm} are. Two overrides exist for a host that installs it elsewhere — {@code -Dfulfillment.prove.binary=…}, which
 * {@code -Pprove=…} sets, and {@code PROVE_BIN}, the variable this workspace's own suites already use.
 *
 * <p>A binary that does not run is a failure here, never a skipped test: a specification that stopped being read is a gate
 * that stopped gating.
 */
final class ProveBinary {

    private static final String PROPERTY = "fulfillment.prove.binary";
    private static final String ENVIRONMENT = "PROVE_BIN";
    private static final String ON_PATH = "prove";

    private ProveBinary() {
    }

    /** The binary to spawn, and the text every failure names. */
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
