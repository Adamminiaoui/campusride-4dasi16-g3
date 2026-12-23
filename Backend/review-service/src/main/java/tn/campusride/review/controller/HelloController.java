package tn.campusride.review.controller;

import java.net.InetAddress;
import java.net.UnknownHostException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Montre quelle instance repond (test du load balancing). */
@RestController
public class HelloController {
    private final String port;
    public HelloController(@Value("${server.port}") String port) { this.port = port; }

    @GetMapping("/api/reviews/hello")
    public String hello() throws UnknownHostException {
        return "Review Service OK - " + InetAddress.getLocalHost().getHostName() + ":" + port;
    }
}
