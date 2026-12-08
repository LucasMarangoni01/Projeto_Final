package com.pbe.soda_caustica_flanges.controller;
import com.pbe.soda_caustica_flanges.service.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController
@RequestMapping("/api/arduino")
@ConditionalOnProperty(name="app.telemetria.serial.enabled",havingValue="true")
public class ConexaoArduinoController {
    private final ConexaoArduinoService conexao;
    private final AutorizacaoSerialService autorizacao;
    public ConexaoArduinoController(ConexaoArduinoService conexao,AutorizacaoSerialService autorizacao){this.conexao=conexao;this.autorizacao=autorizacao;}
    private String verificar(Authentication auth,HttpServletRequest req){
        if(!TelemetriaHttpController.local(req)||auth==null||!auth.isAuthenticated()||!autorizacao.administradorAtivo(auth.getName()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return auth.getName();
    }
    public record Inventario(List<com.pbe.soda_caustica_flanges.integration.PortasArduino.Porta> portas,List<AutorizacaoSerialService.Opcao> sensores){}
    public record Pedido(String porta,Long sensorId,boolean automatica){}
    @GetMapping("/dispositivos")
    public ResponseEntity<Inventario> dispositivos(Authentication auth,HttpServletRequest req){
        String email=verificar(auth,req);
        try{return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Inventario(conexao.listar(),autorizacao.opcoes(email)));}
        catch(RuntimeException|LinkageError e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Não foi possível listar as portas. Confira as permissões locais.");}
    }
    @GetMapping("/estado")
    public ResponseEntity<List<ConexaoArduinoService.Estado>> estado(Authentication auth,HttpServletRequest req){
        verificar(auth,req);return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(conexao.estados());
    }
    @GetMapping("/resumo")
    public ResponseEntity<ConexaoArduinoService.Resumo> resumo(Authentication auth,HttpServletRequest req){
        verificar(auth,req);return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(conexao.resumo());
    }
    @PostMapping("/conectar")
    public ResponseEntity<ConexaoArduinoService.Estado> conectar(Authentication auth,HttpServletRequest req,@RequestBody Pedido pedido){
        String email=verificar(auth,req);
        try{return ResponseEntity.ok().body(conexao.conectar(email,pedido.porta(),pedido.sensorId(),pedido.automatica()));}
        catch(IllegalArgumentException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,e.getMessage());}
        catch(IllegalStateException e){throw new ResponseStatusException(HttpStatus.CONFLICT,e.getMessage());}
        catch(LinkageError e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Biblioteca serial indisponível.");}
    }
    @PostMapping("/{id}/desconectar")
    public ResponseEntity<ConexaoArduinoService.Estado> desconectar(Authentication auth,HttpServletRequest req,@PathVariable Long id){
        verificar(auth,req);try{return ResponseEntity.ok().body(conexao.desconectar(id));}catch(IllegalArgumentException e){throw new ResponseStatusException(HttpStatus.NOT_FOUND,e.getMessage());}
    }
}
