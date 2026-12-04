package shop.fulfillment.processing;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class PickListController {

    private final PickListProjection pickLists;

    @GetMapping(path = "/processing/{processingId}/pick-list", produces = APPLICATION_JSON_VALUE)
    PickList pickList(@PathVariable String processingId) {
        return pickLists.findPickList(processingId);
    }
}
