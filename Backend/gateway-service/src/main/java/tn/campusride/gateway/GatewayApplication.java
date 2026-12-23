package tn.campusride.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients;
import tn.campusride.gateway.lb.RandomLbConfig;

/** Random pour ces quatre services ; Round Robin (defaut de Spring) pour Vehicle, Ride et Review. */
@SpringBootApplication
@LoadBalancerClients({
        @LoadBalancerClient(name = "user-service", configuration = RandomLbConfig.class),
        @LoadBalancerClient(name = "booking-service", configuration = RandomLbConfig.class),
        @LoadBalancerClient(name = "payment-service", configuration = RandomLbConfig.class),
        @LoadBalancerClient(name = "recommendation-service", configuration = RandomLbConfig.class)
})
public class GatewayApplication {
    public static void main(String[] args) { SpringApplication.run(GatewayApplication.class, args); }
}
