package com.pbe.soda_caustica_flanges.config;
import com.pbe.soda_caustica_flanges.service.EstadoTelemetriaService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name="app.telemetria.http.enabled",havingValue="true")
public class TelemetriaAgendamento {
    private final EstadoTelemetriaService estados;
    public TelemetriaAgendamento(EstadoTelemetriaService estados){this.estados=estados;}
    @org.springframework.context.annotation.Bean
    org.springframework.boot.ApplicationRunner inicializarFaixasAdc(){
        return args -> estados.inicializarPadroes();
    }
    @Scheduled(fixedDelay=5000,initialDelay=5000)
    public void verificar(){estados.verificarPerdas();}
}
