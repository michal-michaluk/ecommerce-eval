package shop.fulfillment.kernel;

public class ExceptionFixture {

    private ExceptionFixture() {
    }

    public static FulfillmentException refusedWithCause(FulfillmentException.Error error, Throwable cause,
                                                        Object... details) {
        return new FulfillmentException(error, cause, details);
    }
}
