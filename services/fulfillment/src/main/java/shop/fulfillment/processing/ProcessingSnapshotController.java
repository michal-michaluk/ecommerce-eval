package shop.fulfillment.processing;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class ProcessingSnapshotController {

    private final ProcessingSnapshotProjection processings;

    @GetMapping(path = "/processing/{processingId}", produces = APPLICATION_JSON_VALUE)
    ProcessingSnapshot processing(@PathVariable String processingId) {
        return processings.findProcessing(processingId);
    }
}
