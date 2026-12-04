package shop.fulfillment.processing;

import shop.fulfillment.kernel.CarrierPort;
import shop.fulfillment.kernel.ProcessingState;

record ReadyForDeliveryDecision(ProcessingState orderState, boolean positionsAllPacked, boolean parcelRegistered) {

    sealed interface Verdict {

        record Grant() implements Verdict {
        }

        record NoOp() implements Verdict {
        }

        record Refuse(Reason reason) implements Verdict {
        }
    }

    enum Reason {
        POSITIONS_OPEN("positionsOpen"),
        NOT_PACKED("notPacked"),
        ON_HOLD("onHold"),
        PAST_HANDOVER("pastHandover"),
        NO_PARCEL("noParcel");

        private final String wireName;

        Reason(String wireName) {
            this.wireName = wireName;
        }

        String wireName() {
            return wireName;
        }
    }

    enum Rule {
        DT_08_7(new Verdict.Refuse(Reason.NO_PARCEL)),
        DT_08_4(new Verdict.Refuse(Reason.ON_HOLD)),
        DT_08_3(new Verdict.Refuse(Reason.NOT_PACKED)),
        DT_08_2(new Verdict.Refuse(Reason.POSITIONS_OPEN)),
        DT_08_1(new Verdict.Grant()),
        DT_08_5(new Verdict.NoOp()),
        DT_08_6(new Verdict.Refuse(Reason.PAST_HANDOVER));

        private final Verdict verdict;

        Rule(Verdict verdict) {
            this.verdict = verdict;
        }

        Verdict verdict() {
            return verdict;
        }

        boolean appliesTo(ProcessingState state, boolean positionsAllPacked, boolean parcelRegistered) {
            return switch (this) {
                case DT_08_7 -> !parcelRegistered;
                case DT_08_4 -> state == ProcessingState.ON_HOLD;
                case DT_08_3 -> state == ProcessingState.PENDING
                        || state == ProcessingState.ASSIGNED
                        || state == ProcessingState.PICKING;
                case DT_08_2 -> state == ProcessingState.PACKED && !positionsAllPacked;
                case DT_08_1 -> state == ProcessingState.PACKED;
                case DT_08_5 -> state == ProcessingState.READY_FOR_DELIVERY;
                case DT_08_6 -> state == ProcessingState.DELIVERED;
            };
        }
    }

    static Verdict decide(ProcessingState orderState, boolean positionsAllPacked, boolean parcelRegistered) {
        return new ReadyForDeliveryDecision(orderState, positionsAllPacked, parcelRegistered).decide();
    }

    Verdict decide() {
        Verdict verdict = Rule.DT_08_6.verdict();
        for (Rule rule : Rule.values()) {
            if (rule.appliesTo(orderState, positionsAllPacked, parcelRegistered)) {
                verdict = rule.verdict();
                break;
            }
        }
        return verdict;
    }
}
