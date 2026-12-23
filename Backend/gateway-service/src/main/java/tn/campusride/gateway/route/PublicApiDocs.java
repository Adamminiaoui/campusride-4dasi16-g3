package tn.campusride.gateway.route;

import java.util.List;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Adapte la documentation de chaque service a l'usage par la Gateway : appels sur le port 8089 (et non l'adresse
 * Docker du service), bouton Authorize pour le jeton, chemins non routes (/internal...) retires.
 */
final class PublicApiDocs {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private PublicApiDocs() {}

    static String adapt(String body) {
        try {
            if (!(JSON.readTree(body) instanceof ObjectNode docs) || !(docs.get("paths") instanceof ObjectNode paths)) return body;
            docs.putArray("servers").addObject().put("url", "/");
            paths.remove(List.copyOf(paths.propertyNames()).stream().filter(p -> !p.startsWith("/api/") && !p.startsWith("/dev/bookings")).toList());
            docs.withObject("/components/securitySchemes/bearerAuth")
                    .put("type", "http").put("scheme", "bearer").put("bearerFormat", "JWT");
            docs.putArray("security").addObject().putArray("bearerAuth");
            return JSON.writeValueAsString(docs);
        } catch (JacksonException ex) {
            return body;
        }
    }
}
