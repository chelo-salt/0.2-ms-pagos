package cl.municipalidad.pagos.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {


    private final String gatewayUrl;
    private final String reservasUrl;
    private final String reservasSecret;

    public RestClientConfig(
            @Value("${PAGOS_GATEWAY_URL:http://localhost:8080}") String gatewayUrl,
            @Value("${PAGOS_RESERVAS_URL:http://localhost:8084}") String reservasUrl,
            @Value("${PAGOS_RESERVAS_SECRET:}") String reservasSecret) {
        this.gatewayUrl = gatewayUrl;
        this.reservasUrl = reservasUrl;
        this.reservasSecret = reservasSecret;
    }

    @Bean(name = "restClientCancha")
    public RestClient restClientCancha() {
        return RestClient.builder()
                .baseUrl(gatewayUrl)
                .requestInterceptor(new JwtInterceptor())
                .build();
    }

    @Bean(name = "restClientReservas")
    public RestClient restClientReservas() {
        return RestClient.builder()
                .baseUrl(reservasUrl)
                .requestInterceptor(new JwtInterceptor())
                .defaultHeader("X-Pagos-Reservas-Secret", reservasSecret)
                .build();
    }
}
