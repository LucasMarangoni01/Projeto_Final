package com.pbe.soda_caustica_flanges.controller;
import com.pbe.soda_caustica_flanges.model.PainelTelemetriaDTO;
import com.pbe.soda_caustica_flanges.service.*;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class PainelTelemetriaController {
    private final PainelTelemetriaService painel;
    private final EstadoTelemetriaService estados;
    public PainelTelemetriaController(PainelTelemetriaService painel,EstadoTelemetriaService estados){this.painel=painel;this.estados=estados;}
    @GetMapping("/api/monitoramento/telemetria")
    @ResponseBody
    public ResponseEntity<PainelTelemetriaDTO> consultar(Authentication auth,@RequestParam(required=false) Long sensor){
        if(auth==null||!auth.isAuthenticated())return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(painel.consultar(auth.getName(),sensor));
    }
    @PostMapping("/sensores/telemetria/{id}")
    public String configurar(@PathVariable Long id,@RequestParam(required=false) Integer aviso,@RequestParam(required=false) Integer elevado,RedirectAttributes ra){
        try{estados.configurar(id,aviso,elevado);ra.addAttribute("sucesso","Faixas demonstrativas atualizadas.");}
        catch(IllegalArgumentException e){ra.addAttribute("erro",e.getMessage());}
        return "redirect:/sensores";
    }
}
