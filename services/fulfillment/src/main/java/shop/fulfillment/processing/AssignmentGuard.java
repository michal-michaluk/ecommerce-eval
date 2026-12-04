package shop.fulfillment.processing;

import java.util.Objects;

import shop.fulfillment.kernel.ProcessingState;

record AssignmentGuard(ProcessingState orderState, String assignee, String requester) {

    sealed interface Verdict {

        record Grant() implements Verdict {
        }

        record NoOp() implements Verdict {
        }

        record Refuse(Reason reason) implements Verdict {
        }
    }

    enum Reason {
        ACTOR,
        ALREADY_ASSIGNED,
        PAST_PICKING,
        CLOSED
    }

    enum Rule {
        DT_07_1(new Verdict.Grant()),
        DT_07_2(new Verdict.Refuse(Reason.ACTOR)),
        DT_07_3(new Verdict.Refuse(Reason.ALREADY_ASSIGNED)),
        DT_07_4(new Verdict.NoOp()),
        DT_07_5(new Verdict.Refuse(Reason.PAST_PICKING)),
        DT_07_6(new Verdict.Refuse(Reason.CLOSED));

        private final Verdict verdict;

        Rule(Verdict verdict) {
            this.verdict = verdict;
        }

        Verdict verdict() {
            return verdict;
        }

        boolean appliesTo(ProcessingState state, String assignee, String requester) {
            return switch (this) {
                case DT_07_1 -> state == ProcessingState.PENDING && requester != null;
                case DT_07_2 -> state == ProcessingState.PENDING;
                case DT_07_3 -> holdsAPosition(state) && assignee != null
                        && !Objects.equals(assignee, requester);
                case DT_07_4 -> holdsAPosition(state) && assignee != null
                        && Objects.equals(assignee, requester);
                case DT_07_5 -> state == ProcessingState.READY_FOR_DELIVERY;
                case DT_07_6 -> state == ProcessingState.DELIVERED;
            };
        }

        private static boolean holdsAPosition(ProcessingState state) {
            return switch (state) {
                case ASSIGNED, PICKING, PACKED, ON_HOLD -> true;
                default -> false;
            };
        }
    }

    static Verdict decide(ProcessingState orderState, String assignee, String requester) {
        return new AssignmentGuard(orderState, assignee, requester).decide();
    }

    Verdict decide() {
        Verdict verdict = Rule.DT_07_6.verdict();
        for (Rule rule : Rule.values()) {
            if (rule.appliesTo(orderState, assignee, requester)) {
                verdict = rule.verdict();
                break;
            }
        }
        return verdict;
    }
}
