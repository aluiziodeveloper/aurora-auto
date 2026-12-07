package br.com.aurora.partnergateway;

import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.stripPrefix;
import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * One route for each accredited partner, from aurora.partners: /<partner>/** goes to its url, with the accreditation
 * before. A partner with no entry has no route: 404.
 */
@Configuration(proxyBeanMethods = false)
class PartnerRoutes {

    /** An accredited partner: where it is, and the tools the Aurora calls. */
    record Partner(URI url, List<String> tools) {}

    @Bean
    RouterFunction<ServerResponse> partners(Environment environment) {
        Map<String, Partner> partners = Binder.get(environment)
                .bind("aurora.partners", Bindable.mapOf(String.class, Partner.class))
                .orElseThrow(() -> new IllegalStateException("No partner in aurora.partners"));
        RouterFunctions.Builder routes = RouterFunctions.route();
        partners.forEach((name, partner) -> routes.add(route(name)
                .POST("/" + name + "/**", http())
                .before(stripPrefix(1))
                .before(uri(partner.url()))
                .filter(new Accreditation(name, partner.tools()))
                .build()));
        return routes.build();
    }
}
