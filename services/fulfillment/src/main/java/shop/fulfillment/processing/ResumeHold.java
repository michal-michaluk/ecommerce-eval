package shop.fulfillment.processing;

import jakarta.validation.constraints.NotNull;

import java.util.List;

record ResumeHold(@NotNull List<String> closedIssueIds) {

    ResumeHold {
        closedIssueIds = closedIssueIds == null ? null : List.copyOf(closedIssueIds);
    }
}
