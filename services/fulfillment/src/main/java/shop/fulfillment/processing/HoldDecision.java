package shop.fulfillment.processing;

import shop.fulfillment.kernel.ProcessingState;

record HoldDecision(Command command, ProcessingState orderState, int openIssues) {

    enum Command {
        REPORT_ISSUE,
        RESUME_HOLD
    }

    sealed interface Verdict {

        record Grant() implements Verdict {
        }

        record NoOp() implements Verdict {
        }

        record Refuse(Reason reason) implements Verdict {
        }
    }

    enum Reason {
        NOT_STARTED,
        PAST_HANDOVER,
        ISSUES_REMAIN
    }

    enum Rule {
        H1(new Verdict.Grant()),
        H2(new Verdict.NoOp()),
        H3(new Verdict.Refuse(Reason.NOT_STARTED)),
        H4(new Verdict.Refuse(Reason.PAST_HANDOVER)),
        H5(new Verdict.Grant()),
        H6(new Verdict.Refuse(Reason.ISSUES_REMAIN)),
        H7(new Verdict.NoOp());

        private final Verdict verdict;

        Rule(Verdict verdict) {
            this.verdict = verdict;
        }

        Verdict verdict() {
            return verdict;
        }

        boolean appliesTo(Command command, ProcessingState state, int openIssues) {
            return switch (this) {
                case H1 -> firstIssue(command, state);
                case H2 -> furtherIssue(command, state, openIssues);
                case H3 -> issueBeforePicking(command, state);
                case H4 -> afterHandover(command, state);
                case H5 -> resumeWithNothingOpen(command, state, openIssues);
                case H6 -> resumeWithIssuesOpen(command, state);
                case H7 -> true;
            };
        }

        private static boolean firstIssue(Command command, ProcessingState state) {
            return command == Command.REPORT_ISSUE
                    && (state == ProcessingState.PICKING || state == ProcessingState.PACKED);
        }

        private static boolean furtherIssue(Command command, ProcessingState state, int openIssues) {
            return command == Command.REPORT_ISSUE
                    && state == ProcessingState.ON_HOLD && openIssues >= 1;
        }

        private static boolean issueBeforePicking(Command command, ProcessingState state) {
            return command == Command.REPORT_ISSUE
                    && (state == ProcessingState.PENDING || state == ProcessingState.ASSIGNED);
        }

        private static boolean afterHandover(Command command, ProcessingState state) {
            return command == Command.REPORT_ISSUE
                    && (state == ProcessingState.READY_FOR_DELIVERY || state == ProcessingState.DELIVERED);
        }

        private static boolean resumeWithNothingOpen(Command command, ProcessingState state, int openIssues) {
            return resumeWithIssuesOpen(command, state) && openIssues == 0;
        }

        private static boolean resumeWithIssuesOpen(Command command, ProcessingState state) {
            return command == Command.RESUME_HOLD && state == ProcessingState.ON_HOLD;
        }
    }

    static Verdict decide(Command command, ProcessingState orderState, int openIssues) {
        return new HoldDecision(command, orderState, openIssues).decide();
    }

    Verdict decide() {
        Verdict verdict = Rule.H7.verdict();
        for (Rule rule : Rule.values()) {
            if (rule.appliesTo(command, orderState, openIssues)) {
                verdict = rule.verdict();
                break;
            }
        }
        return verdict;
    }
}
