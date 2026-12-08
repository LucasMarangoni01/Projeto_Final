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
        return consultar(email,selecionado,true);
    }
    @Transactional(readOnly=true)
    public List<Alerta> alertasAtivos(String email){
        return consultar(email,null,false).alertas();
    }
    private PainelTelemetriaDTO consultar(String email,Long selecionado,boolean incluirHistorico){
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
                s.getFlangesVinculadas().stream().filter(f->ids.contains(f.getId())).map(f->new Vinculo(f.getId(),f.getNomeFlange(),f.getLocalizacao(),f.getUnidade()==null?null:f.getUnidade().getNome())).toList(),s.getTelemetriaLimiteAviso(),s.getTelemetriaLimiteElevado(),s.getTelemetriaLimiteAdvertencia(),s.getTelemetriaLimiteEmergencia());
        }).toList();
        Sensor escolhido=selecionado==null?dispositivos.stream().findFirst().orElse(null):dispositivos.stream().filter(s->selecionado.equals(s.getId())).findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        List<Amostra> historico=new ArrayList<>();List<Evento> recentes=new ArrayList<>();
        if(incluirHistorico && escolhido!=null && escolhido.getTokenHardwareGeradoEm()!=null){
            LocalDateTime inicio=escolhido.getTokenHardwareGeradoEm();
            if(escolhido.getVinculadoEm()!=null && escolhido.getVinculadoEm().isAfter(inicio))inicio=escolhido.getVinculadoEm();
            // USER recebe apenas a série posterior à autorização vigente; dados compartilhados não identificam origem.
            for(AmostraBancada a:amostras.findTop120BySensor_IdAndRecebidaEmGreaterThanEqualOrderByIdDesc(escolhido.getId(),inicio))
                historico.add(new Amostra(a.getValorBruto(),a.getRecebidaEm().toString()));
            Collections.reverse(historico);
            for(EventoTelemetria e:eventos.findTop20BySensor_IdAndOcorridoEmGreaterThanEqualOrderByIdDesc(escolhido.getId(),inicio))
                recentes.add(new Evento(e.getId(),e.getTipo(),e.getOcorridoEm().toString(),e.getValorBruto(),e.getMotivo()));
        }
        List<Alerta> alertas=new ArrayList<>();
        for(Sensor s:dispositivos){
            Dispositivo d=dados.stream().filter(x->x.id().equals(s.getId())).findFirst().orElseThrow();
            if(s.getTokenHardwareGeradoEm()==null)continue;
            LocalDateTime inicio=s.getTokenHardwareGeradoEm();
            if(s.getVinculadoEm()!=null&&s.getVinculadoEm().isAfter(inicio))inicio=s.getVinculadoEm();
            List<EventoTelemetria> transicoes=eventos.findTop20BySensor_IdAndOcorridoEmGreaterThanEqualOrderByIdDesc(s.getId(),inicio);
            String faixa=d.faixa();
            String atual="SEM_COMUNICACAO".equals(d.comunicacao())?"COMUNICACAO_INTERROMPIDA":
                FaixasAdc.nivel(faixa)>0?"FAIXA_"+faixa:null;
            EventoTelemetria ultimo=transicoes.stream().filter(e->e.getTipo().equals(atual)).findFirst().orElse(null);
            if(atual!=null){
                String chave=ultimo==null?"sensor:"+s.getId()+":"+atual:"evento:"+ultimo.getId();
                alertas.add(new Alerta(chave,d.codigo(),d.flanges(),gravidade(atual),"ATIVO",d.leitura(),
                        ultimo==null?d.ultimaComunicacao():ultimo.getOcorridoEm().toString(),descricao(atual)+(ultimo==null?"":motivo(ultimo)),d.ultimaComunicacao(),ultimo==null?null:ultimo.getId(),ultimo==null||ultimo.getReconhecidoEm()==null?null:ultimo.getReconhecidoEm().toString(),s.getTelemetriaLimiteElevado(),ultimo==null?null:ultimo.getValorBruto(),segundos(ultimo==null?s.getUltimaAmostraBancadaEm():ultimo.getOcorridoEm(),agora),s.getModelo(),s.getTelemetriaLimiteEmergencia(),ultimo==null?null:ultimo.getReconhecidoPor(),s.getTelemetriaOcorrencia(),segundos(s.getTelemetriaOcorrenciaInicio(),agora),ultimo==null||ultimo.getSilenciadoEm()==null?null:ultimo.getSilenciadoEm().toString()));
            }
            // Ciência pendente não é uma condição crítica atual. Mantém eventos reais
            // disponíveis para reconhecimento, inclusive depois de mudar de faixa.
            Set<Long> pendentesIds=new HashSet<>();
            for(EventoTelemetria e:eventos.findCriticosPendentes(s.getId(),inicio)){
                if(e.getReconhecidoEm()!=null||ultimo!=null&&Objects.equals(ultimo.getId(),e.getId()))continue;
                pendentesIds.add(e.getId());
                String estadoAtual="CONECTADO".equals(d.comunicacao())
                    ? switch(FaixasAdc.nivel(d.faixa())){
                        case 0->"Leitura atual voltou à faixa normal configurada.";
                        case 1->"Leitura atual na faixa de atenção.";
                        case 2->"Leitura atual na faixa de advertência.";
                        case 3->"Leitura atual na faixa crítica.";
                        case 4->"Leitura atual na faixa de emergência.";
                        default->"Leitura atual sem classificação.";
                    }
                    :"Comunicação indisponível ou aguardando dados; condição atual não confirmada.";
                alertas.add(new Alerta("evento:"+e.getId(),d.codigo(),d.flanges(),gravidade(e.getTipo()),
                    "PENDENTE_RECONHECIMENTO",d.leitura(),e.getOcorridoEm().toString(),
                    estadoAtual+" Reconheça o evento registrado anteriormente. "+motivo(e),d.ultimaComunicacao(),
                    e.getId(),null,s.getTelemetriaLimiteElevado(),e.getValorBruto(),segundos(e.getOcorridoEm(),agora),
                    s.getModelo(),s.getTelemetriaLimiteEmergencia(),null,e.getOcorrenciaCodigo(),e.getDuracaoSegundos(),
                    e.getSilenciadoEm()==null?null:e.getSilenciadoEm().toString()));
            }
            if(!incluirHistorico)continue;
            for(EventoTelemetria e:transicoes){
                String tipo=e.getTipo();
                if(!tipo.startsWith("FAIXA_")&&!tipo.equals("COMUNICACAO_INTERROMPIDA")&&!tipo.equals("COMUNICACAO_RESTABELECIDA"))continue;
                if(pendentesIds.contains(e.getId())||atual!=null&&ultimo!=null&&Objects.equals(ultimo.getId(),e.getId()))continue;
                String situacao;
                if(tipo.equals("FAIXA_ABAIXO_DO_LIMITE")&&e.getMotivo()!=null)situacao="RECLASSIFICADO";
                else if(tipo.equals("FAIXA_ABAIXO_DO_LIMITE")||tipo.equals("COMUNICACAO_RESTABELECIDA"))situacao="RESOLUCAO_REGISTRADA";
                else if(tipo.startsWith("FAIXA_")&&FaixasAdc.nivel(tipo.substring(6))>0){
                    boolean retorno=transicoes.stream().anyMatch(n->n.getId()>e.getId()&&mesmaOcorrencia(e,n)&&n.getTipo().equals("FAIXA_ABAIXO_DO_LIMITE")&&n.getMotivo()==null);
                    boolean alterada=transicoes.stream().anyMatch(n->n.getId()>e.getId()&&mesmaOcorrencia(e,n)&&(n.getTipo().startsWith("FAIXA_")&&FaixasAdc.nivel(n.getTipo().substring(6))>0));
                    boolean retornoConfiguracao=transicoes.stream().anyMatch(n->n.getId()>e.getId()&&mesmaOcorrencia(e,n)&&n.getTipo().equals("FAIXA_ABAIXO_DO_LIMITE")&&n.getMotivo()!=null);
                    situacao=retorno?"RESOLVIDO":retornoConfiguracao?"RECLASSIFICADO":alterada?"FAIXA_ALTERADA":"HISTORICO_SEM_CONFIRMACAO";
                }else if(tipo.equals("COMUNICACAO_INTERROMPIDA")&&transicoes.stream().anyMatch(n->n.getId()>e.getId()&&n.getTipo().equals("COMUNICACAO_RESTABELECIDA")))situacao="RESOLVIDO";
                else situacao="HISTORICO";
                alertas.add(new Alerta("evento:"+e.getId(),d.codigo(),d.flanges(),gravidade(tipo),situacao,e.getValorBruto(),e.getOcorridoEm().toString(),descricao(tipo)+motivo(e),null,e.getId(),e.getReconhecidoEm()==null?null:e.getReconhecidoEm().toString(),null,e.getValorBruto(),null,s.getModelo(),null,e.getReconhecidoPor(),e.getOcorrenciaCodigo(),e.getDuracaoSegundos(),e.getSilenciadoEm()==null?null:e.getSilenciadoEm().toString()));
            }
        }
        alertas.sort(Comparator.comparingInt((Alerta a)->"ATIVO".equals(a.situacao())?0:"PENDENTE_RECONHECIMENTO".equals(a.situacao())?1:2)
            .thenComparing(a->!"ATIVO".equals(a.situacao())?0:switch(a.gravidade()){case "EMERGENCIA"->0;case "CRITICO"->1;case "ADVERTENCIA"->2;case "ATENCAO"->3;default->4;})
            .thenComparing(Alerta::horario,Comparator.nullsLast(Comparator.reverseOrder())));
        Set<Long> monitoradas=dados.stream().flatMap(d->d.flanges().stream()).map(Vinculo::id).collect(Collectors.toSet());
        Set<Long> comSensor=associados.stream().filter(s->!s.isArquivado()).flatMap(s->s.getFlangesVinculadas().stream()).map(Flange::getId).filter(ids::contains).collect(Collectors.toSet());
        return new PainelTelemetriaDTO(dados,(int)dados.stream().filter(d->d.comunicacao().equals("CONECTADO")).count(),
                (int)dados.stream().filter(d->d.comunicacao().equals("AGUARDANDO_DADOS")).count(),
                (int)dados.stream().filter(d->d.comunicacao().equals("SEM_COMUNICACAO")).count(),monitoradas.size(),ids.size()-comSensor.size(),
                historico,recentes,escolhido==null?null:escolhido.getId(),alertas);
    }
    @Transactional
    public void reconhecer(String email,Long id){
        var ativos=consultar(email,null,false).alertas();
        if(ativos.stream().noneMatch(a->Objects.equals(a.eventoId(),id)
                && java.util.Set.of("EMERGENCIA","CRITICO","ADVERTENCIA","ATENCAO").contains(a.gravidade())))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Alerta indisponível para reconhecimento.");
        EventoTelemetria evento=eventos.findParaReconhecer(id)
                .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
        evento.reconhecer(LocalDateTime.now(),email);
        // Reconhecimento é somente ciência: não altera sensor, faixa, amostra ou comunicação.
    }
    @Transactional
    public void registrarSilenciamento(String email,Long id){
        if(consultar(email,null,false).alertas().stream().noneMatch(a->"ATIVO".equals(a.situacao())&&Objects.equals(a.eventoId(),id)
                && java.util.Set.of("ADVERTENCIA","CRITICO","EMERGENCIA").contains(a.gravidade())))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Alerta ativo indisponível.");
        eventos.findParaReconhecer(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND)).registrarSilenciamento(LocalDateTime.now(),email);
    }
    private static boolean mesmaOcorrencia(EventoTelemetria a,EventoTelemetria b){
        return a.getOcorrenciaCodigo()==null || Objects.equals(a.getOcorrenciaCodigo(),b.getOcorrenciaCodigo());
    }
    private static Long segundos(LocalDateTime inicio,LocalDateTime agora){
        return inicio==null?null:Math.max(0,java.time.Duration.between(inicio,agora).getSeconds());
    }
    private static String motivo(EventoTelemetria evento){
        return evento.getMotivo()==null?"":" Reclassificação da última amostra por configuração; não representa uma nova leitura.";
    }
    private static String gravidade(String tipo){
        return switch(tipo){case "FAIXA_EMERGENCIA"->"EMERGENCIA";case "FAIXA_ADVERTENCIA"->"ADVERTENCIA";case "FAIXA_ELEVADA"->"CRITICO";case "FAIXA_ATENCAO"->"ATENCAO";case "COMUNICACAO_INTERROMPIDA"->"SEM_COMUNICACAO";default->"INFORMATIVO";};
    }
    private static String descricao(String tipo){
        return switch(tipo){
            case "FAIXA_EMERGENCIA" -> "Leitura ADC na maior faixa experimental configurada; não confirma vazamento.";
            case "FAIXA_ADVERTENCIA" -> "Leitura ADC na faixa de advertência configurada.";
            case "FAIXA_ELEVADA" -> "Leitura ADC na faixa crítica configurada da área; não comprova vazamento.";
            case "FAIXA_ATENCAO" -> "Leitura ADC na faixa de atenção configurada da área.";
            case "FAIXA_ABAIXO_DO_LIMITE" -> "Leitura voltou abaixo do limite configurado.";
            case "COMUNICACAO_INTERROMPIDA" -> "Sem novas amostras dentro do prazo; última leitura não representa condição atual.";
            case "COMUNICACAO_RESTABELECIDA" -> "Recebimento de amostras restabelecido.";
            default -> "Evento de telemetria registrado.";
        };
    }
}
