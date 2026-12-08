package shop.shopping.delivery;

public enum ConfigurationFault {

    DUPLICATE_LANE("the lane %s × %s × %s is configured twice, a lane is identified by that triple alone (RULE-1)"),

    ROW_WITHOUT_SOURCE("the transit row %s × %s × %s states source %s, every row states configuration (RULE-4)"),

    MIXED_VERSIONS("version %s and version %s are mixed into one answer, an estimate reads one version (RULE-5)");

    private final String template;

    ConfigurationFault(String template) {
        this.template = template;
    }

    IllegalArgumentException refusal(Object... details) {
        return new IllegalArgumentException(name() + ": " + template.formatted(details));
    }
}
