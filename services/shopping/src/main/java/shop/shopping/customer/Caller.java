package shop.shopping.customer;

import java.util.Objects;

public record Caller(CustomerId customerId, Channel channel) {

    public static final String CHANNEL_CLAIM = "channel";

    private static final String SMART = "smart";

    public Caller {
        Objects.requireNonNull(customerId, "customerId");
        Objects.requireNonNull(channel, "channel");
    }

    public static Caller of(String subject, String channelClaim) {
        return new Caller(new CustomerId(subject), SMART.equalsIgnoreCase(channelClaim) ? Channel.smart : Channel.standard);
    }
}
