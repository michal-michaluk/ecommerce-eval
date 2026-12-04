package shop.fulfillment.kernel;

import java.time.LocalDate;
import java.util.List;

public record IssueNote(String documentNumber, LocalDate date, List<PickedItem> lines) {

    public IssueNote {
        if (documentNumber == null || documentNumber.isBlank()) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "documentNumber");
        }
        if (lines == null || lines.isEmpty()) {
            throw new FulfillmentException(FulfillmentException.Error.COMMAND_VALUE_MISSING, "lines");
        }
        lines = List.copyOf(lines);
    }
}
