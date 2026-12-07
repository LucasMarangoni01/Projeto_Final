package com.pbe.soda_caustica_flanges.controller;

import com.pbe.soda_caustica_flanges.model.TelemetriaDTO;
import com.pbe.soda_caustica_flanges.service.TelemetriaBancadaService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import tools.jackson.databind.json.JsonMapper;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TelemetriaHttpControllerTest {
    private final TelemetriaBancadaService service = mock(TelemetriaBancadaService.class);
    private final TelemetriaHttpController controller = new TelemetriaHttpController(service, JsonMapper.builder().build());

    private MockHttpServletRequest request(String ip, String json) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(ip);
        request.setContent(json.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    @Test
    void recebeLeituraLocalComContratoExistente() throws Exception {
        when(service.receber(eq("SENSOR-0001"), any(TelemetriaDTO.class))).thenReturn(true);
        var response = controller.receber("SENSOR-0001", request("127.0.0.1",
                "{\"token\":\"fixture\",\"idMensagem\":\"abcdefgh\",\"valorBruto\":123,\"coletadaEmEpochMs\":123456789}"));
        assertEquals(204, response.getStatusCode().value());
        verify(service).receber(eq("SENSOR-0001"), argThat(d ->
                d.getValorBruto() == 123 && "fixture".equals(d.getToken())
                && d.getVazamentoDetectado() == null && d.getTemperaturaC() == null));
    }

    @Test
    void bloqueiaRemotoSemProcessarAmostra() throws Exception {
        assertEquals(403, controller.receber("SENSOR-0001", request("192.0.2.1", "{}")).getStatusCode().value());
        verifyNoInteractions(service);
    }

    @Test
    void rejeitaJsonInvalidoEExcessoDeTamanho() throws Exception {
        assertEquals(400, controller.receber("SENSOR-0001", request("127.0.0.1", "{")).getStatusCode().value());
        assertEquals(413, controller.receber("SENSOR-0001", request("127.0.0.1", " ".repeat(4097))).getStatusCode().value());
        verifyNoInteractions(service);
    }

    @Test
    void rejeitaAmostraForaDaFaixaDoArduino() throws Exception {
        for(String corpo : new String[]{"{\"valorBruto\":1024}","{\"valorBruto\":-1}","null"})
            assertEquals(400,controller.receber("SENSOR-0001",request("127.0.0.1",corpo)).getStatusCode().value());
        verifyNoInteractions(service);
    }

    @Test
    void rejeitaCredencialInvalidaEDuplicata() throws Exception {
        when(service.receber(anyString(), any())).thenThrow(new IllegalArgumentException("invalida")).thenReturn(false);
        assertEquals(400, controller.receber("SENSOR-0001", request("127.0.0.1", "{}")).getStatusCode().value());
        assertEquals(400, controller.receber("SENSOR-0001", request("127.0.0.1", "{\"valorBruto\":123}")).getStatusCode().value());
        assertEquals(409, controller.receber("SENSOR-0001", request("127.0.0.1", "{\"valorBruto\":123}")).getStatusCode().value());
    }
}
