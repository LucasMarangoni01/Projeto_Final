package com.pbe.soda_caustica_flanges.service;

import com.pbe.soda_caustica_flanges.integration.PortasArduino;
import com.pbe.soda_caustica_flanges.model.ConfiguracaoSerial;
import com.pbe.soda_caustica_flanges.repository.ConfiguracaoSerialRepository;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

class ConexaoArduinoServiceTest {
    @Test void sessaoUnicaRecebeReconectaEDesconecta(){
        var portas=mock(PortasArduino.class);var auth=mock(AutorizacaoSerialService.class);
        var telemetria=mock(TelemetriaBancadaService.class);var configs=mock(ConfiguracaoSerialRepository.class);
        var primeira=mock(PortasArduino.Conexao.class);var segunda=mock(PortasArduino.Conexao.class);
        var service=spy(new ConexaoArduinoService(portas,auth,telemetria,configs));
        try{
            doReturn(1000L).when(service).agoraMillis();
            when(portas.listar()).thenReturn(List.of(new PortasArduino.Porta("COM3","Arduino")));
            when(portas.abrir("COM3")).thenReturn(primeira,segunda);
            when(auth.autorizar("admin",1L)).thenReturn(new AutorizacaoSerialService.Permissao(1L,"SENSOR-0001","hash"));
            when(auth.administradorAtivo("admin")).thenReturn(true);
            when(telemetria.receberSerialLocal(eq(1L),eq("admin"),eq("hash"),eq(74),anyString(),anyLong())).thenReturn(true);
            when(primeira.ler(any(byte[].class))).thenAnswer(inv->{
                byte[] b="\n74\r\n".getBytes(StandardCharsets.US_ASCII);
                System.arraycopy(b,0,inv.getArgument(0),0,b.length);return b.length;
            }).thenReturn(-1);
            service.conectar("admin","COM3",1L,true);
            service.conectar("admin","COM3",1L,true);
            assertThrows(IllegalStateException.class,()->service.conectar("admin","COM4",1L,false));
            service.ciclo();assertEquals("AGUARDANDO_LEITURA",service.estado().estado());
            service.ciclo();assertEquals("RECEBENDO_DADOS",service.estado().estado());assertEquals(74,service.estado().ultimaLeitura());
            service.ciclo();assertEquals("SEM_COMUNICACAO",service.estado().estado());assertEquals(74,service.estado().ultimaLeitura());
            verify(primeira).close();service.ciclo();verify(portas,times(1)).abrir("COM3");
            doReturn(4001L).when(service).agoraMillis();service.ciclo();
            assertEquals("AGUARDANDO_LEITURA",service.estado().estado());verify(portas,times(2)).abrir("COM3");
            service.desconectar();service.ciclo();verify(segunda).close();assertFalse(service.estado().solicitado());assertFalse(service.estado().automatica());
            verify(telemetria,times(1)).receberSerialLocal(eq(1L),eq("admin"),eq("hash"),eq(74),anyString(),anyLong());
            verify(configs).save(argThat(c->c instanceof ConfiguracaoSerial&&!c.isAutomatica()));
        }finally{service.encerrar();}
    }
}
