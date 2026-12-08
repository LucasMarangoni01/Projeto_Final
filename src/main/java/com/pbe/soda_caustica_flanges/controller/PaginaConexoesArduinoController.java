package com.pbe.soda_caustica_flanges.controller;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import jakarta.servlet.http.HttpServletRequest;

@Controller
@ConditionalOnProperty(name="app.telemetria.serial.enabled",havingValue="true")
public class PaginaConexoesArduinoController {
    @GetMapping("/conexoes-arduino")
    public String pagina(HttpServletRequest req){
        if(!TelemetriaHttpController.local(req))throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return "arduino/conexoes";
    }
}
