package tn.campusride.gateway.route;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Reponse de secours quand un service est arrete, trop lent, ou que son disjoncteur est ouvert. */
@RestController
public class FallbackController {
    @RequestMapping("/fallback/{service}")
    public ResponseEntity<Map<String, Object>> fallback(@PathVariable("service") String service) {
        var body = new LinkedHashMap<String, Object>();
        body.put("status", 503);
        body.put("error", "Service Unavailable");
        body.put("message", service + " est momentanement indisponible. Reessayez dans quelques instants.");
        body.put("timestamp", Instant.now().toString());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).header("X-Fallback", service).body(body);
    }
}
