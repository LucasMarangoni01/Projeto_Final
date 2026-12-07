package com.pbe.soda_caustica_flanges.service;
import com.pbe.soda_caustica_flanges.model.*;
import com.pbe.soda_caustica_flanges.model.PainelTelemetriaDTO.*;
import com.pbe.soda_caustica_flanges.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class PainelTelemetriaService {
    private final UsuarioRepository usuarios;
    private final SensorRepository sensores;
    private final FlangeRepository flanges;
    private final AmostraBancadaRepository amostras;
    private final EventoTelemetriaRepository eventos;
    public PainelTelemetriaService(UsuarioRepository usuarios,SensorRepository sensores,FlangeRepository flanges,AmostraBancadaRepository amostras,EventoTelemetriaRepository eventos){
        this.usuarios=usuarios;this.sensores=sensores;this.flanges=flanges;this.amostras=amostras;this.eventos=eventos;
    }
    @Transactional(readOnly=true)
    public PainelTelemetriaDTO consultar(String email,Long selecionado){
        Usuario u=usuarios.findByEmail(email).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if(!u.isAtivo() || (u.getRole()!=Role.ADMIN && (u.getUnidade()==null||!u.getUnidade().isAtivo())))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        List<Flange> permitidas=u.getRole()==Role.ADMIN?flanges.findAtivas():flanges.findAtivasPorUnidade(u.getUnidade().getId());
        Set<Long> ids=permitidas.stream().map(Flange::getId).collect(Collectors.toSet());
        List<Sensor> associados=ids.isEmpty()?List.of():sensores.findByFlange_IdIn(new ArrayList<>(ids));
        LocalDateTime agora=LocalDateTime.now();
        List<Sensor> dispositivos=associados.stream().filter(s->!s.isArquivado()&&s.isVinculoGerenciavel()).sorted(Comparator.comparing(Sensor::getCodigoIdentificacao)).toList();
        List<Dispositivo> dados=dispositivos.stream().map(s->{
            String comunicacao=EstadoTelemetriaService.comunicacao(s,agora);
            return new Dispositivo(s.getId(),s.getCodigoIdentificacao(),s.getNomeSensor(),s.getModelo(),comunicacao,
                s.getUltimoValorBruto(),s.getUltimaAmostraBancadaEm()==null?null:s.getUltimaAmostraBancadaEm().toString(),
                "CONECTADO".equals(comunicacao)?s.getTelemetriaFaixa():null,
                s.getFlangesVinculadas().stream().filter(f->ids.contains(f.getId())).map(f->new Vinculo(f.getId(),f.getNomeFlange())).toList());
        }).toList();
        Sensor escolhido=selecionado==null?dispositivos.stream().findFirst().orElse(null):dispositivos.stream().filter(s->selecionado.equals(s.getId())).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        List<Amostra> historico=new ArrayList<>();List<Evento> recentes=new ArrayList<>();
        if(escolhido!=null && escolhido.getTokenHardwareGeradoEm()!=null){
            LocalDateTime inicio=escolhido.getTokenHardwareGeradoEm();
            if(escolhido.getVinculadoEm()!=null && escolhido.getVinculadoEm().isAfter(inicio))inicio=escolhido.getVinculadoEm();
            // USER recebe apenas a série posterior à autorização vigente; dados compartilhados não identificam origem.
            for(AmostraBancada a:amostras.findTop120BySensor_IdAndRecebidaEmGreaterThanEqualOrderByIdDesc(escolhido.getId(),inicio))
                historico.add(new Amostra(a.getValorBruto(),a.getRecebidaEm().toString()));
            Collections.reverse(historico);
            for(EventoTelemetria e:eventos.findTop20BySensor_IdAndOcorridoEmGreaterThanEqualOrderByIdDesc(escolhido.getId(),inicio))
                recentes.add(new Evento(e.getId(),e.getTipo(),e.getOcorridoEm().toString(),e.getValorBruto()));
        }
        Set<Long> monitoradas=dados.stream().flatMap(d->d.flanges().stream()).map(Vinculo::id).collect(Collectors.toSet());
        Set<Long> comSensor=associados.stream().filter(s->!s.isArquivado()).flatMap(s->s.getFlangesVinculadas().stream()).map(Flange::getId).filter(ids::contains).collect(Collectors.toSet());
        return new PainelTelemetriaDTO(dados,(int)dados.stream().filter(d->d.comunicacao().equals("CONECTADO")).count(),
                (int)dados.stream().filter(d->d.comunicacao().equals("AGUARDANDO_DADOS")).count(),
                (int)dados.stream().filter(d->d.comunicacao().equals("SEM_COMUNICACAO")).count(),monitoradas.size(),ids.size()-comSensor.size(),
                historico,recentes,escolhido==null?null:escolhido.getId());
    }
}
