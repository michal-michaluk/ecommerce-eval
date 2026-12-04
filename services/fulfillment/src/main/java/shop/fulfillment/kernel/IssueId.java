package shop.fulfillment.kernel;

import java.util.regex.Pattern;

public record IssueId(String value) {

    private static final Pattern FORMAT = Pattern.compile("ISS-\\d{4}-\\d{4}");

    public IssueId {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new FulfillmentException(FulfillmentException.Error.ISSUE_ID_MALFORMED, value);
        }
    }
}
