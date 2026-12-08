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
    @GetMapping("/api/monitoramento/telemetria/alertas-ativos")
    @ResponseBody
    public ResponseEntity<java.util.List<PainelTelemetriaDTO.Alerta>> alertasAtivos(Authentication auth){
        if(auth==null||!auth.isAuthenticated())return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(painel.alertasAtivos(auth.getName()));
    }
    @PostMapping("/api/monitoramento/telemetria/alertas/{id}/reconhecer")
    @ResponseBody
    public ResponseEntity<Void> reconhecer(Authentication auth,@PathVariable Long id){
        if(auth==null||!auth.isAuthenticated())return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        painel.reconhecer(auth.getName(),id);
        return ResponseEntity.noContent().build();
    }
    @PostMapping("/api/monitoramento/telemetria/alertas/{id}/silenciar")
    @ResponseBody
    public ResponseEntity<Void> silenciar(Authentication auth,@PathVariable Long id){
        if(auth==null||!auth.isAuthenticated())return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        painel.registrarSilenciamento(auth.getName(),id);
        return ResponseEntity.noContent().build();
    }
    @GetMapping("/relatorios/telemetria/alertas")
    @ResponseBody
    public ResponseEntity<byte[]> exportar(Authentication auth){
        if(auth==null||!auth.isAuthenticated())return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        var dados=painel.consultar(auth.getName(),null);
        var linhas=dados.alertas().stream().map(a->java.util.List.of(a.codigo(),
            a.flanges().stream().map(PainelTelemetriaDTO.Vinculo::nome).collect(java.util.stream.Collectors.joining(", ")),
            a.gravidade(),a.situacao(),java.util.Objects.toString(a.valor(),""),java.util.Objects.toString(a.horario(),""),java.util.Objects.toString(a.ultimaComunicacao(),""),a.descricao(),java.util.Objects.toString(a.reconhecidoEm(),""),java.util.Objects.toString(a.reconhecidoPor(),""),java.util.Objects.toString(a.ocorrenciaCodigo(),""),java.util.Objects.toString(a.duracaoTotalSegundos(),""),java.util.Objects.toString(a.silenciadoEm(),""))).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=telemetria-alertas-recentes.csv")
            .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
            .body(new RelatorioCsvService().gerar(java.util.List.of("Sensor","Areas atualmente vinculadas","Faixa","Situacao","ADC","Horario","Ultima comunicacao","Descricao","Reconhecido em","Reconhecido por","Ocorrencia","Duracao segundos","Ultimo silenciamento"),linhas));
    }
    @PostMapping("/sensores/telemetria/{id}")
    public String configurar(@PathVariable Long id,@RequestParam(required=false) Integer aviso,@RequestParam(required=false) Integer elevado,@RequestParam(required=false) Integer advertencia,@RequestParam(required=false) Integer emergencia,RedirectAttributes ra){
        try{estados.configurarCinco(id,aviso,advertencia,elevado,emergencia);ra.addFlashAttribute("sucessoOperacao","Faixas ADC atualizadas.");}
        catch(IllegalArgumentException e){ra.addFlashAttribute("erroOperacao",e.getMessage());}
        return "redirect:/sensores";
    }
    @PostMapping("/sensores/telemetria/{id}/restaurar")
    public String restaurar(@PathVariable Long id,RedirectAttributes ra){
        try{estados.restaurar(id);ra.addFlashAttribute("sucessoOperacao","Valores padrão restaurados.");}
        catch(IllegalArgumentException e){ra.addFlashAttribute("erroOperacao",e.getMessage());}
        return "redirect:/sensores";
    }
}
