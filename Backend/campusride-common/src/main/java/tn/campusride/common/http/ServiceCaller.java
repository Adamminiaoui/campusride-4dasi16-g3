package tn.campusride.common.http;

import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tn.campusride.common.error.RemoteException;

/**
 * Appel synchrone d'un autre microservice par son nom Eureka (http://nom-du-service).
 * Timeouts, cle interne et jeton sont ajoutes par HttpClientAutoConfiguration.
 * 404, 409... du partenaire sont conserves ; panne, timeout, 5xx, cle refusee ou service absent d'Eureka donnent 503.
 */
public class ServiceCaller {
    private static final Logger log = LoggerFactory.getLogger(ServiceCaller.class);
    private final RestClient http;
    private final String service;

    public ServiceCaller(RestClient.Builder loadBalancedBuilder, String service) {
        this.http = loadBalancedBuilder.clone().baseUrl("http://" + service).build();
        this.service = service;
    }

    public <T> T get(Class<T> type, String uri, Object... vars) {
        return required(call(() -> http.get().uri(uri, vars).retrieve().body(type)));
    }

    public <T> T get(ParameterizedTypeReference<T> type, String uri, Object... vars) {
        return required(call(() -> http.get().uri(uri, vars).retrieve().body(type)));
    }

    public <T> T send(HttpMethod method, Object body, Class<T> type, String uri, Object... vars) {
        return call(() -> {
            var request = http.method(method).uri(uri, vars);
            if (body != null) request.contentType(MediaType.APPLICATION_JSON).body(body);
            return request.retrieve().body(type);
        });
    }

    private <T> T required(T body) {
        if (body == null) throw RemoteException.unavailable(service, null);
        return body;
    }

    private <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientResponseException ex) {
            int code = ex.getStatusCode().value();
            log.warn("{} a repondu {}", service, code);
            // 401/403 = probleme de configuration entre services, pas une erreur de l'utilisateur.
            if (code >= 500 || code == 401 || code == 403) throw RemoteException.unavailable(service, ex);
            throw new RemoteException(service, ex.getStatusCode(), service + " a refuse la demande (" + code + ")", ex);
        } catch (RestClientException | IllegalStateException ex) {
            // IllegalStateException : aucune instance dans Eureka.
            log.warn("{} injoignable : {}", service, ex.getMessage());
            throw RemoteException.unavailable(service, ex);
        }
    }
}
