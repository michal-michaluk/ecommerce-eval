package shop.shopping.handover;

import java.util.List;
import java.util.Objects;

public record HandoverDraft(List<Handover.Line> selection, LastHandover identity, boolean repeated) {

    public HandoverDraft {
        selection = List.copyOf(selection);
        Objects.requireNonNull(identity, "identity");
    }
}
