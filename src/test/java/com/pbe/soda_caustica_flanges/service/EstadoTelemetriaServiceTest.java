package com.pbe.soda_caustica_flanges.service;
import com.pbe.soda_caustica_flanges.model.*;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;
class EstadoTelemetriaServiceTest {
    @Test void comunicaSomenteComAmostraRecente(){
        Sensor s=new Sensor();s.setStatus(StatusSensor.INSTALADO);
        LocalDateTime t=LocalDateTime.now();
        assertEquals("AGUARDANDO_DADOS",EstadoTelemetriaService.comunicacao(s,t));
        s.registrarAmostraBancada(74,t);
        assertEquals("CONECTADO",EstadoTelemetriaService.comunicacao(s,t.plusSeconds(60)));
        assertEquals("SEM_COMUNICACAO",EstadoTelemetriaService.comunicacao(s,t.plusSeconds(61)));
        s.registrarAmostraBancada(76,t.plusSeconds(62));
        assertEquals("CONECTADO",EstadoTelemetriaService.comunicacao(s,t.plusSeconds(62)));
    }
    @Test void faixasDidaticasComHisterese(){
        assertEquals("NAO_CONFIGURADO",EstadoTelemetriaService.faixa(null,null,null,74));
        assertEquals("ATENCAO",EstadoTelemetriaService.faixa(null,350,650,350));
        assertEquals("ATENCAO",EstadoTelemetriaService.faixa("ATENCAO",350,650,340));
        assertEquals("ABAIXO_DO_LIMITE",EstadoTelemetriaService.faixa("ATENCAO",350,650,329));
        assertEquals("ELEVADA",EstadoTelemetriaService.faixa("ELEVADA",350,650,631));
    }
}
