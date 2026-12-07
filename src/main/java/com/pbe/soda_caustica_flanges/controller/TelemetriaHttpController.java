package com.pbe.soda_caustica_flanges.controller;

import com.pbe.soda_caustica_flanges.model.TelemetriaDTO;
import com.pbe.soda_caustica_flanges.service.TelemetriaBancadaService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;

@RestController
@ConditionalOnProperty(name = "app.telemetria.http.enabled", havingValue = "true")
public class TelemetriaHttpController {
    public static final String ROTA = "/api/telemetria/leituras";
    private final TelemetriaBancadaService bancada;
    private final JsonMapper mapper;

    public TelemetriaHttpController(TelemetriaBancadaService bancada, JsonMapper mapper) {
        this.bancada = bancada;
        this.mapper = mapper;
    }

    // Exclusivamente para bancada no mesmo computador. Não publicar via proxy.
    public static boolean local(HttpServletRequest request) {
        String ip = request.getRemoteAddr();
        return "127.0.0.1".equals(ip) || "::1".equals(ip)
                || "0:0:0:0:0:0:0:1".equals(ip);
    }

    @PostMapping(path = ROTA, consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> receber(@RequestParam("codigo") String codigo,
                                         HttpServletRequest request) throws IOException {
        if (!local(request)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        byte[] corpo = request.getInputStream().readNBytes(4097);
        if (corpo.length > 4096) return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
        TelemetriaDTO dados;
        try {
            dados = mapper.readValue(corpo, TelemetriaDTO.class);
        } catch (RuntimeException e) {
            // Não incluir o corpo ou credencial em logs ou respostas.
            return ResponseEntity.badRequest().build();
        }
        if (dados == null || dados.getValorBruto() == null || dados.getValorBruto() < 0 || dados.getValorBruto() > 1023) return ResponseEntity.badRequest().build();
        try {
            return bancada.receber(codigo, dados)
                    ? ResponseEntity.noContent().build()
                    : ResponseEntity.status(HttpStatus.CONFLICT).build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        }
    }
}
