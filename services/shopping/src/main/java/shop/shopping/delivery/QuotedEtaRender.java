package shop.shopping.delivery;

import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

import shop.shopping.money.Money;

public record QuotedEtaRender(DeliveryRates rates) {

    private static final String JUTRO = "jutro";

    private static final String POJUTRZE = "pojutrze";

    private static final String CUT_OFF = "kup do %02d:%02d";

    private static final String SMART = "SMART";

    public QuotedEtaRender {
        Objects.requireNonNull(rates, "rates");
    }

    public QuotedEta render(EstimateAnswer answer, Money cost, LocalTime cutoff, String occasion) {
        return answer == null || answer.etaDate() == null
                ? anAbsentLine(answer)
                : aShownLine(answer, chargedOf(cost), cutoff, occasion);
    }

    private static QuotedEta anAbsentLine(EstimateAnswer answer) {
        return new QuotedEta(null, null, null, null, null, null, answer == null ? null : answer.reason(), false);
    }

    private QuotedEta aShownLine(EstimateAnswer answer, QuotedEta.Cost cost, LocalTime cutoff, String occasion) {
        return new QuotedEta(answer.etaDate(), relativeOf(answer), occasion, cutoffOf(cutoff), cost, freeWhenOf(cost), null, true);
    }

    private static QuotedEta.Cost chargedOf(Money cost) {
        return cost == null ? null : new QuotedEta.Cost(cost.toMinor(), cost.currency());
    }

    private static String relativeOf(EstimateAnswer answer) {
        if (answer.dispatchDay() == null) {
            return null;
        }
        return switch ((int) ChronoUnit.DAYS.between(answer.dispatchDay(), answer.etaDate())) {
            case 1 -> JUTRO;
            case 2 -> POJUTRZE;
            default -> null;
        };
    }

    private static String cutoffOf(LocalTime cutoff) {
        return cutoff == null ? null : CUT_OFF.formatted(cutoff.getHour(), cutoff.getMinute());
    }

    private String freeWhenOf(QuotedEta.Cost cost) {
        return cost != null && cost.isFree() && rates.freeWhenSmart() ? SMART : null;
    }
}
