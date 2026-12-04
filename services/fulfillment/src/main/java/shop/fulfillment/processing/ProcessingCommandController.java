package shop.fulfillment.processing;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequiredArgsConstructor
class ProcessingCommandController {

    private final ProcessingService processings;

    @PostMapping(path = "/processing/{processingId}/positions/{productNumber}",
            consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
    ProcessingSnapshot scan(@PathVariable String processingId, @PathVariable String productNumber,
                            @RequestBody @Valid ScanPosition scan) {
        return processings.pick(processingId, productNumber, caller());
    }

    @PostMapping(path = "/processing/{processingId}/packing",
            consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
    ProcessingSnapshot pack(@PathVariable String processingId, @RequestBody @Valid PackPositions pack) {
        return processings.pack(processingId, pack.productNumbers(), caller());
    }

    @PostMapping(path = "/processing/{processingId}/readiness", produces = APPLICATION_JSON_VALUE)
    ProcessingSnapshot markReady(@PathVariable String processingId,
                                 @RequestBody(required = false) @Valid MarkOrderReady command) {
        return processings.markReady(processingId);
    }

    @PostMapping(path = "/processing/{processingId}/issues", consumes = APPLICATION_JSON_VALUE,
            produces = APPLICATION_JSON_VALUE)
    ProcessingSnapshot reportIssue(@PathVariable String processingId, @RequestBody @Valid ReportIssue issue,
                                   HttpServletResponse response) {
        response.setStatus(HttpStatus.CREATED.value());
        return processings.reportIssue(processingId, issue, caller());
    }

    @PostMapping(path = "/processing/{processingId}/hold/resume", consumes = APPLICATION_JSON_VALUE,
            produces = APPLICATION_JSON_VALUE)
    ProcessingSnapshot resume(@PathVariable String processingId, @RequestBody @Valid ResumeHold hold) {
        return processings.resume(processingId, hold.closedIssueIds());
    }

    private static String caller() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
