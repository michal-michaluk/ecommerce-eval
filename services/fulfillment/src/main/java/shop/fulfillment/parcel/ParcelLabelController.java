package shop.fulfillment.parcel;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_PDF_VALUE;

@RestController
@RequiredArgsConstructor
class ParcelLabelController {

    private final ParcelLabelProjection labels;

    @GetMapping(path = "/processing/{processingId}/documents/label", produces = APPLICATION_PDF_VALUE)
    byte[] label(@PathVariable String processingId) {
        return labels.labelOf(processingId).bytes();
    }
}
