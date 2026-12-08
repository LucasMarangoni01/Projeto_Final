package com.pbe.soda_caustica_flanges.service;
import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReconhecimentoAdcTest {
    @Test void reconheceSomenteAlertaPermitidoSemAlterarFaixaOuLeitura() throws Exception {
        var usuarios=mock(UsuarioRepository.class);
        var sensores=mock(SensorRepository.class);
        var flanges=mock(FlangeRepository.class);
        var amostras=mock(AmostraBancadaRepository.class);
        var eventos=mock(EventoTelemetriaRepository.class);
        var service=new PainelTelemetriaService(usuarios,sensores,flanges,amostras,eventos);
        Unidade u=new Unidade("Unidade A","Setor A",true);u.setId(1L);
        Unidade outra=new Unidade("Unidade B","Setor B",true);outra.setId(2L);
        Usuario autorizado=new Usuario("Operador","op@exemplo.com","hash",Role.USER,true,u);
        Usuario externo=new Usuario("Externo","externo@exemplo.com","hash",Role.USER,true,outra);
        when(usuarios.findByEmail(autorizado.getEmail())).thenReturn(Optional.of(autorizado));
        when(usuarios.findByEmail(externo.getEmail())).thenReturn(Optional.of(externo));
        Flange f=new Flange();f.setId(10L);f.setNomeFlange("FL-010");f.setUnidade(u);
        Sensor s=new Sensor();s.setId(20L);s.setCodigoIdentificacao("SENSOR-0020");s.setTipo(TipoSensor.DETECCAO_GAS);
        s.setStatus(StatusSensor.INSTALADO);s.setFlange(f);s.inicializarFaixasAdc();
        LocalDateTime agora=LocalDateTime.now();s.setTokenHardwareGeradoEm(agora.minusMinutes(1));
        s.registrarAmostraBancada(700,agora);s.setTelemetriaFaixa("ELEVADA");
        EventoTelemetria e=new EventoTelemetria(s,"FAIXA_ELEVADA",agora,700);
        var campo=EventoTelemetria.class.getDeclaredField("id");campo.setAccessible(true);campo.set(e,30L);
        when(flanges.findAtivasPorUnidade(1L)).thenReturn(List.of(f));
        when(flanges.findAtivasPorUnidade(2L)).thenReturn(List.of());
        when(sensores.findByFlange_IdIn(List.of(10L))).thenReturn(List.of(s));
        when(eventos.findTop20BySensor_IdAndOcorridoEmGreaterThanEqualOrderByIdDesc(eq(20L),any())).thenReturn(List.of(e));
        when(eventos.findParaReconhecer(30L)).thenReturn(Optional.of(e));
        assertThrows(ResponseStatusException.class,()->service.reconhecer(externo.getEmail(),30L));
        assertNull(e.getReconhecidoEm());
        service.reconhecer(autorizado.getEmail(),30L);
        assertNotNull(e.getReconhecidoEm());assertEquals("ELEVADA",s.getTelemetriaFaixa());
        assertEquals(700,s.getUltimoValorBruto());assertEquals(agora,s.getUltimaAmostraBancadaEm());
        var ativo=service.alertasAtivos(autorizado.getEmail()).getFirst();
        assertEquals("ATIVO",ativo.situacao());
        assertEquals(650,ativo.limiteCritico());assertEquals(700,ativo.valorIdentificacao());
        assertNotNull(ativo.segundosDecorridos());assertTrue(ativo.segundosDecorridos()>=0);
        assertNotNull(service.alertasAtivos(autorizado.getEmail()).getFirst().reconhecidoEm());
        LocalDateTime reconhecimento=e.getReconhecidoEm();service.reconhecer(autorizado.getEmail(),30L);
        assertEquals(reconhecimento,e.getReconhecidoEm());
        assertThrows(ResponseStatusException.class,()->service.registrarSilenciamento(externo.getEmail(),30L));
        service.registrarSilenciamento(autorizado.getEmail(),30L);assertNotNull(e.getSilenciadoEm());
        assertEquals("ELEVADA",s.getTelemetriaFaixa());
        // Outra ocorrência crítica termina antes de o operador reconhecê-la.
        EventoTelemetria posterior=new EventoTelemetria(s,"FAIXA_EMERGENCIA",agora.plusSeconds(1),900);
        campo.set(posterior,31L);
        s.registrarAmostraBancada(100,agora.plusSeconds(2));s.setTelemetriaFaixa("ABAIXO_DO_LIMITE");
        when(eventos.findCriticosPendentes(eq(20L),any())).thenReturn(List.of(posterior));
        when(eventos.findParaReconhecer(31L)).thenReturn(Optional.of(posterior));
        var pendente=service.alertasAtivos(autorizado.getEmail()).getFirst();
        assertEquals("PENDENTE_RECONHECIMENTO",pendente.situacao());assertEquals(100,pendente.valor());
        assertEquals(900,pendente.valorIdentificacao());assertTrue(pendente.descricao().contains("faixa normal"));
        assertThrows(ResponseStatusException.class,()->service.reconhecer(externo.getEmail(),31L));
        assertThrows(ResponseStatusException.class,()->service.registrarSilenciamento(autorizado.getEmail(),31L));
        service.reconhecer(autorizado.getEmail(),31L);assertNotNull(posterior.getReconhecidoEm());
        assertTrue(service.alertasAtivos(autorizado.getEmail()).isEmpty());
        assertEquals("ABAIXO_DO_LIMITE",s.getTelemetriaFaixa());assertEquals(100,s.getUltimoValorBruto());
        verifyNoInteractions(amostras);
    }
}
