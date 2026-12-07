package br.com.aurora.labs.restclient;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** When the tow arrives at a car, as the Aurora tells it. */
@RestController
class ArrivalController {

    private final TowClient tow;

    ArrivalController(TowClient tow) {
        this.tow = tow;
    }

    record Arrival(String plate, long minutes) {}

    @GetMapping("/tow/arrival/{plate}")
    Arrival arrival(@PathVariable String plate) {
        return new Arrival(plate, tow.arrivalOf(plate).toMinutes());
    }

    /** RFC 9457: the status, a title that does not change, and the detail of this case. */
    @ExceptionHandler(PlateUnknown.class)
    ProblemDetail plateUnknown(PlateUnknown unknown) {
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, String.valueOf(unknown.getMessage()));
        problem.setTitle("Plate unknown to the tow partner");
        return problem;
    }
}
